plugins {
    id("cc.irori.refixes.build.java")
}

val hyinitApi = rootProject.files("libs/hyinit-api-0.6.0.jar")

dependencies {
    implementation(project(":shared"))
    compileOnly(project(":early"))
    compileOnly(hyinitApi)
}

base {
    archivesName.set("refixes-plugin")
}

val hytalePre = extra["hytalePre"]!!

val sharedPre: SourceSet by sourceSets.creating {
    java.setSrcDirs(sourceSets.main.get().java.srcDirs)
}

dependencies {
    sharedPre.compileOnlyConfigurationName(hytalePre)
    sharedPre.compileOnlyConfigurationName(project(":early"))
    sharedPre.compileOnlyConfigurationName(project(":shared"))
    sharedPre.compileOnlyConfigurationName(hyinitApi)
}

tasks.named<JavaCompile>(sharedPre.compileJavaTaskName) {
    javaCompiler.set(javaToolchains.compilerFor { languageVersion.set(JavaLanguageVersion.of(27)) })
}

tasks.named("classes") { dependsOn(sharedPre.classesTaskName) }

tasks {
    withType<JavaCompile>().configureEach {
        dependsOn(":early:shadowJar")
    }
}
