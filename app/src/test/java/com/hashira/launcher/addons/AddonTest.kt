package com.hashira.launcher.addons

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** The add-on validator is what stands between a file somebody wrote and the phone, so it is tested with care. */
class AddonTest {
    // Unit tests run from the app module folder
    private val examples = File("../examples/addons")
    private val assets = File("src/main/assets/addons")

    private fun invalid(json: String, contains: String) {
        val error = assertThrows(IllegalArgumentException::class.java) { parseAddon(json) }
        assertTrue("\"${error.message}\" should contain \"$contains\"", error.message!!.contains(contains))
    }

    // ---- the files that ship with the project ----
    @Test
    fun everyExampleIsValid() {
        val files = examples.listFiles { f -> f.extension == "json" }!!
        assertTrue(files.isNotEmpty())
        files.forEach { f -> parseAddon(f.readText()) }
    }

    @Test
    fun theBundledRecipesAreTheExamples() {
        val fromAssets = assets.listFiles()!!.associate { it.name to it.readText() }
        val fromExamples = examples.listFiles { f -> f.extension == "json" }!!.associate { it.name to it.readText() }
        assertEquals(fromExamples, fromAssets)
    }

    @Test
    fun everyRecipeInTheGuidesIsValid() {
        for (guide in listOf("addons.md", "addons.es.md", "addons.ja.md")) {
            val text = File("../docs/$guide").readText()
            val blocks = Regex("```json\n([\\s\\S]*?)```").findAll(text).map { it.groupValues[1] }
            // The Tasker snippet is only a fragment of an add-on
            blocks.filter { it.trimStart().startsWith("{") && it.contains("\"name\"") }.forEach { parseAddon(it) }
        }
    }

    // ---- mistakes an author can make ----
    @Test
    fun notJson() = invalid("{oops", "valid JSON")

    @Test
    fun aTypoIsNamed() {
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"ok_wen":{"field":"level","gt":1}}}""", "unknown key \"ok_wen\" in show")
        invalid("""{"name":"A","sorce":{"type":"battery"}}""", "unknown key \"sorce\"")
    }

    @Test
    fun sourceProblems() {
        invalid("""{"name":"A"}""", "source is missing")
        invalid("""{"name":"A","source":{"type":"ftp"}}""", "source.type must be")
        invalid("""{"name":"A","hosts":["x.com"],"source":{"type":"http_json","url":"http://x.com/a"}}""", "plain https")
        invalid("""{"name":"A","hosts":["x.com"],"source":{"type":"http_status","url":"https://y.com/"}}""", "must be listed in hosts")
        invalid("""{"name":"A","hosts":["10.0.0.5"],"source":{"type":"tcp","host":"10.0.0.5","port":70000}}""", "1 to 65535")
        invalid("""{"name":"A","source":{"type":"tcp","host":"10.0.0.5","port":22}}""", "must be listed in hosts")
    }

    @Test
    fun showProblems() {
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"style":"icon"}}""", "needs show.icon")
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"label":"this label is too long"}}""", "12 characters")
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"ok_color":"pink"}}""", "colors are")
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"ok_when":{"field":"level"}}}""", "needs one of")
        invalid("""{"name":"A","source":{"type":"battery"},"show":{"format":{"decimals":12}}}""", "0 to 8")
    }

    @Test
    fun actionProblems() {
        invalid("""{"name":"A","source":{"type":"battery"},"on_tap":{"type":"shell"}}""", "on_tap.type must be")
        invalid("""{"name":"A","source":{"type":"battery"},"on_tap":{"type":"open_settings","panel":"root"}}""", "on_tap.panel")
        invalid("""{"name":"A","source":{"type":"battery"},"notify":{"when":"bad"}}""", "notify.text")
        invalid("""{"name":"A","source":{"type":"audio"},"on_tap":{"type":"set_volume","volume":150}}""", "0 to 100")
    }

    @Test
    fun automaticActionsAreRestricted() {
        val ok = parseAddon("""{"name":"A","source":{"type":"audio"},"show":{"ok_when":{"field":"playing","equals":true}},"auto":{"when":"while_bad","type":"set_volume","volume":0}}""")
        assertEquals(AddonAuto("while_bad", AddonAction.SetVolume(0)), ok.auto)
        // Anything that repeats on every check must be harmless
        invalid("""{"name":"A","source":{"type":"audio"},"auto":{"when":"while_bad","type":"open_app","package":"com.example.app"}}""", "only works with set_volume")
        invalid("""{"name":"A","source":{"type":"audio"},"auto":{"when":"always","type":"set_volume","volume":0}}""", "auto.when must be")
        invalid("""{"name":"A","source":{"type":"audio"},"auto":{"when":"bad","type":"set_volume"}}""", "auto.volume is required")
        assertNull(parseAddon("""{"name":"A","source":{"type":"audio"}}""").auto)
    }

    // ---- limits ----
    @Test
    fun internetSourcesAreCheckedAtMostEveryFiveMinutes() {
        val web = parseAddon("""{"name":"A","hosts":["a.com"],"every_minutes":1,"source":{"type":"http_status","url":"https://a.com/"}}""")
        assertEquals(5, web.everyMinutes)
        val local = parseAddon("""{"name":"A","every_minutes":1,"source":{"type":"network"}}""")
        assertEquals(1, local.everyMinutes)
    }

    @Test
    fun onlyAddonsThatConnectHaveEndpoints() {
        assertTrue(parseAddon("""{"name":"A","source":{"type":"storage"}}""").endpoints().isEmpty())
        val tcp = parseAddon("""{"name":"A","hosts":["192.168.1.20"],"source":{"type":"tcp","host":"192.168.1.20","port":2283}}""")
        assertEquals(listOf("192.168.1.20:2283"), tcp.endpoints())
    }

    // ---- conditions ----
    @Test
    fun conditions() {
        assertTrue(AddonCondition("f", "equals", true).test(true))
        assertTrue(AddonCondition("f", "equals", 5).test("5"))
        assertTrue(AddonCondition("f", "not_equals", "a").test("b"))
        assertTrue(AddonCondition("f", "contains", "VPN").test("my vpn"))
        assertTrue(AddonCondition("f", "gt", 20).test(25))
        assertTrue(!AddonCondition("f", "gt", 20).test(20))
        assertTrue(AddonCondition("f", "lt", 10).test(5))
        assertTrue(!AddonCondition("f", "gt", 20).test("abc"))
    }

    // ---- what is shown ----
    @Test
    fun valuesAreFormatted() {
        val btc = parseAddon(
            """{"name":"B","hosts":["a.com"],"source":{"type":"http_json","url":"https://a.com/x"},
               "show":{"icon":"₿","text_field":"p","trend":true,"format":{"decimals":0,"prefix":"$","group":true}}}"""
        )
        assertEquals("\$76,975 ▲", btc.displayText("76975.0", 1, Locale.US))
        assertEquals("\$76,975 ▼", btc.displayText("76975", -1, Locale.US))
        assertEquals("\$1,235", btc.displayText("1234.5", 0, Locale.US))
        val plain = parseAddon("""{"name":"B","source":{"type":"battery"},"show":{"text_field":"level"}}""")
        assertEquals("76975", plain.displayText("76975.0", 0, Locale.US))
        assertEquals("Chile", plain.displayText("Chile", 0, Locale.US))
    }

    @Test
    fun theValuesAList() {
        val data = JSONObject("""{"a":1,"b":{"c":"x","d":[10,20]}}""")
        assertEquals(listOf("a = 1", "b.c = x", "b.d.0 = 10", "b.d.1 = 20"), flattenJson(data))
        assertEquals(20, jsonPath(data, "b.d.1"))
        assertNull(jsonPath(data, "b.zzz"))
    }
}
