package local.refixes.worksheet;

import cc.irori.refixes.early.RefixesMixinPlugin;
import cc.irori.refixes.version.HytaleVersions;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

public final class PortingWorksheet {

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String IF_HYTALE = "Lcc/irori/hyinit/api/IfHytale;";
    private static final Pattern LAMBDA_NUMBER = Pattern.compile("(lambda\\$\\w+\\$)\\d+");

    private PortingWorksheet() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 5) {
            throw new IllegalArgumentException(
                    "Expected: <refixes.jar> <baseline-server.jar> <server.jar> <changes.tsv> <result.json>");
        }
        Map<String, String> switches = switches();
        Map<String, List<Object>> members = new HashMap<>();
        List<Object> mixins = new ArrayList<>();
        Map<String, Object> result = new LinkedHashMap<>();
        try (JarFile refixes = new JarFile(args[0]);
                Server old = new Server(args[1]);
                Server now = new Server(args[2])) {
            String current = now.version();
            for (String line : Files.readAllLines(Path.of(args[3]))) {
                String[] change = line.split("\t", -1);
                List<Object> list = members.get(change[0]);
                if (list == null) {
                    list = new ArrayList<>();
                    members.put(change[0], list);
                    mixins.add(mixin(refixes, change[0], switches, current, list));
                }
                list.add(member(change[1], change[2].isEmpty() ? null : change[2], change[3], change[4], old, now));
            }
            result.put("baseline", old.version());
            result.put("mixins", mixins);
        }
        Files.writeString(Path.of(args[4]), json(result) + "\n");
    }

    private static Map<String, Object> mixin(
            JarFile refixes, String mixinName, Map<String, String> switches, String current, List<Object> members)
            throws IOException {
        ClassNode mixin = read(refixes, mixinName.replace('.', '/'), ClassReader.SKIP_CODE);
        if (mixin == null) throw new IllegalStateException("Mixin class not in Refixes JAR: " + mixinName);
        String shortName = mixinName.substring(mixinName.lastIndexOf('.') + 1);
        List<String> targets = new ArrayList<>();
        for (AnnotationNode annotation : annotations(mixin.invisibleAnnotations, mixin.visibleAnnotations)) {
            if (!annotation.desc.equals(MIXIN)) continue;
            if (value(annotation, "value") instanceof List<?> types) {
                for (Object type : types) targets.add(((Type) type).getClassName());
            }
            if (value(annotation, "targets") instanceof List<?> names) {
                for (Object name : names) targets.add(name.toString().replace('/', '.'));
            }
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("mixin", shortName);
        entry.put("switch", switches.get(shortName));
        entry.put("targets", targets);
        entry.put("injectors", injectors(mixin, current));
        entry.put("members", members);
        return entry;
    }

    private static List<Object> injectors(ClassNode mixin, String current) {
        List<Object> injectors = new ArrayList<>();
        for (MethodNode method : mixin.methods) {
            List<AnnotationNode> annotations = annotations(method.invisibleAnnotations, method.visibleAnnotations);
            if (!applies(annotations, current)) continue;
            for (AnnotationNode annotation : annotations) {
                List<Object> selectors = new ArrayList<>();
                if (annotation.desc.equals(OVERWRITE)) selectors.add(method.name + method.desc);
                else if (value(annotation, "method") instanceof List<?> methods) selectors.addAll(methods);
                if (selectors.isEmpty()) continue;
                List<Object> points = new ArrayList<>();
                Object at = value(annotation, "at");
                for (Object nested : at instanceof List<?> list ? list : at == null ? List.of() : List.of(at)) {
                    AnnotationNode point = (AnnotationNode) nested;
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("value", value(point, "value"));
                    Object target = value(point, "target");
                    entry.put("target", target == null || target.toString().isEmpty() ? null : target);
                    entry.put("ordinal", value(point, "ordinal"));
                    entry.put("shift", value(point, "shift") instanceof String[] shift ? shift[1] : null);
                    points.add(entry);
                }
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("annotation", Type.getType(annotation.desc).getInternalName().replaceAll(".*[/$]", ""));
                entry.put("handler", method.name);
                entry.put("methods", selectors);
                entry.put("at", points);
                injectors.add(entry);
            }
        }
        return injectors;
    }

    private static boolean applies(List<AnnotationNode> annotations, String version) {
        for (AnnotationNode annotation : annotations) {
            if (!annotation.desc.equals(IF_HYTALE)) continue;
            if (!(value(annotation, "value") instanceof String range) || !HytaleVersions.matches(range, version)) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Object> member(
            String className, String member, String kind, String status, Server old, Server now) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("class", className);
        entry.put("member", member);
        entry.put("kind", kind);
        entry.put("status", status);
        if (status.equals("unverified")) return entry;
        String owner = className.replace('.', '/');
        if (now.node(owner, false) == null) entry.put("classCandidates", now.sameSimpleName(owner));
        if (member == null) return entry;
        entry.put("old", old.code(owner, member, false));
        entry.put("new", now.code(owner, member, false));
        if (status.equals("missing")) {
            if (member.contains("(")) entry.put("sameName", now.code(owner, member, true));
            ClassNode node = now.node(owner, false);
            entry.put("candidates", node == null ? List.of() : members(node));
        }
        return entry;
    }

    private static List<String> members(ClassNode node) {
        List<String> members = new ArrayList<>();
        for (MethodNode method : node.methods) members.add(method.name + method.desc);
        for (FieldNode field : node.fields) members.add(field.name + ":" + field.desc);
        return members;
    }

    private static String lambda(String text) {
        return LAMBDA_NUMBER.matcher(text).replaceAll("$1N");
    }

    private static String bytecode(MethodNode method) {
        Textifier text = new Textifier();
        TraceMethodVisitor visitor = new TraceMethodVisitor(text);
        method.instructions.accept(visitor);
        for (TryCatchBlockNode block : method.tryCatchBlocks) block.accept(visitor);
        StringWriter out = new StringWriter();
        text.print(new PrintWriter(out));
        String modifiers = Modifier.toString(method.access & Modifier.methodModifiers());
        return lambda(modifiers + " " + method.name + method.desc + "\n" + out);
    }

    private static List<AnnotationNode> annotations(List<AnnotationNode> invisible, List<AnnotationNode> visible) {
        List<AnnotationNode> result = new ArrayList<>();
        if (invisible != null) result.addAll(invisible);
        if (visible != null) result.addAll(visible);
        return result;
    }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation.values != null) {
            for (int i = 0; i < annotation.values.size(); i += 2) {
                if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
            }
        }
        return null;
    }

    private static ClassNode read(JarFile jar, String internalName, int flags) throws IOException {
        JarEntry entry = jar.getJarEntry(internalName + ".class");
        if (entry == null) return null;
        try (InputStream input = jar.getInputStream(entry)) {
            ClassNode node = new ClassNode();
            new ClassReader(input.readAllBytes()).accept(node, flags);
            return node;
        }
    }

    private static Map<String, String> switches() throws ReflectiveOperationException {
        Field toggles = RefixesMixinPlugin.class.getDeclaredField("TOGGLES");
        toggles.setAccessible(true);
        Map<String, String> switches = new HashMap<>();
        for (Object toggle : (List<?>) toggles.get(null)) {
            String path = String.join(".", (String[]) accessor(toggle, "jsonPath"));
            for (String part : List.of("mixins", "uses")) {
                for (Object mixin : (List<?>) accessor(toggle, part)) switches.putIfAbsent((String) mixin, path);
            }
        }
        return switches;
    }

    private static Object accessor(Object record, String name) throws ReflectiveOperationException {
        Method method = record.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(record);
    }

    private static String json(Object value) {
        if (value == null) return "null";
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?> map) {
            List<String> parts = new ArrayList<>();
            map.forEach((key, item) -> parts.add(json(key.toString()) + ":" + json(item)));
            return "{" + String.join(",", parts) + "}";
        }
        if (value instanceof List<?> list) {
            return "[" + String.join(",", list.stream().map(PortingWorksheet::json).toList()) + "]";
        }
        StringBuilder text = new StringBuilder("\"");
        for (char c : value.toString().toCharArray()) {
            if (c == '"' || c == '\\') text.append('\\').append(c);
            else if (c < 0x20) text.append(String.format("\\u%04x", (int) c));
            else text.append(c);
        }
        return text.append('"').toString();
    }

    private static final class Server implements AutoCloseable {
        private final JarFile jar;
        private final Map<String, Optional<ClassNode>> plain = new HashMap<>();
        private final Map<String, Optional<ClassNode>> debug = new HashMap<>();

        Server(String path) throws IOException {
            jar = new JarFile(path);
        }

        String version() throws IOException {
            var manifest = jar.getManifest();
            String version = manifest == null
                    ? null
                    : manifest.getMainAttributes().getValue(Attributes.Name.IMPLEMENTATION_VERSION);
            return version == null ? null : version.trim();
        }

        ClassNode node(String name, boolean lines) {
            return (lines ? debug : plain)
                    .computeIfAbsent(name, key -> {
                        try {
                            int debugFlag = lines ? 0 : ClassReader.SKIP_DEBUG;
                            return Optional.ofNullable(read(jar, key, debugFlag | ClassReader.SKIP_FRAMES));
                        } catch (IOException failure) {
                            throw new IllegalStateException("Cannot read " + key + " from " + jar.getName(), failure);
                        }
                    })
                    .orElse(null);
        }

        List<Object> code(String owner, String member, boolean sameName) {
            List<Object> code = new ArrayList<>();
            ClassNode node = sameName ? node(owner, false) : declaring(owner, member, new HashSet<>());
            if (node == null) return code;
            if (!member.contains("(")) {
                for (FieldNode field : node.fields) {
                    if (!member.equals(field.name + ":" + field.desc)) continue;
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("name", field.name);
                    entry.put("desc", field.desc);
                    String modifiers = Modifier.toString(field.access & Modifier.fieldModifiers());
                    entry.put("bytecode", modifiers + " " + member + "\n");
                    code.add(entry);
                }
                return code;
            }
            String name = lambda(member.substring(0, member.indexOf('(')));
            ClassNode lines = node(node.name, true);
            for (MethodNode method : node.methods) {
                if (sameName ? !lambda(method.name).equals(name) : !member.equals(method.name + method.desc)) continue;
                Integer first = null;
                Integer last = null;
                for (MethodNode numbered : lines.methods) {
                    if (!numbered.name.equals(method.name) || !numbered.desc.equals(method.desc)) continue;
                    for (AbstractInsnNode instruction : numbered.instructions) {
                        if (instruction instanceof LineNumberNode line) {
                            first = first == null ? line.line : Math.min(first, line.line);
                            last = last == null ? line.line : Math.max(last, line.line);
                        }
                    }
                }
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("name", method.name);
                entry.put("desc", method.desc);
                entry.put("bytecode", bytecode(method));
                entry.put(
                        "source",
                        lines.sourceFile == null
                                ? null
                                : node.name.substring(0, node.name.lastIndexOf('/') + 1) + lines.sourceFile);
                entry.put("first", first);
                entry.put("last", last);
                code.add(entry);
            }
            return code;
        }

        private ClassNode declaring(String owner, String member, Set<String> seen) {
            ClassNode node = seen.add(owner) ? node(owner, false) : null;
            if (node == null) return null;
            if (members(node).contains(member)) return node;
            List<String> parents = new ArrayList<>(node.interfaces);
            if (node.superName != null) parents.addFirst(node.superName);
            for (String parent : parents) {
                ClassNode found = declaring(parent, member, seen);
                if (found != null) return found;
            }
            return null;
        }

        List<String> sameSimpleName(String owner) {
            String simple = "/" + owner.substring(owner.lastIndexOf('/') + 1) + ".class";
            return jar.stream()
                    .map(JarEntry::getName)
                    .filter(name -> name.endsWith(simple) && !name.startsWith("META-INF/"))
                    .sorted()
                    .map(name -> name.substring(0, name.length() - ".class".length()).replace('/', '.'))
                    .toList();
        }

        @Override
        public void close() throws IOException {
            jar.close();
        }
    }
}
