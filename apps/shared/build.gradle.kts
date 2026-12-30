// The whole app: the modules on top of :core, the iOS framework (Shared) and the app's own tests. Built
// like a module (myselfmanager.module); it has no resources of its own, and the Compose plugin puts :core's and
// each module's in the iOS framework.
plugins {
    id("myselfmanager.module")
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets.commonMain.dependencies {
        // The modules, each its own Gradle module (modules/<name>).
        implementation(project(":modules:lists"))
        implementation(project(":modules:tasks"))
        implementation(project(":modules:network"))
        implementation(project(":modules:mind"))
        implementation(project(":modules:workout"))
        implementation(project(":modules:vitals"))
        implementation(project(":modules:meals"))
    }
}
