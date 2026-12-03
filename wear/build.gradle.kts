import java.util.Properties

// Myself on the Galaxy Watch (Wear OS): the app the skeleton (:wear:core) and the modules with a
// side on the watch (Workout: :modules:workout:wear) are installed in, as :app is the phone's.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
val hasReleaseKeystore = keystorePropertiesFile.exists()
if (hasReleaseKeystore) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

android {
    namespace = "com.myself.wear"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // The same id and the same signing key as the phone app: the Data Layer only connects an
        // app to itself. A debug phone build pairs with a debug watch build, release with release.
        applicationId = "com.myself.app"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // The release code (R8, not debuggable, with the libraries' baseline profiles) signed with
        // the debug key: as fast as a release, and it pairs with a debug build of the phone app.
        // ./gradlew :wear:assembleOptimized
        create("optimized") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    implementation(project(":wear:core"))
    // The modules with a side on the watch.
    implementation(project(":modules:workout:wear"))

    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    // Play services bring fragment 1.2; the Activity Result API needs 1.3 or later.
    implementation(libs.androidx.fragment)
}
