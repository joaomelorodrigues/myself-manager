import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What the app and the Myself Manager Server say to each other: plain serializable classes, no Android.
// The app uses them from :core (Android and iOS); the server (:server) on the JVM.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.myselfmanager.app.sharelink"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 28
        withHostTest {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
