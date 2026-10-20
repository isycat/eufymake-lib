// eufymake-lib: builds eufyMake Studio projects (.empf) in Kotlin and writes them, so an app can export straight to
// eufyMake. A single-module library with no UI, consumed by cardSTUDIO as a composite build (like compose-lib) or from
// jitpack.
plugins {
    kotlin("jvm") version "2.1.21"
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    `java-library`
    `maven-publish`
}

group = "com.github.isycat"
version = "v1.0.0"

// Declared here as well as in settings.gradle.kts: a plugin that adds its own project repository makes Gradle ignore
// the settings list for this project.
repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
    // Everything public is a promise to the apps that use this library, so it has to be marked public on purpose.
    explicitApi()
}

dependencies {
    // EmpfFile exposes the project's JSON as kotlinx.serialization JsonObjects, so callers get the library too.
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
}

java {
    withSourcesJar()
}

tasks.test {
    useJUnitPlatform()
    // Opt-in checks against real files: `-Pempf.example=<a project eufyMake saved>` (SavedProjectTest), and
    // `-Pempf.sheetSpec=<cards.json> -Pempf.sheetOut=<project.empf>` (SheetExportTest). Without them they're skipped.
    for (name in listOf("empf.example", "empf.sheetSpec", "empf.sheetOut")) {
        val value = providers.gradleProperty(name).orElse("")
        inputs.property(name, value)
        systemProperty(name, value.get())
    }
    // A real eufyMake project is 100 MB or more, and reading one back holds it decrypted, unzipped and parsed. A sheet-sized
    // layer is ~500 MB while SheetExportTest composes it.
    maxHeapSize = "3g"
}

// Both run as part of `check`: ktlint for formatting (style in .editorconfig), detekt for code smells
// (config/detekt/detekt.yml).
ktlint {
    version.set("1.8.0")
    coloredOutput.set(false) // the report files are read by people and scripts, not a terminal
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("config/detekt/detekt.yml"))
    parallel = true
}

// detekt 1.23 must run on the Kotlin compiler it was built with; this build's Kotlin 2.1 would otherwise be resolved
// into its classpath, and detekt refuses to start.
configurations.matching { it.name == "detekt" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion(io.gitlab.arturbosch.detekt.getSupportedKotlinVersion())
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            groupId = "com.github.isycat"
            artifactId = "eufymake-lib"
            version = project.version.toString()

            from(components["java"])

            pom {
                name.set("eufymake-lib")
                description.set("Build and write eufyMake Studio project files (.empf) from Kotlin")
                url.set("https://github.com/isycat/eufymake-lib")
                developers {
                    developer {
                        id.set("isycat")
                        name.set("isycat")
                    }
                }
            }
        }
    }
}
