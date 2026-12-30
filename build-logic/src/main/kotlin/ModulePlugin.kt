import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * One of the app's modules (`modules/<name>`, plugin id `myselfmanager.module`): a Kotlin Multiplatform
 * library for Android and iOS on top of `:core`, built the way `:core` is. Its Android namespace is
 * `com.myselfmanager.app.<name>`. Its own resources (the icons and files only it uses) are in its
 * `src/commonMain/composeResources`, read through its `Res` (`com.myselfmanager.app.<name>.resources`); the
 * rest are `:core`'s. Its tests are
 * its own: `commonTest` runs on the JVM and in the iOS simulator, `androidHostTest` holds the
 * Robolectric and Roborazzi ones, and both use the fakes of `:testing`. Its own build file adds
 * only what it needs beyond the skeleton: another module, the watch link. `:testing` and
 * `:shared` (the modules together, and the iOS framework) are built with it too.
 */
class ModulePlugin : Plugin<Project> {
    override fun apply(project: Project): Unit = with(project) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        // Compose resources: its own, and :core's in its iOS tests.
        pluginManager.apply("org.jetbrains.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

        val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
        fun lib(alias: String) = catalog.findLibrary(alias).get()

        extensions.configure<KotlinMultiplatformExtension> {
            extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                namespace = "com.myselfmanager.app.${project.name}"
                compileSdk {
                    version = release(37) {
                        minorApiLevel = 2
                    }
                }
                minSdk = 28
                // So its Robolectric tests find :core's resources.
                androidResources {
                    enable = true
                }
                withHostTest {
                    isIncludeAndroidResources = true
                    isReturnDefaultValues = true
                }
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                }
            }

            // The iOS framework is :shared's, which has every module in it.
            iosArm64()
            iosSimulatorArm64()

            compilerOptions {
                optIn.addAll(
                    "kotlin.time.ExperimentalTime",
                    "kotlin.uuid.ExperimentalUuidApi",
                    "kotlin.concurrent.atomics.ExperimentalAtomicApi",
                )
                freeCompilerArgs.add("-Xexpect-actual-classes")
            }

            sourceSets.all {
                languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
                languageSettings.optIn("kotlinx.cinterop.BetaInteropApi")
            }
            sourceSets.getByName("commonMain").dependencies {
                // The skeleton every module is installed in.
                api(project(":core"))
                listOf(
                    "compose-runtime", "compose-foundation", "compose-animation", "compose-ui",
                    "compose-ui-backhandler", "compose-material3", "compose-resources",
                    "lifecycle-viewmodel-compose", "lifecycle-runtime-compose",
                    "coroutines-core", "serialization-json", "atomicfu", "ktor-client-core",
                ).forEach { implementation(lib(it)) }
            }
            sourceSets.getByName("androidMain").dependencies {
                listOf("core-ktx", "activity-compose", "coroutines-android").forEach { implementation(lib(it)) }
            }
            sourceSets.getByName("commonTest").dependencies {
                implementation(kotlin("test"))
                listOf("coroutines-test", "ktor-client-mock", "okio-fakefilesystem").forEach { implementation(lib(it)) }
                if (project.path != ":testing") implementation(project(":testing"))
            }
            sourceSets.getByName("androidHostTest").dependencies {
                listOf(
                    "junit", "robolectric", "roborazzi", "roborazzi-compose",
                    "androidx-compose-ui-test-junit4", "androidx-compose-ui-test-manifest",
                ).forEach { implementation(lib(it)) }
                implementation(project.dependencies.platform(lib("androidx-compose-bom")))
            }
        }

        extensions.getByType<ComposeExtension>().extensions.configure<ResourcesExtension>("resources") {
            packageOfResClass = "com.myselfmanager.app.${project.name}.resources"
            val hasResources = file("src/commonMain/composeResources").isDirectory
            generateResClass = if (hasResources) ResourcesExtension.ResourceClassGeneration.Always else ResourcesExtension.ResourceClassGeneration.Never
        }

        tasks.withType(Test::class.java).configureEach {
            systemProperty("roborazzi.test.record", "true")
            systemProperty("robolectric.graphicsMode", "NATIVE")
        }
    }
}
