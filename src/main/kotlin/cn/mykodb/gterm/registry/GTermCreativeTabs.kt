package cn.mykodb.gterm.registry

import cn.mykodb.gterm.GTerm
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.CreativeModeTabs
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

object GTermCreativeTabs {
    val TABS: DeferredRegister<CreativeModeTab> =
        DeferredRegister.create(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, GTerm.MOD_ID)

    val MAIN = TABS.register(
        "gterm",
        Supplier {
            CreativeModeTab.builder()
                .title(net.minecraft.network.chat.Component.translatable("itemGroup.gterm"))
                .withTabsBefore(CreativeModeTabs.COMBAT)
                .icon { GTermItems.TERMINAL.toStack() }
                .displayItems { _, output -> output.accept(GTermItems.TERMINAL) }
                .build()
        },
    )
}
