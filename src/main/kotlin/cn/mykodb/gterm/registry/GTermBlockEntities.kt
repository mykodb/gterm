package cn.mykodb.gterm.registry

import cn.mykodb.gterm.GTerm
import cn.mykodb.gterm.block.TerminalBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.neoforged.neoforge.registries.DeferredHolder
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

object GTermBlockEntities {
    val TYPES: DeferredRegister<BlockEntityType<*>> =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GTerm.MOD_ID)

    val TERMINAL: DeferredHolder<BlockEntityType<*>, BlockEntityType<TerminalBlockEntity>> =
        TYPES.register(
            "terminal",
            Supplier {
                BlockEntityType(
                    object : BlockEntityType.BlockEntitySupplier<TerminalBlockEntity> {
                        override fun create(pos: BlockPos, state: BlockState): TerminalBlockEntity =
                            TerminalBlockEntity(pos, state)
                    },
                    GTermBlocks.TERMINAL.get(),
                )
            },
        )
}