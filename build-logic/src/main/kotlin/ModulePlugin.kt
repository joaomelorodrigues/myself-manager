import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * One of the app's modules (`modules/<name>`, plugin id `myself.module`): a Kotlin Multiplatform
 * library for Android and iOS on top of `:core`, built the way `:core` is. Its Android namespace is
 * `com.myself.app.<name>`. It has no resources of its own (it uses `:core`'s `Res`) and no tests
 * (they are `:shared`'s). Its own build file adds only what it needs beyond the skeleton: another
 * module, the watch link.
 */
class ModulePlugin : Plugin<Project> {
    override fun apply(project: Project): Unit = with(project) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

        val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
        fun lib(alias: String) = catalog.findLibrary(alias).get()

        extensions.configure<KotlinMultiplatformExtension> {
            extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                namespace = "com.myself.app.${project.name}"
                compileSdk {
                    version = release(37) {
                        minorApiLevel = 2
                    }
                }
                minSdk = 28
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
        }
    }
}
