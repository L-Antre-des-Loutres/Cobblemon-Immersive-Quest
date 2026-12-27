package immersivequests

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TranslationsTest {
    private fun texts(language: String): Map<String, String> {
        val file = checkNotNull(javaClass.getResourceAsStream("/assets/${ImmersiveQuests.MOD_ID}/lang/$language.json"))
        return JsonParser.parseReader(file.reader()).asJsonObject.asMap().mapValues { it.value.asString }
    }

    private val english = texts("en_us")
    private val french = texts("fr_fr")

    @Test
    fun `French has every text of the tablet`() {
        val tablet = english.keys.filter { it.startsWith("${ImmersiveQuests.MOD_ID}.interface.") }
        assertEquals(emptyList<String>(), tablet - french.keys)
    }

    @Test
    fun `French texts replace an English one and have the same values`() {
        french.forEach { (key, text) ->
            assertTrue(key in english, key)
            assertEquals(english.getValue(key).split("%s").size, text.split("%s").size, key)
        }
    }
}
