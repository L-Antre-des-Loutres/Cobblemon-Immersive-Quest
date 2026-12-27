package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.ZoneInfo
import immersivequests.storage.Zones
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ZonesCategoryTest {
    private val server = ZoneInfo(Zones.DEFAULT, "Server", 0, emptySet())
    private val spawn = ZoneInfo(UUID.randomUUID(), "Spawn", 25, setOf(ClaimSetting.DOORS))
    private val here = Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5)

    private fun shown(lines: List<TeamLine>) = lines.filterIsInstance<TeamText>()
        .map { line -> (listOf(line.text.string) + line.buttons.map { "[${it.label.string}]" }).joinToString(" ") }

    @Test
    fun `each zone has a line`() {
        assertEquals(listOf("Zones (2):", "Server - 0 chunks [View]", "Spawn - 25 chunks [View]"), shown(ZonesCategory.list(listOf(server, spawn))))
    }

    @Test
    fun `the default zone cannot be deleted, and the others in two clicks`() {
        assertEquals(listOf("Server - 0 chunks [Map] [Back]"), shown(ZonesCategory.header(server)))
        assertEquals(listOf("Spawn - 25 chunks [Map] [Delete] [Back]"), shown(ZonesCategory.header(spawn)))
        assertEquals("Confirm?", ZonesCategory.header(spawn).single().buttons[1].confirm?.string)
    }

    @Test
    fun `a zone shows what players can do`() {
        val checks = ZonesCategory.permissions(spawn).filterIsInstance<TeamCheck>()

        assertEquals(ClaimSetting.entries.map { it == ClaimSetting.DOORS }, checks.map { it.ticked })
    }

    @Test
    fun `the map outlines the zone and starts with a square of 3 by 3`() {
        val owner = ClaimMap.Owner(spawn.id, "Spawn", null, listOf(here))
        val lines = ZonesCategory.map(spawn, ClaimMap(here, listOf(owner)), here, null)

        assertEquals(owner, lines.filterIsInstance<TeamMap>().single().own)
        assertEquals(true, "Around you: 3 x 3 [Size] [Add] [Remove]" in shown(lines))
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
