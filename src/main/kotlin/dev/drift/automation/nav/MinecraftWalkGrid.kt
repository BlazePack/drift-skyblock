package dev.drift.automation.nav

import net.minecraft.core.BlockPos
import net.minecraft.tags.FluidTags
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks

/** Reads the loaded world for the pathfinder. */
class MinecraftWalkGrid(private val level: Level) : WalkGrid {
    private val pos = BlockPos.MutableBlockPos()

    override fun block(x: Int, y: Int, z: Int): BlockInfo? {
        if (!level.hasChunk(x shr 4, z shr 4)) return null
        val state = level.getBlockState(pos.set(x, y, z))
        if (state.isAir) return BlockInfo.AIR
        val fluid = state.fluidState
        return BlockInfo(
            boxes = state.getCollisionShape(level, pos).toAabbs()
                .map { BlockBox(it.minX, it.minY, it.minZ, it.maxX, it.maxY, it.maxZ) },
            hazard = state.block in HAZARDS || fluid.`is`(FluidTags.LAVA),
            water = fluid.`is`(FluidTags.WATER),
        )
    }

    private companion object {
        /** Blocks that hurt, hold or move the player; slime blocks are the hub's launch pads. */
        val HAZARDS: Set<Block> = setOf(
            Blocks.LAVA, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE,
            Blocks.CACTUS, Blocks.MAGMA_BLOCK, Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE,
            Blocks.COBWEB, Blocks.POWDER_SNOW, Blocks.POINTED_DRIPSTONE, Blocks.SLIME_BLOCK,
            Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.END_GATEWAY,
        )
    }
}
