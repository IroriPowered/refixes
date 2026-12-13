plugins {
    id("cc.irori.refixes.build.java")
}

val hyinitApi = rootProject.files("libs/hyinit-api-0.6.0.jar")

dependencies {
    implementation(project(":shared"))
    compileOnly(libs.mixin)
    compileOnly(libs.mixinextras)
    compileOnly(hyinitApi)
}

base {
    archivesName.set("refixes-early")
}

val hytalePre = extra["hytalePre"]!!

val sharedPre: SourceSet by sourceSets.creating {
    java.setSrcDirs(sourceSets.main.get().java.srcDirs)
}

dependencies {
    sharedPre.compileOnlyConfigurationName(hytalePre)
    sharedPre.compileOnlyConfigurationName(libs.mixin)
    sharedPre.compileOnlyConfigurationName(libs.mixinextras)
    sharedPre.compileOnlyConfigurationName(hyinitApi)
    sharedPre.compileOnlyConfigurationName(project(":shared"))
}

tasks.named<JavaCompile>(sharedPre.compileJavaTaskName) {
    javaCompiler.set(javaToolchains.compilerFor { languageVersion.set(JavaLanguageVersion.of(27)) })
}

tasks.named("classes") { dependsOn(sharedPre.classesTaskName) }

val fingerprintServer: Configuration by configurations.creating { isTransitive = false }
val fingerprintServerPre: Configuration by configurations.creating { isTransitive = false }

dependencies {
    val localJar = providers.gradleProperty("hytaleServerJar").orNull?.trim().orEmpty()
    fingerprintServer(if (localJar.isNotEmpty()) rootProject.files(localJar) else libs.compileHytale.asProvider())
    fingerprintServerPre(hytalePre)
}
