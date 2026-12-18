package com.willfp.libreforge.effects.impl

import com.willfp.eco.core.blocks.Blocks
import com.willfp.eco.core.blocks.matches
import com.willfp.eco.core.config.interfaces.Config
import com.willfp.eco.core.integrations.antigrief.AntigriefManager
import com.willfp.eco.util.simplify
import com.willfp.libreforge.ArgType
import com.willfp.libreforge.NoCompileData
import com.willfp.libreforge.arguments
import com.willfp.libreforge.effects.templates.MineBlockEffect
import com.willfp.libreforge.getIntFromExpression
import com.willfp.libreforge.triggers.TriggerData
import com.willfp.libreforge.triggers.TriggerParameter
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import kotlin.math.abs

object EffectMineRadiusOneDeep : MineBlockEffect<NoCompileData>("mine_radius_one_deep") {
    override val description = "Mines blocks in a radius around the triggered block, only one layer deep. The layer lies on the face of the block the player hit, or always flat if plane is set to horizontal."
    override val categories = setOf("world")

    override val parameters = setOf(
        TriggerParameter.PLAYER
    )

    override val arguments = arguments {
        require(
            "radius",
            "You must specify the radius to break!",
            description = "The radius of blocks to break in the flat layer. Supports expressions.",
            type = ArgType.EXPRESSION,
            example = "3 + %level% / 20"
        )
        optional(
            "prevent_trigger",
            description = "Whether breaking these blocks should prevent triggering further effects.",
            type = ArgType.BOOLEAN,
            default = "false"
        )
        optional(
            "disable_on_sneak",
            description = "Whether the effect should be disabled while the player is sneaking.",
            type = ArgType.BOOLEAN,
            default = "false"
        )
        optional(
            "no_corners",
            description = "Whether corner blocks at the edge of the radius should be excluded.",
            type = ArgType.BOOLEAN,
            default = "false"
        )
        optional(
            "whitelist",
            description = "A list of blocks that are allowed to be broken. If omitted, all blocks are eligible.",
            type = ArgType.BLOCK_LIST,
            default = "[]"
        )
        optional(
            "blacklisted_blocks",
            description = "A list of blocks that should never be broken by this effect.",
            type = ArgType.BLOCK_LIST,
            default = "[]"
        )
        optional(
            "check_hardness",
            description = "Whether blocks harder than the triggered block should be skipped.",
            type = ArgType.BOOLEAN,
            default = "true"
        )
        optional(
            "plane",
            description = "The orientation of the flat layer. 'facing' lays it on the face of the triggered " +
                    "block the player is looking at (falling back to the look direction when the player's " +
                    "line of sight misses the block), 'look' always uses the dominant axis of the look " +
                    "direction, 'horizontal' always uses the flat layer at the triggered block's Y.",
            type = ArgType.STRING,
            default = "facing",
            choices = listOf("facing", "look", "horizontal")
        )
    }

    override fun onTrigger(config: Config, data: TriggerData, compileData: NoCompileData): Boolean {
        val block = data.block ?: data.location?.block ?: return false
        val player = data.player ?: return false

        val radius = config.getIntFromExpression("radius", data)

        val preventTriggers = config.getBool("prevent_trigger")

        if (player.isSneaking && config.getBool("disable_on_sneak")) {
            return false
        }

        val whitelist = config.getStringsOrNull("whitelist")?.map { Blocks.lookup(it) }
        val blacklist = config.getStrings("blacklisted_blocks").map { Blocks.lookup(it) }

        val blocks = mutableSetOf<Block>()

        val ignoreVector = when (config.getStringOrNull("plane")?.lowercase()) {
            "horizontal" -> Vector(0.0, 1.0, 0.0)
            "look" -> player.location.direction.simplify()
            else -> hitFaceNormal(player, block) ?: player.location.direction.simplify()
        }

        for (x in (-radius..radius)) {
            for (y in (-radius..radius)) {
                for (z in (-radius..radius)) {
                    if (ignoreVector.x != 0.0 && x != 0) {
                        continue
                    }

                    if (ignoreVector.y != 0.0 && y != 0) {
                        continue
                    }

                    if (ignoreVector.z != 0.0 && z != 0) {
                        continue
                    }

                    if (x == 0 && y == 0 && z == 0) {
                        continue
                    }

                    if (config.getBool("no_corners")) {
                        val atXCorner = abs(x) == radius
                        val atYCorner = abs(y) == radius
                        val atZCorner = abs(z) == radius

                        if (atXCorner && atYCorner
                            || atXCorner && atZCorner
                            || atYCorner && atZCorner
                        ) {
                            continue
                        }
                    }

                    val toBreak = block.world.getBlockAt(
                        block.location.clone().add(x.toDouble(), y.toDouble(), z.toDouble())
                    )

                    if (toBreak.location.blockY !in block.world.minHeight..block.world.maxHeight) {
                        continue
                    }

                    if (blacklist.matches(toBreak)) {
                        continue
                    }

                    if (whitelist != null) {
                        if (!whitelist.matches(toBreak)) {
                            continue
                        }
                    }

                    if (config.getBoolOrNull("check_hardness") != false) {
                        if (Blocks.hardness(toBreak) > Blocks.hardness(block)) {
                            continue
                        }
                    }

                    if (Blocks.hardness(toBreak) < 0) {
                        continue
                    }

                    if (toBreak.type == Material.AIR) {
                        continue
                    }

                    if (!AntigriefManager.canBreakBlock(player, toBreak)) {
                        continue
                    }

                    blocks.add(toBreak)
                }
            }
        }

        player.breakBlocksSafely(blocks, preventTriggers)

        return true
    }

    /**
     * The normal of the face of [block] the player's line of sight enters, or null when it misses.
     *
     * Intersects the eye ray with the block's full cube instead of ray tracing the world: no block
     * reads (safe on any Folia region thread), and it still works when the block is already gone.
     */
    private fun hitFaceNormal(player: Player, block: Block): Vector? {
        val eye = player.eyeLocation
        val direction = eye.direction
        if (direction.lengthSquared() == 0.0) {
            return null
        }

        val cube = BoundingBox.of(block)
        val hit = cube.rayTrace(eye.toVector(), direction, 16.0) ?: return null

        return hit.hitBlockFace?.direction
    }
}
