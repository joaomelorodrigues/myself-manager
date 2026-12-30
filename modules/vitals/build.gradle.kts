// Health: sleep, activity, heart and body, from Health Connect or Apple Health. Reads the workouts for its days.
plugins {
    id("myselfmanager.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":modules:workout"))
    }
}
