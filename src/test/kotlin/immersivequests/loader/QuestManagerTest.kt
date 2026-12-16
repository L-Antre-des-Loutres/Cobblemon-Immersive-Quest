package immersivequests.loader

import immersivequests.TestMinecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackLocationInfo
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.repository.PackSource
import net.minecraft.server.packs.resources.MultiPackResourceManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.Optional
import kotlin.io.path.createParentDirectories
import kotlin.io.path.writeText

class QuestManagerTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `loads chapters and quests from a datapack`() {
        writeChapter("pack")
        writeQuest("pack", "first_quest", "Pokémon")

        reload("pack")

        assertEquals(id("chapter_1"), QuestManager.library.chapters.single().id)
        assertEquals(id("first_quest"), QuestManager.library.quests.single().id)
        assertEquals("Pokémon", QuestManager.library.quests.single().title.string)
        assertTrue(QuestManager.library.problems.isEmpty())
    }

    @Test
    fun `subfolders are part of the id`() {
        writeChapter("pack")
        writeQuest("pack", "lake/first", "Title")

        reload("pack")

        assertEquals(id("lake/first"), QuestManager.library.quests.single().id)
    }

    @Test
    fun `later datapack replaces the same quest`() {
        writeChapter("pack")
        writeQuest("pack", "first_quest", "Old")
        writeQuest("later_pack", "first_quest", "New")

        reload("pack", "later_pack")

        assertEquals("New", QuestManager.library.quests.single().title.string)
    }

    @Test
    fun `reload forgets fixed mistakes`() {
        writeChapter("pack")
        write("pack", "quests/first_quest", "{")
        reload("pack")
        assertTrue(QuestManager.library.quests.isEmpty())
        assertEquals(1, QuestManager.library.problems.size)

        writeQuest("pack", "first_quest", "Fixed")
        reload("pack")

        assertEquals("Fixed", QuestManager.library.quests.single().title.string)
        assertTrue(QuestManager.library.problems.isEmpty())
    }

    @Test
    fun `reports mistakes in dialogues until they are fixed`() {
        writeChapter("pack")
        writeQuest("pack", "first_quest", "Title")
        writeDialogue("pack", "my_pack:typo")
        reload("pack")
        assertEquals(
            listOf("my_pack:professor: this dialogue uses quest \"my_pack:typo\", which is not loaded"),
            QuestManager.library.problems.map { it.toString() },
        )

        writeDialogue("pack", "my_pack:first_quest")
        reload("pack")
        assertTrue(QuestManager.library.problems.isEmpty())
    }

    private fun writeDialogue(pack: String, quest: String) =
        folder.resolve("$pack/data/my_pack/dialogues/professor.json").createParentDirectories()
            .writeText("""{"initializationAction": "q.player.immersivequests_complete_quest('$quest')"}""")

    private fun writeChapter(pack: String) = write(pack, "chapters/chapter_1", """{"title": "Chapter title"}""")

    private fun writeQuest(pack: String, name: String, title: String) =
        write(pack, "quests/$name", """{"title": "$title", "text": "T", "chapter": "my_pack:chapter_1"}""")

    private fun write(pack: String, file: String, text: String) =
        folder.resolve("$pack/data/my_pack/cobblemon_immersive_quests/$file.json").createParentDirectories().writeText(text)

    private fun reload(vararg packs: String) {
        val resources = packs.map {
            val info = PackLocationInfo(it, Component.literal(it), PackSource.DEFAULT, Optional.empty())
            PathPackResources(info, folder.resolve(it))
        }
        MultiPackResourceManager(PackType.SERVER_DATA, resources).use { QuestManager.reload(it) }
    }

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
