package cn.mykodb.gterm.registry

import cn.mykodb.gterm.GTerm
import cn.mykodb.gterm.block.TerminalBlock
import net.minecraft.world.level.block.SoundType
import net.neoforged.neoforge.registries.DeferredBlock
import net.neoforged.neoforge.registries.DeferredRegister

object GTermBlocks {
    val BLOCKS: DeferredRegister.Blocks = DeferredRegister.createBlocks(GTerm.MOD_ID)

    /** 最小终端：右键打开，自带内置 shell，可被宿主模组接管。 */
    val TERMINAL: DeferredBlock<TerminalBlock> = BLOCKS.registerBlock("terminal") { properties ->
        TerminalBlock(
            properties
                .strength(2.5f)
                .requiresCorrectToolForDrops()
                .sound(SoundType.METAL),
        )
    }
}