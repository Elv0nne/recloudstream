package com.lagradost.cloudstream3.utils

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataStoreFolderTest {

    private class RecordingEditor : SharedPreferences.Editor {
        val values = linkedMapOf<String, Any?>()
        var applyCount = 0

        override fun putString(key: String, value: String?): SharedPreferences.Editor =
            apply { values[key] = value }

        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor =
            apply { this.values[key] = values }

        override fun putInt(key: String, value: Int): SharedPreferences.Editor =
            apply { values[key] = value }

        override fun putLong(key: String, value: Long): SharedPreferences.Editor =
            apply { values[key] = value }

        override fun putFloat(key: String, value: Float): SharedPreferences.Editor =
            apply { values[key] = value }

        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor =
            apply { values[key] = value }

        override fun remove(key: String): SharedPreferences.Editor =
            apply { values.remove(key) }

        override fun clear(): SharedPreferences.Editor =
            apply { values.clear() }

        override fun commit(): Boolean = true

        override fun apply() {
            applyCount++
        }
    }

    @Test
    fun `getFolderName joins folder and path with slash`() {
        assertEquals("bookmarks/123", DataStore.getFolderName("bookmarks", "123"))
        assertEquals("acc/sub/key", DataStore.getFolderName("acc/sub", "key"))
    }

    @Test
    fun `Editor setKeyRaw writes supported primitive and string-set types and applies`() {
        val raw = RecordingEditor()
        val editor = Editor(raw)

        editor.setKeyRaw("b", true)
        editor.setKeyRaw("i", 42)
        editor.setKeyRaw("s", "hello")
        editor.setKeyRaw("f", 1.5f)
        editor.setKeyRaw("l", 999L)
        editor.setKeyRaw("set", setOf("a", "b"))
        editor.setKeyRaw("badSet", setOf(1, 2))
        editor.apply()

        assertEquals(true, raw.values["b"])
        assertEquals(42, raw.values["i"])
        assertEquals("hello", raw.values["s"])
        assertEquals(1.5f, raw.values["f"])
        assertEquals(999L, raw.values["l"])
        assertEquals(setOf("a", "b"), raw.values["set"])
        assertFalse(raw.values.containsKey("badSet"))
        assertTrue(raw.applyCount == 1)
    }
}
