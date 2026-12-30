package com.myselfmanager.wear.core

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which modules the watch's main list shows, in which order, and what it says when none is on. */
class ShownModulesTest {
    private fun module(moduleId: String, moduleTitle: String) = object : WatchModule {
        override val id = moduleId
        override val title = moduleTitle
        override val icon = 0
        override val route = moduleId

        override fun NavGraphBuilder.screens(nav: NavHostController) {}
    }

    private val workout = module("workout", "Workout")
    private val lists = module("lists", "Lists")
    private val tasks = module("tasks", "Tasks")

    @Test
    fun onlyTheModulesOnOnThePhoneInItsOrder() {
        val all = listOf(workout, lists)
        // The phone's order; a phone module with no side on the watch is skipped.
        assertEquals(listOf(lists, workout), shownModules(all, listOf("mind", "lists", "workout")))
        // Lists is off on the phone.
        assertEquals(listOf(workout), shownModules(all, listOf("workout", "vitals")))
        assertEquals(emptyList<WatchModule>(), shownModules(all, emptyList()))
    }

    @Test
    fun everyOneUntilThePhoneSays() {
        assertEquals(listOf(workout, lists), shownModules(listOf(workout, lists), null))
    }

    @Test
    fun noneOnNamesWhatToTurnOn() {
        assertEquals("Nothing for the watch is on. Turn on Workout in Settings → Modules on your phone.", noneOnText(listOf(workout)))
        assertEquals(
            "Nothing for the watch is on. Turn on Workout, Lists or Tasks in Settings → Modules on your phone.",
            noneOnText(listOf(workout, lists, tasks)),
        )
    }
}
