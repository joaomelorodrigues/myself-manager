// The watch app's skeleton, as :core is the phone app's: the main list of the modules that are on
// on the phone, the theme, and the link that says which modules are on. It imports no module; each
// module's watch side (Workout's: :modules:workout:wear) implements its WatchModule.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.myselfmanager.wear.core"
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
}

dependencies {
    api(project(":wearlink"))

    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    api(libs.wear.compose.material3)
    api(libs.wear.compose.foundation)
    api(libs.wear.compose.navigation)
    api(libs.lifecycle.viewmodel.compose)
    api(libs.lifecycle.runtime.compose)
    api(libs.coroutines.android)
    api(libs.coroutines.play.services)
    api(libs.play.services.wearable)

    testImplementation(libs.junit)
}
