package immersivequests.loader

import immersivequests.TestMinecraft
import immersivequests.model.WhenLocked
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class ReadChaptersTest {
    @Test
    fun `reads title and order`() {
        val library = read("chapter_1" to """{"title": "Pokémon Lake", "order": 2}""")

        val chapter = library.chapters.single()
        assertEquals(id("chapter_1"), chapter.id)
        assertEquals("Pokémon Lake", chapter.title.string)
        assertEquals(2, chapter.order)
        assertTrue(library.problems.isEmpty())
    }

    @Test
    fun `order defaults to zero`() {
        assertEquals(0, read("a" to """{"title": "A"}""").chapters.single().order)
    }

    @Test
    fun `reads how it appears when locked`() {
        assertEquals(WhenLocked.HIDDEN, read("a" to """{"title": "A"}""").chapters.single().whenLocked)
        assertEquals(WhenLocked.UNKNOWN, read("a" to """{"title": "A", "when_locked": "unknown"}""").chapters.single().whenLocked)
    }

    @Test
    fun `accepts translatable title`() {
        val library = read("a" to """{"title": {"translate": "my.key"}}""")

        assertEquals(Component.translatable("my.key"), library.chapters.single().title)
    }

    @Test
    fun `sorts by order then id`() {
        val library = read(
            "b" to """{"title": "B", "order": 1}""",
            "a" to """{"title": "A", "order": 1}""",
            "c" to """{"title": "C", "order": 0}""",
        )

        assertEquals(listOf(id("c"), id("a"), id("b")), library.chapters.map { it.id })
    }

    @Test
    fun `ignores unknown fields`() {
        val library = read("a" to """{"title": "A", "colour": "red"}""")

        assertEquals(1, library.chapters.size)
        assertTrue(library.problems.isEmpty())
    }

    @Test
    fun `reads file with byte order mark`() {
        val library = read("a" to "\uFEFF" + """{"title": "A"}""")

        assertEquals(1, library.chapters.size)
        assertTrue(library.problems.isEmpty())
    }

    @Test
    fun `reports missing title`() {
        assertProblem("\"title\" is missing", """{"order": 1}""")
    }

    @Test
    fun `reports bad title`() {
        assertProblem("\"title\" is not valid text", """{"title": 5}""")
        assertProblem("\"title\" is not valid text", """{"title": []}""")
        assertProblem("\"title\" is not valid text", """{"title": null}""")
    }

    @Test
    fun `reports bad order`() {
        assertProblem("\"order\" must be a whole number", """{"title": "A", "order": "first"}""")
        assertProblem("\"order\" must be a whole number", """{"title": "A", "order": 1.5}""")
    }

    @Test
    fun `broken file does not stop others`() {
        val library = read(
            "trailing_comma" to """{"title": "A",}""",
            "empty" to "",
            "list" to "[]",
            "valid" to """{"title": "Valid"}""",
        )

        assertEquals(listOf(id("valid")), library.chapters.map { it.id })
        assertEquals(setOf(id("trailing_comma"), id("empty"), id("list")), library.problems.map { it.file }.toSet())
        assertTrue(library.problems.all { it.message.string.startsWith("not valid JSON: ") }, library.problems.toString())
    }

    private fun assertProblem(message: String, text: String) {
        val library = read("bad" to text)

        assertTrue(library.chapters.isEmpty())
        assertEquals("my_pack:bad: $message", library.problems.single().toString())
    }

    private fun read(vararg files: Pair<String, String>) =
        QuestLoader.load(files.associate { (name, text) -> id(name) to text }, emptyMap())

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
