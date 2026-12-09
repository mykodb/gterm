package cn.mykodb.gterm.registry

import cn.mykodb.gterm.GTerm
import net.neoforged.neoforge.registries.DeferredRegister

object GTermItems {
    val ITEMS: DeferredRegister.Items = DeferredRegister.createItems(GTerm.MOD_ID)

    val TERMINAL = ITEMS.registerSimpleBlockItem(GTermBlocks.TERMINAL)
}
