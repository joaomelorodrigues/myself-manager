/*
 * How the app's Gradle modules are built, shared by them: see ModulePlugin. It reads the same
 * version catalog as the rest of the build.
 */
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
