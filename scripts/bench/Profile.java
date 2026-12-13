import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

public class Profile {

    static String frame(RecordedFrame f) {
        String c = f.getMethod().getType().getName();
        return c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethod().getName();
    }

    static boolean refixes(RecordedFrame f) {
        return f.getMethod().getType().getName().startsWith("cc.irori.refixes")
                || f.getMethod().getName().contains("refixes$");
    }

    public static void main(String[] a) throws Exception {
        long t0 = Long.parseLong(a[2]), t1 = Long.parseLong(a[3]);
        String worldName = a[4];
        int world = 0, all = 0, worldRefixes = 0, allRefixes = 0;
        Map<String, Integer> worldFrames = new HashMap<>(), allFrames = new HashMap<>(), worldTop = new HashMap<>();
        try (RecordingFile rf = new RecordingFile(Path.of(a[0]))) {
            while (rf.hasMoreEvents()) {
                RecordedEvent e = rf.readEvent();
                if (!e.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                long ms = e.getStartTime().toEpochMilli();
                if (ms < t0 || ms > t1 || e.getStackTrace() == null) continue;
                var thread = e.getThread("sampledThread");
                boolean isWorld = thread != null && worldName.equals(thread.getJavaName());
                List<RecordedFrame> frames = e.getStackTrace().getFrames();
                String hook = null;
                for (RecordedFrame f : frames) {
                    if (refixes(f)) {
                        hook = frame(f);
                        break;
                    }
                    if (f.getMethod().getType().getName().startsWith("com.hypixel")) break;
                }
                all++;
                if (hook != null) {
                    allRefixes++;
                    allFrames.merge(hook, 1, Integer::sum);
                }
                if (!isWorld) continue;
                world++;
                for (RecordedFrame f : frames) {
                    if (f.getMethod().getType().getName().startsWith("com.hypixel")) {
                        worldTop.merge(frame(f), 1, Integer::sum);
                        break;
                    }
                }
                if (hook != null) {
                    worldRefixes++;
                    worldFrames.merge(hook, 1, Integer::sum);
                }
            }
        }
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"worldSamples\":").append(world).append(",\"refixesSamples\":").append(worldRefixes);
        sb.append(",\"allSamples\":").append(all).append(",\"allRefixesSamples\":").append(allRefixes);
        sb.append(",\"refixesFrames\":").append(top(worldFrames, 30));
        sb.append(",\"allRefixesFrames\":").append(top(allFrames, 30));
        sb.append(",\"worldTop\":").append(top(worldTop, 30)).append('}');
        Files.writeString(Path.of(a[1]), sb.toString());
    }

    static String top(Map<String, Integer> m, int n) {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        l.sort((x, y) -> y.getValue() - x.getValue());
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < Math.min(n, l.size()); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(l.get(i).getKey().replace("\"", "'")).append("\":").append(l.get(i).getValue());
        }
        return sb.append('}').toString();
    }
}
