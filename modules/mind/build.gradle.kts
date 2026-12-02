// Mind: today's session and exercises. Its people come from Network.
plugins {
    id("myself.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":modules:network"))
    }
}
