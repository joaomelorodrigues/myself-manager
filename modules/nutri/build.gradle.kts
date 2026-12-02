// Nutrition: meal plan, recipes and fasting. Uses Workout's gym days and Health's food log.
plugins {
    id("myself.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":modules:workout"))
        implementation(project(":modules:vitals"))
    }
}
