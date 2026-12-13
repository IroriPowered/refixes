import java.net.URI
import java.util.jar.JarFile

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "refixes"

includeBuild("build-logic")

include(
    "early",
    "plugin",
    "shared"
)

fun serverVersion(channel: String, property: String, jarProperty: String): String {
    val pin = providers.gradleProperty(property).orNull
    val jar = providers.gradleProperty(jarProperty).orNull?.trim().orEmpty()
    val version = when {
        jar.isNotEmpty() -> JarFile(file(jar)).use {
            val actual = requireNotNull(it.manifest?.mainAttributes?.getValue("Implementation-Version")) {
                "$jar has no Implementation-Version"
            }
            require(pin == null || pin == actual) { "$jar is Hytale $actual, not $pin" }
            actual
        }
        pin != null -> pin
        else -> {
            check(!gradle.startParameter.isOffline) { "Offline builds need -P$property=<version> or -P$jarProperty=<path>" }
            val url = URI("https://maven.hytale.com/$channel/com/hypixel/hytale/Server/maven-metadata.xml")
            val xml = url.toURL().openConnection().apply {
                connectTimeout = 10000
                readTimeout = 20000
            }.getInputStream().bufferedReader().use { it.readText() }
            requireNotNull(Regex("<latest>([^<]+)</latest>").find(xml)?.groupValues?.get(1)?.trim()) {
                "No latest Hytale version at $url"
            }
        }
    }
    require(version.matches(Regex("[0-9][0-9A-Za-z._-]*"))) { "Invalid Hytale version: $version" }
    logger.lifecycle("Hytale $channel: $version")
    return version
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            val release = serverVersion("release", "hytaleVersion", "hytaleServerJar")
            library("compileHytale", "com.hypixel.hytale", "Server").version(release)
            val pre = serverVersion("pre-release", "hytalePreVersion", "hytaleServerJarPre")
            library("compileHytale-pre", "com.hypixel.hytale", "Server").version(pre)
        }
    }
}
