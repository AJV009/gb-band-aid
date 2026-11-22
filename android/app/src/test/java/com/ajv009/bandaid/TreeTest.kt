package com.ajv009.bandaid

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.tree.TreeJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The button tree: edits, safety of moves, JSON forms and problem flags. */
class TreeTest {
    private val ping = Action("a_ping", "Ping", "#112233", "bolt", Safety.HOLD, Does.ServerAction("s1", "act1", true))
    private val lights = Action("a_lights", "Lights", null, null, Safety.NONE,
        Does.Webhook("s1", "POST", "/hook/secret-path", "{\"k\":1}", "$.text"))
    private val garage = Folder("f_garage", "Garage", children = listOf(ping))
    private val base = Tree(1, Folder("root", "Band-Aid", children = listOf(garage, lights)))

    @Test fun defaultTree() {
        assertEquals(Tree(1, Folder("root", "Band-Aid")), Tree.default())
    }

    @Test fun addMoveRemoveBumpVersion() {
        val added = base.add("root", Folder("f_x", "X"))
        assertEquals(2, added.version)
        val moved = added.move("a_lights", "f_x", 0)
        assertEquals(3, moved.version)
        assertEquals("f_x", moved.parentOf("a_lights")?.id)
        val removed = moved.remove("a_lights")
        assertEquals(4, removed.version)
        assertNull(removed.find("a_lights"))
    }

    @Test fun moveIntoOwnDescendantRefused() {
        val t = base.add("f_garage", Folder("f_in", "In"))
        assertEquals(t, t.move("f_garage", "f_in", 0))
        assertEquals(t, t.move("f_garage", "f_garage", 0))
    }

    @Test fun removeFolderRemovesChildren() {
        val t = base.remove("f_garage")
        assertNull(t.find("a_ping"))
        assertNull(t.find("f_garage"))
        assertEquals(2, t.version)
    }

    @Test fun updateReplacesNode() {
        val t = base.update(ping.copy(label = "Pong"))
        assertEquals("Pong", (t.find("a_ping") as Action).label)
    }

    @Test fun displayHasNoSecrets() {
        val text = TreeJson.display(base).toString()
        for (bad in listOf("serverId", "server", "path", "body", "url", "secret-path", "act1")) assertFalse(bad, text.contains(bad))
        assertTrue(text.contains("\"risky\":true"))
        assertTrue(text.contains("\"layout\":\"rows\""))
    }

    @Test fun roundTrip() {
        assertEquals(base, TreeJson.fromJson(JSONObject(TreeJson.toJson(base).toString())))
    }

    @Test fun unknownFieldsIgnored() {
        val j = TreeJson.toJson(base)
        j.put("extra", 1)
        j.getJSONObject("root").put("future", "x")
        assertEquals(base, TreeJson.fromJson(j))
    }

    @Test fun problemsFlagButKeep() {
        val servers = listOf(Hook(id = "s1", name = "Home", url = "https://x"))
        assertEquals(emptyMap<String, String>(), base.problems(servers))
        assertEquals(mapOf("a_ping" to "server missing", "a_lights" to "server missing"), base.problems(emptyList()))
        assertEquals(mapOf("a_ping" to "action gone"), base.problems(servers, mapOf("s1" to setOf("other"))))
        assertEquals(emptyMap<String, String>(), base.problems(servers, mapOf("s1" to emptySet())))
        assertEquals(ping, base.find("a_ping"))
    }

    @Test fun idsLookRight() {
        assertTrue(Regex("n_[0-9a-z]{8}").matches(Tree.newId()))
    }

    @Test fun malformedRootDoesNotThrow() {
        val missing = TreeJson.fromJson(JSONObject("{\"version\":4}"))
        assertEquals(Tree(4, Tree.default().root), missing)
        val act = TreeJson.fromJson(JSONObject(
            "{\"version\":2,\"root\":{\"id\":\"x\",\"kind\":\"action\",\"label\":\"X\"}}"))
        assertEquals("root", act.root.id)
        assertEquals("x", act.root.children.single().id)
    }

    @Test fun nonObjectChildKeptAndFlagged() {
        val j = JSONObject("{\"root\":{\"id\":\"root\",\"kind\":\"folder\",\"label\":\"R\",\"children\":[5]}}")
        val t = TreeJson.fromJson(j)
        val kid = t.root.children.single() as Action
        assertEquals("Unreadable item", kid.label)
        assertEquals("server missing", t.problems(emptyList())[kid.id])
    }

    @Test fun missingIdGetsGeneratedAndNullColorStaysNull() {
        val j = JSONObject("{\"root\":{\"id\":\"root\",\"kind\":\"folder\",\"label\":\"R\",\"children\":" +
            "[{\"kind\":\"action\",\"label\":\"A\",\"color\":null}]}}")
        val a = TreeJson.fromJson(j).root.children.single() as Action
        assertTrue(Regex("n_[0-9a-z]{8}").matches(a.id))
        assertNull(a.color)
    }

    @Test fun moveRootRefused() {
        assertEquals(base, base.move("root", "f_garage", 0))
    }

    @Test fun tilesRoundTrip() {
        val t = base.update(garage.copy(layout = com.ajv009.bandaid.tree.Layout.TILES))
        assertEquals(t, TreeJson.fromJson(JSONObject(TreeJson.toJson(t).toString())))
    }

    @Test fun duplicateIdsReIdOnLoad() {
        val json = JSONObject("""{"version":2,"root":{"id":"root","kind":"folder","children":[
            {"id":"a","label":"One","kind":"action","do":{"type":"server","server":"s1","action":"x"}},
            {"id":"a","label":"Two","kind":"action","do":{"type":"server","server":"s1","action":"y"}},
            {"id":"f","label":"F","kind":"folder","children":[
              {"id":"a","label":"Three","kind":"action","do":{"type":"server","server":"s1","action":"z"}},
              {"id":"root","label":"Four","kind":"action","do":{"type":"server","server":"s1","action":"w"}}]}]}}""")
        val t = TreeJson.fromJson(json)
        val ids = mutableListOf<String>()
        fun walk(n: com.ajv009.bandaid.tree.Node) { ids += n.id; if (n is Folder) n.children.forEach(::walk) }
        walk(t.root)
        assertEquals(ids.size, ids.toSet().size)
        assertEquals("One", t.find("a")?.label)
        assertEquals("root", t.root.id)
    }

    @Test fun labelRoundTripAndEdits() {
        val t = base.add("root", Label("l_1", "Garage things"))
        val back = TreeJson.fromJson(TreeJson.toJson(t))
        assertEquals(t, back)
        assertEquals(Label("l_1", "Garage things"), back.find("l_1"))
        assertEquals("l_1", TreeJson.toJson(t).getJSONObject("root").getJSONArray("children").getJSONObject(2).let { if (it.getString("kind") == "label") it.getString("id") else "" })
        val moved = t.move("l_1", "f_garage", 0)
        assertEquals("f_garage", moved.parentOf("l_1")?.id)
        assertNull(moved.remove("l_1").find("l_1"))
        assertEquals("Renamed", (t.update(Label("l_1", "Renamed")).find("l_1") as Label).label)
        assertTrue(t.problems(emptyList()).keys.none { it == "l_1" })
    }

    @Test fun displayLabelAndRisky() {
        val t = base.add("root", Label("l_1", "Heading"))
        val kids = TreeJson.display(t).getJSONObject("root").getJSONArray("children")
        val label = kids.getJSONObject(2)
        assertEquals(listOf("id", "label", "kind"), label.keys().asSequence().toList().sorted().let { listOf("id", "label", "kind").filter { k -> k in it } })
        assertEquals("label", label.getString("kind")); assertEquals("l_1", label.getString("id")); assertEquals("Heading", label.getString("label"))
        assertEquals(3, label.length())
        val garageKids = kids.getJSONObject(0).getJSONArray("children")
        assertTrue(garageKids.getJSONObject(0).getBoolean("risky"))
        assertFalse(kids.getJSONObject(1).has("risky"))
        assertFalse(garageKids.getJSONObject(0).has("safety"))
    }

    /** The wire version is +/-version, so a stored 0 or negative version must never reach the band. */
    @Test fun versionClampedToAtLeastOneOnRead() {
        for (v in listOf(0, -3)) assertEquals(1, TreeJson.fromJson(JSONObject("{\"version\":$v}")).version)
        assertEquals(7, TreeJson.fromJson(JSONObject("{\"version\":7}")).version)
    }
}
