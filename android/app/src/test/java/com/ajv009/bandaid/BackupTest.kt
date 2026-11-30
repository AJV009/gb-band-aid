package com.ajv009.bandaid

import com.ajv009.bandaid.bridge.Caller
import com.ajv009.bandaid.data.Backup
import com.ajv009.bandaid.data.Delivery
import com.ajv009.bandaid.data.Entry
import com.ajv009.bandaid.data.ImportResult
import com.ajv009.bandaid.data.Replacement
import com.ajv009.bandaid.data.SettingsState
import com.ajv009.bandaid.data.Snapshot
import com.ajv009.bandaid.data.Source
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.routing.Route
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.PressStyle
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup file: round trip, partial files keep what they leave out, foreign files are refused. */
class BackupTest {
    private val home = Hook("s_home", "Home", "https://home.example/trigger", "tok-1", Hook.Kind.TRIGGER)
    private val ha = Hook("s_ha", "Lights hub", "https://hub.example", "", Hook.Kind.WEBHOOK)
    private val settings = SettingsState(
        transcribeOnPhone = false, modelId = "whisper-small.en", hooks = listOf(home, ha), defaultHookId = "s_ha",
        webhookSendAudio = true, keepAudio = false, replacements = listOf(Replacement("light", "lights")),
        routesEnabled = true, routes = listOf(Route("r1", "lights, light", "s_ha", true)), pauseAudioWhileSpeaking = false,
    )
    private val tree = Tree(7, Folder("root", "Band-Aid", children = listOf(
        Folder("f_g", "Garage", children = listOf(
            Action("a_open", "Open", "#1F1F20", "unlock", Safety.HOLD, Does.ServerAction("s_home", "p81c", true)))),
        Action("a_l", "Lights", null, null, Safety.NONE, Does.Webhook("s_ha", "POST", "/x", "{}", "$.text")),
    )))
    private val callers = listOf(Caller("com.example.gb", "Gadgetbridge", "AA:BB"))
    private val history = listOf(
        Entry("e1", 1000, Source.WATCH, 2000, transcript = "hello", delivery = Delivery.SENT),
        Entry("e2", 2000, Source.BAND_BUTTON, 0, label = "Open", delivery = Delivery.FAILED, error = "Server didn't answer"),
    )
    private val full = Snapshot(settings, tree, callers, history)
    private val empty = Snapshot(SettingsState(), Tree.default(), emptyList(), emptyList())

    @Test fun roundTripEquals() {
        val result = Backup.import(Backup.export(full), empty) as ImportResult.Ok
        assertEquals(full, result.snapshot)
    }

    @Test fun formatAndShapeMatchTheSpec() {
        val o = JSONObject(Backup.export(full))
        assertEquals("bandaid-backup/1", o.getString("format"))
        assertEquals("tok-1", o.getJSONArray("servers").getJSONObject(0).getString("token"))
        assertEquals("trigger", o.getJSONArray("servers").getJSONObject(0).getString("kind"))
        val voice = o.getJSONObject("voice")
        for (k in listOf("routes", "routesEnabled", "defaultHookId", "replacements", "modelId", "keepAudio",
            "webhookSendAudio", "transcribeOnPhone", "pauseAudioWhileSpeaking")) assertTrue("voice.$k", voice.has(k))
        assertEquals("com.example.gb", o.getJSONArray("callers").getJSONObject(0).getString("pkg"))
        assertEquals(7, o.getJSONObject("tree").getInt("version"))
        assertEquals(2, o.getJSONArray("history").length())
    }

    @Test fun olderBackupWithoutPauseKeyPausesByDefault() {
        val o = JSONObject(Backup.export(full))
        o.getJSONObject("voice").remove("pauseAudioWhileSpeaking")
        val result = Backup.import(o.toString(), full) as ImportResult.Ok
        assertEquals(true, result.snapshot.settings.pauseAudioWhileSpeaking)
        assertEquals(false, (Backup.import(Backup.export(full), empty) as ImportResult.Ok).snapshot.settings.pauseAudioWhileSpeaking)
    }

    @Test fun missingTreeKeepsCurrentTree() {
        val o = JSONObject(Backup.export(full))
        o.remove("tree")
        val current = full.copy(tree = Tree(3, Folder("root", "Mine")))
        val result = Backup.import(o.toString(), current) as ImportResult.Ok
        assertEquals(current.tree, result.snapshot.tree)
        assertEquals(full.settings, result.snapshot.settings)
        assertEquals(history, result.snapshot.history)
    }

    @Test fun missingSectionsKeepCurrent() {
        val o = JSONObject().put("format", "bandaid-backup/1")
            .put("servers", JSONObject(Backup.export(full)).getJSONArray("servers"))
        val result = Backup.import(o.toString(), empty.copy(callers = callers)) as ImportResult.Ok
        assertEquals(listOf(home, ha), result.snapshot.settings.hooks)
        assertEquals(SettingsState().modelId, result.snapshot.settings.modelId)
        assertEquals(callers, result.snapshot.callers)
        assertEquals(Tree.default(), result.snapshot.tree)
    }

    @Test fun unknownFormatRefused() {
        for (text in listOf("""{"format":"other/9"}""", """{"servers":[]}""", "not json", "[]")) {
            val r = Backup.import(text, full)
            assertEquals(text, ImportResult.Refused("Not a Band-Aid backup"), r)
        }
    }

    @Test fun badHistoryEntryIsSkipped() {
        val o = JSONObject(Backup.export(full))
        o.getJSONArray("history").put(JSONObject().put("junk", 1))
        val result = Backup.import(o.toString(), empty) as ImportResult.Ok
        assertEquals(history, result.snapshot.history)
    }

    @Test fun oneBadServerKeepsTheGoodOnes() {
        val o = JSONObject(Backup.export(full))
        o.getJSONArray("servers").put(1).put(JSONObject.NULL).put("text")
        val result = Backup.import(o.toString(), empty) as ImportResult.Ok
        assertEquals(listOf(home, ha), result.snapshot.settings.hooks)
        assertEquals(3, result.skipped)
    }

    @Test fun oneBadRouteKeepsTheGoodOnes() {
        val o = JSONObject(Backup.export(full))
        o.getJSONObject("voice").getJSONArray("routes").put(7)
        val result = Backup.import(o.toString(), empty) as ImportResult.Ok
        assertEquals(settings.routes, result.snapshot.settings.routes)
        assertEquals(1, result.skipped)
    }

    @Test fun summaryShowsCountsAndNames() {
        val ok = Backup.import(Backup.export(full), empty) as ImportResult.Ok
        val lines = Backup.summary(ok)
        assertTrue(lines.toString(), "Servers: 2 (Home, Lights hub)" in lines)
        assertTrue("Allowed apps: 1 (com.example.gb)" in lines)
        assertTrue("Buttons: 2" in lines)
        assertTrue("History: 2" in lines)
        assertTrue("Voice settings" in lines)
    }

    @Test fun summaryOnlyListsReplacedSectionsAndSkips() {
        val o = JSONObject().put("format", "bandaid-backup/1").put("servers", org.json.JSONArray().put(1))
        val lines = Backup.summary(Backup.import(o.toString(), full) as ImportResult.Ok)
        assertEquals(listOf("Servers: 0", "Unreadable entries skipped: 1"), lines)
    }

    @Test fun pressStyleRoundTripsAndDefaultsToHold2() {
        val hold = full.copy(settings = settings.copy(pressStyle = PressStyle.HOLD))
        val text = Backup.export(hold)
        assertEquals("hold", JSONObject(text).getString("pressStyle"))
        assertEquals(PressStyle.HOLD, (Backup.import(text, empty) as ImportResult.Ok).snapshot.settings.pressStyle)
        val old = JSONObject(Backup.export(full)).also { it.remove("pressStyle") }
        assertEquals(PressStyle.HOLD2, (Backup.import(old.toString(), empty) as ImportResult.Ok).snapshot.settings.pressStyle)
        val junk = JSONObject(Backup.export(full)).put("pressStyle", "tap")
        assertEquals(PressStyle.HOLD2, (Backup.import(junk.toString(), empty) as ImportResult.Ok).snapshot.settings.pressStyle)
    }

    @Test fun labelsSurviveBackupButAreNotCountedAsButtons() {
        val t = full.copy(tree = tree.add("root", Label("l_1", "Heading")))
        val ok = Backup.import(Backup.export(t), empty) as ImportResult.Ok
        assertEquals(t.tree, ok.snapshot.tree)
        assertTrue("Buttons: 2" in Backup.summary(ok))
    }
}
