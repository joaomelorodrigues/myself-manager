pluginManagement {
    // How the modules are built (the myself.module plugin).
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

rootProject.name = "health-sync"
include(":core")
include(":shared")
include(":modules:lists")
include(":modules:tasks")
include(":modules:network")
include(":modules:mind")
include(":modules:workout")
include(":modules:workout:wear")
include(":modules:vitals")
include(":modules:meals")
include(":testing")
include(":app")
include(":wearlink")
include(":sharelink")
include(":server")
include(":wear")
include(":wear:core")
