// Workout on the watch: it trains from the plan the phone's Workout publishes and sends each
// finished workout back to it (Wearable Data Layer, see :wearlink). A WatchModule of :wear:core.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.myselfmanager.wear.workout"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 30
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(project(":wear:core"))

    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.serialization.json)
    // Play services bring fragment 1.2; the permission request (Activity Result API) needs 1.3 or later.
    implementation(libs.androidx.fragment)
    implementation(libs.wear.ongoing)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

tasks.withType<Test>().configureEach {
    systemProperty("roborazzi.test.record", "true")
    systemProperty("robolectric.graphicsMode", "NATIVE")
}
