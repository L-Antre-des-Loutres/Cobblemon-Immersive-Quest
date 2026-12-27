package immersivequests.screen

import immersivequests.TestMinecraft
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class TeamSectionsTest {
    private class Section(name: String) : TeamSection {
        override val title: Component = Component.literal(name)
    }

    @Test
    fun `the team page lists its sections in order`() {
        assertEquals(listOf("My team", "Members", "Invitations", "Claims", "Permissions", "Teams", "Emblem"), TeamSections.sections.map { it.title.string })
    }

    @Test
    fun `added sections come after ours, in order`() {
        val ours = Section("Ours")
        val first = Section("First")
        val second = Section("Second")
        val registry = TeamSectionRegistry(listOf(ours))

        registry.register(first)
        registry.register(second)

        assertEquals(listOf(ours, first, second), registry.sections)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
