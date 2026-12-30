pluginManagement {
    // How the modules are built (the myselfmanager.module plugin).
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "myself-manager"

// The apps, and the libraries they share. Their Gradle names stay short (:app, :core),
// so only these lines know which folder each one is in.
val folders = mapOf(
    ":app" to "apps/android",
    ":shared" to "apps/shared",
    ":wear" to "apps/wear",
    ":wear:core" to "apps/wear/core",
    ":server" to "apps/server",
    ":core" to "libs/core",
    ":sharelink" to "libs/sharelink",
    ":wearlink" to "libs/wearlink",
    ":testing" to "libs/testing",
)
folders.keys.forEach { include(it) }
folders.forEach { (path, folder) -> project(path).projectDir = file(folder) }

// The modules, one Gradle module each.
include(":modules:lists")
include(":modules:tasks")
include(":modules:network")
include(":modules:mind")
include(":modules:workout")
include(":modules:workout:wear")
include(":modules:vitals")
include(":modules:meals")
