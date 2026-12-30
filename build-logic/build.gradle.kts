plugins {
    `kotlin-dsl`
}

/** A plugin of the version catalog as a dependency: its marker, which brings the plugin itself. */
fun Provider<PluginDependency>.asDependency() =
    map { "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version.requiredVersion}" }

dependencies {
    // The root build puts these plugins on the classpath (`apply false`); here they are only compiled against.
    compileOnly(libs.plugins.kotlin.multiplatform.asDependency())
    compileOnly(libs.plugins.android.kmp.library.asDependency())
    compileOnly(libs.plugins.compose.multiplatform.asDependency())
}

gradlePlugin {
    plugins {
        register("module") {
            id = "myselfmanager.module"
            implementationClass = "ModulePlugin"
        }
    }
}
