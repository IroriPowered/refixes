plugins {
    id("cc.irori.refixes.build.java")
}

base {
    archivesName.set("refixes-shared")
}

val targets = tasks.register("generateHytaleTargets") {
    val release = libs.compileHytale.asProvider().get().versionConstraint.requiredVersion
    val pre = libs.compileHytale.pre.get().versionConstraint.requiredVersion
    inputs.property("release", release)
    inputs.property("preRelease", pre)
    val output = layout.buildDirectory.dir("generated/sources/hytale")
    outputs.dir(output)
    doLast {
        val file = output.get().file("cc/irori/refixes/version/BuildTargets.java").asFile
        file.parentFile.mkdirs()
        file.writeText("""
            package cc.irori.refixes.version;

            final class BuildTargets {
                static final String RELEASE = "$release";
                static final String PRE_RELEASE = "$pre";
            }
        """.trimIndent() + "\n")
    }
}

sourceSets.main { java.srcDir(targets) }
