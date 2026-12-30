// The server alone, for apps/server/Dockerfile: the repository's own settings.gradle.kts takes in the
// Android and iOS apps, which need an Android SDK. The Dockerfile puts this file at the build's root.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "myself-manager"

include(":server")
project(":server").projectDir = file("apps/server")
