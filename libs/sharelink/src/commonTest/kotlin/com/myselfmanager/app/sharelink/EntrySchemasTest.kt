package com.myselfmanager.app.sharelink

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What an assistant writes is checked before it reaches a phone, and what's wrong is said in plain words. */
class EntrySchemasTest {
    private fun check(collection: String, json: String, module: String = "tasks", id: String = "t1") =
        EntrySchemas.check(module, collection, id, Json.parseToJsonElement(json))

    @Test
    fun aTaskAsTheAppWritesItPasses() {
        assertEquals(emptyList(), check("task", """{"id":"t1","name":"Call Ana","due":"2026-12-15","priority":"high","pos":1.5,"subtasks":[{"id":"s","name":"Number","done":false}]}"""))
        assertEquals(emptyList(), check("task", """{"id":"t1","name":"Call Ana","due":null,"repeat":null,"pos":2}"""))
    }

    @Test
    fun whatIsWrongIsSaidField() {
        assertEquals(listOf("task.name is missing."), check("task", """{"id":"t1"}"""))
        assertEquals(listOf("task.due should be a day, as 2026-12-14."), check("task", """{"id":"t1","name":"x","due":"tomorrow"}"""))
        assertEquals(listOf("task.priority should be one of high, medium, low, null."), check("task", """{"id":"t1","name":"x","priority":"urgent"}"""))
        assertEquals(listOf("task.done should be boolean, not string."), check("task", """{"id":"t1","name":"x","done":"yes"}"""))
        assertTrue(check("task", """{"id":"t1","name":"x","colour":"red"}""").single().startsWith("task.colour isn't one of its fields"))
        assertEquals(listOf("task.id is \"t2\", but the entry is \"t1\"."), check("task", """{"id":"t2","name":"x"}"""))
        assertEquals(listOf("item.rating should be at most 5."), check("item", """{"id":"t1","listId":"l","title":"Dune","rating":6}""", module = "lists"))
        assertEquals(listOf("grocery.quantity should be number or null, not string."), check("grocery", """{"id":"t1","name":"Milk","quantity":"2"}""", module = "meals"))
    }

    @Test
    fun theFoodKeepsWhatElseTheAssistantWritesAndRecordsAreThePhones() {
        assertEquals(emptyList(), check("food", """{"date":"2026-12-14","meals":[{"meal":"lunch","items":[{"name":"Soup"}],"totals":{"kcal":420}}],"day_totals":{"kcal":420,"protein_g":20}}""", module = "vitals", id = "2026-12-14"))
        assertEquals(listOf("vitals's day entries are written by the phone only."), check("day", "{}", module = "vitals"))
        assertEquals(
            emptyList(),
            check(
                "session",
                """{"date":"2026-12-14","week":1,"day":"home","finishedAt":"2026-12-14T19:00:00Z","exercises":[{"id":"0662","name":"Push-up","datasetName":"push-up","sets":[{"reps":10,"done":true}]}],"planId":"home-12","planName":"Full body at home"}""",
                module = "workout",
                id = "2026-12-14_home",
            ),
        )
        assertEquals(listOf("session.finishedAt is missing."), check("session", """{"date":"2026-12-14","week":1,"day":"home"}""", module = "workout", id = "2026-12-14_home"))
        assertEquals(listOf("session id should be 2026-12-14_home."), check("session", """{"date":"2026-12-14","week":1,"day":"home","finishedAt":"2026-12-14T19:00:00Z"}""", module = "workout", id = "other"))
    }
}
