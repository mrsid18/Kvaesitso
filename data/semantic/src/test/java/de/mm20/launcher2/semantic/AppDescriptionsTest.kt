package de.mm20.launcher2.semantic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppDescriptionsTest {
    @Test
    fun readsALinePerPackage() {
        assertEquals(
            mapOf("com.example.maps" to "Find the way", "com.example.notes" to "Write things down"),
            parseDescriptions("""{"com.example.maps":" Find the\nway ","com.example.notes":"Write things down","a.b":""}"""),
        )
        assertEquals(300, parseDescriptions("""{"a.b":"${"x".repeat(1000)}"}""").getValue("a.b").length)
    }

    @Test
    fun rejectsEverythingElse() {
        for (json in listOf("", "[]", "\"text\"", "{\"a\":1}", "{\"a\":null}", "{\"a\":{}}", "{\"a\":\"b\"")) {
            assertThrows(json, IllegalArgumentException::class.java) { parseDescriptions(json) }
        }
    }
}
