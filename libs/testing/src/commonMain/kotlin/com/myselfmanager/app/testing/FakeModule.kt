package com.myselfmanager.app.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.server.ModuleServer
import com.myselfmanager.app.settings.BackupSection
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/**
 * A module with nothing in it but its id (and its backup field, if given): the skeleton's tests
 * install these with `Modules.install`, since `:core` knows none of the real ones, and a module's
 * tests install one beside it in place of a module it does not depend on.
 */
class FakeModule(
    override val id: String,
    override val backup: BackupSection<*>? = null,
    override val server: ModuleServer? = null,
) : AppModule {
    override val title: String = id.replaceFirstChar { it.uppercase() }
    override val summary: String = ""
    override val icon = Res.drawable.ic_add
    override val tint: Color = Color.White
    override val takesShares: Boolean = false

    @Composable
    override fun controller(): ModuleController = object : ModuleController {}

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) {}

    @Composable
    override fun HomeCard(open: () -> Unit) {}
}

/**
 * The backup field [key] of a module the test does not have, its value kept as it is. Given to a
 * [FakeModule] installed beside the module under test, it lets a file that also holds that
 * module's part (Workout's `workouts`, say) read as it does in the whole app.
 */
fun standInBackup(key: String): BackupSection<JsonElement> =
    BackupSection(key, JsonElement.serializer(), read = { JsonNull }, write = { _, _ -> })
