plugins {
    id("cc.irori.refixes.build.java") apply false
}

/* Project Properties */
val modGroup    = project.property("mod_group")     as String
val modVersion  = project.property("mod_version")   as String
val releaseVersion = libs.compileHytale.asProvider().get().versionConstraint.requiredVersion
val preVersion = libs.compileHytale.pre.get().versionConstraint.requiredVersion
val hytaleServerVersion = "=$releaseVersion || =$preVersion"
extra["hytale_server_range"] = hytaleServerVersion

allprojects {
    group = modGroup
    version = modVersion
}

tasks {
    register<Delete>("cleanBundle") {
        delete(layout.buildDirectory.dir("bundle"))
        delete(layout.buildDirectory.dir("singlejar"))
    }

    // Hyinit single-jar: one archive containing both Main plugin classes and Mixin
    // configs, declared via `manifest-singlejar.json` (Main + Mixins). Drops in
    // `earlyplugins/` and Hyinit auto-discovers both the runtime plugin and Mixins.
    register<Copy>("copySingleJarManifest") {
        dependsOn("cleanBundle")
        inputs.property("modVersion", modVersion)
        inputs.property("hytaleVersion", hytaleServerVersion)
        from("bundle") {
            include("manifest-singlejar.json")
            rename("manifest-singlejar.json", "manifest.json")
        }
        into(layout.buildDirectory.dir("singlejar"))
        expand(
            "modVersion" to modVersion,
            "hytaleVersion" to hytaleServerVersion
        )
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }

    register<Jar>("singleJar") {
        val earlyShadow = project(":early").tasks.named<Jar>("shadowJar")
        val pluginShadow = project(":plugin").tasks.named<Jar>("shadowJar")
        dependsOn(
                "copySingleJarManifest",
                earlyShadow,
                pluginShadow,
                project(":early").tasks.named("jar"),
                project(":plugin").tasks.named("jar"))
        archiveFileName.set("${project.name}-${version}.jar")
        destinationDirectory.set(layout.buildDirectory.dir("bundle"))
        // Per-module manifest.json is dropped; the merged manifest from copySingleJarManifest
        // is added last and wins via DuplicatesStrategy.EXCLUDE (first-source-wins).
        from(layout.buildDirectory.dir("singlejar")) {
            include("manifest.json")
        }
        from(earlyShadow.flatMap { it.archiveFile }.map { zipTree(it) }) {
            exclude("manifest.json", "META-INF/MANIFEST.MF")
        }
        from(pluginShadow.flatMap { it.archiveFile }.map { zipTree(it) }) {
            exclude("manifest.json", "META-INF/MANIFEST.MF")
        }
        from(rootProject.file("LICENSE")) {
            into("META-INF")
        }
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        manifest.attributes("Hytale-Release" to releaseVersion, "Hytale-Pre-Release" to preVersion)
        val hyinitJar = providers.gradleProperty("hyinitJar")
        val launcher = project(":early").extensions.getByType<JavaToolchainService>()
            .launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) }
        val servers = listOf(releaseVersion to "fingerprintServer", preVersion to "fingerprintServerPre").map { (version, name) ->
            version to project(":early").configurations.named(name)
        }
        inputs.files(hyinitJar.map { listOf(it) }.orElse(listOf()))
        servers.forEach { (_, server) -> inputs.files(server) }
        doLast {
            check(hyinitJar.isPresent) { "Set -PhyinitJar=<path to Hyinit.jar> to record Mixin fingerprints" }
            val command = mutableListOf(launcher.get().executablePath.asFile.path, "-jar", hyinitJar.get(),
                "--write-fingerprints", archiveFile.get().asFile.path)
            servers.forEach { (expected, server) ->
                val jar = server.get().singleFile
                val actual = java.util.jar.JarFile(jar).use { it.manifest.mainAttributes.getValue("Implementation-Version") }
                check(actual == expected) { "Expected Hytale $expected, found $actual in $jar" }
                command += "--fingerprint-server=$actual=$jar"
            }
            providers.exec { commandLine(command) }.result.get()
        }
    }
}
