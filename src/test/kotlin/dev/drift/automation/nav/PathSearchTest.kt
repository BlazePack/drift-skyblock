package dev.drift.automation.nav

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PathSearchTest {
    /** Stone floor at y=69 (feet at 70), 40x40, with blocks placed on top. */
    private class World(val size: Int = 40) : WalkGrid {
        val placed = HashMap<Triple<Int, Int, Int>, BlockInfo>()
        override fun block(x: Int, y: Int, z: Int): BlockInfo? {
            if (x !in 0 until size || z !in 0 until size) return null
            return placed[Triple(x, y, z)] ?: if (y <= 69) BlockInfo.FULL else BlockInfo.AIR
        }

        fun wall(z: Int, height: Int, block: BlockInfo = BlockInfo.FULL, except: Set<Int> = emptySet()) {
            for (x in 0 until size) if (x !in except) for (y in 0 until height) placed[Triple(x, 70 + y, z)] = block
        }
    }

    private val fence = BlockInfo(listOf(BlockBox(0.0, 0.0, 0.375, 1.0, 1.5, 0.625)))
    private val slab = BlockInfo(listOf(BlockBox(0.0, 0.0, 0.0, 1.0, 0.5, 1.0)))
    private val stairsSouth = BlockInfo(
        listOf(BlockBox(0.0, 0.0, 0.0, 1.0, 0.5, 1.0), BlockBox(0.0, 0.5, 0.5, 1.0, 1.0, 1.0)),
    )

    private fun find(world: World, goalZ: Double = 30.5, goalX: Double = 10.5): FoundPath? {
        val space = WalkSpace(world)
        val start = assertNotNull(space.nearestSpot(10.5, 70.0, 5.5))
        val search = PathSearch(space, start, PathGoal(goalX, 70.0, goalZ, 0.1))
        search.run { false }
        assertTrue(search.finished)
        return search.result
    }

    @Test
    fun `open floor is a straight line`() {
        val path = assertNotNull(find(World()))
        assertTrue(path.reachesGoal)
        assertEquals(26, path.spots.size)
        assertTrue(path.spots.all { it.x == 10 })
    }

    @Test
    fun `goes around a wall through its only gap`() {
        val world = World().apply { wall(15, 3, except = setOf(30)) }
        val path = assertNotNull(find(world))
        assertTrue(path.reachesGoal)
        assertTrue(path.spots.any { it.x == 30 && it.z == 15 })
    }

    @Test
    fun `jumps a one block wall but not a fence or a two block wall`() {
        val low = assertNotNull(find(World().apply { wall(15, 1) }))
        assertTrue(low.reachesGoal)
        assertTrue(low.spots.any { it.z == 15 && it.height == 71.0 })
        assertFalse(assertNotNull(find(World().apply { wall(15, 1, fence) })).reachesGoal)
        assertFalse(assertNotNull(find(World().apply { wall(15, 2) })).reachesGoal)
    }

    @Test
    fun `slabs and stairs are walked, full blocks are jumped`() {
        fun needsJump(block: BlockInfo): Boolean {
            val space = WalkSpace(World().apply { wall(15, 1, block) })
            val to = assertNotNull(space.nearestSpot(10.5, if (block === slab) 70.5 else 71.0, 15.5))
            assertEquals(15, to.z)
            return space.needsJump(10.5, 14.5, 70.0, to)
        }
        assertTrue(needsJump(BlockInfo.FULL))
        assertFalse(needsJump(slab))
        assertFalse(needsJump(stairsSouth))
    }

    @Test
    fun `does not squeeze under a low ceiling`() {
        val world = World().apply {
            for (x in 0 until 40) if (x != 3) placed[Triple(x, 71, 15)] = BlockInfo.FULL
        }
        val path = assertNotNull(find(world))
        assertTrue(path.spots.filter { it.z == 15 }.all { it.x == 3 })
    }

    @Test
    fun `never touches lava and never drops into a pit`() {
        val lava = BlockInfo(emptyList(), hazard = true)
        val world = World().apply {
            for (x in 0 until 40) if (x != 25) placed[Triple(x, 69, 15)] = lava
            for (x in 0 until 40) if (x != 4) for (y in 60..69) placed[Triple(x, y, 22)] = BlockInfo.AIR
        }
        val path = assertNotNull(find(world))
        assertTrue(path.reachesGoal)
        assertTrue(path.spots.filter { it.z == 15 }.all { it.x == 25 })
        assertTrue(path.spots.filter { it.z == 22 }.all { it.x == 4 })
    }

    @Test
    fun `every move is one block sideways and at most one jump up`() {
        val world = World().apply { wall(12, 1); wall(18, 3, except = setOf(20)); wall(24, 1, slab) }
        val path = assertNotNull(find(world))
        path.spots.zipWithNext { a, b ->
            assertTrue(abs(a.x - b.x) <= 1 && abs(a.z - b.z) <= 1)
            assertTrue(b.height - a.height <= 1.2)
        }
    }

    @Test
    fun `heads for the edge of the loaded world when the goal is beyond it`() {
        val path = assertNotNull(find(World(), goalZ = 90.5))
        assertFalse(path.reachesGoal)
        assertTrue(path.spots.last().z >= 37)
    }

    @Test
    fun `gives up when closed in`() {
        val world = World().apply {
            for (x in 9..11) for (z in 4..6) if (x != 10 || z != 5) for (y in 70..72) placed[Triple(x, y, z)] = BlockInfo.FULL
        }
        assertNull(find(world))
    }

    @Test
    fun `straight walking stops at obstacles`() {
        val space = WalkSpace(World().apply { placed[Triple(10, 70, 12)] = BlockInfo.FULL })
        val far = assertNotNull(space.spot(10, 70, 20))
        assertFalse(space.straightWalk(10.5, 5.5, 70.0, far))
        assertTrue(space.straightWalk(13.5, 5.5, 70.0, assertNotNull(space.spot(13, 70, 20))))
    }
}
