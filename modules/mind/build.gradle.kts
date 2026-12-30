// Mind: today's session and exercises. Its people come from Network.
plugins {
    id("myselfmanager.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":modules:network"))
    }
}
