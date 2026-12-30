// Workout: your plan, sessions and progress, and the link that takes the plan to the watch and brings workouts back (`watch`).
plugins {
    id("myselfmanager.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":wearlink"))
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.play.services.wearable)
        implementation(libs.coroutines.play.services)
    }
    // The player's test draws the exercise GIFs the way the app does.
    sourceSets.getByName("androidHostTest").dependencies {
        implementation(libs.coil2.compose)
        implementation(libs.coil2.gif)
    }
}
