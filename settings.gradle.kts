pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

// The fallback list. The build declares these itself as well (build.gradle.kts), because a plugin that adds a project
// repository makes Gradle ignore this list, and under Gradle's default PREFER_PROJECT mode the project list is what
// actually resolves. Keep the two in step.
dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "eufymake-lib"
