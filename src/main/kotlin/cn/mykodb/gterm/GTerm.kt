package cn.mykodb.gterm

import cn.mykodb.gterm.api.TerminalAccess
import cn.mykodb.gterm.api.TerminalHost
import cn.mykodb.gterm.network.GTermPayloads
import cn.mykodb.gterm.network.TerminalViewPayload
import cn.mykodb.gterm.registry.GTermBlockEntities
import cn.mykodb.gterm.registry.GTermBlocks
import cn.mykodb.gterm.registry.GTermCreativeTabs
import cn.mykodb.gterm.registry.GTermItems
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.ModContainer
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.network.PacketDistributor

/**
 * GTerm：一个可独立安装、也可被别的模组内嵌的 ANSI 终端。
 *
 * 内嵌方式（推荐，玩家只装宿主模组）：
 *  - 宿主在 `build.gradle.kts` 里 `implementation(project(":gterm"))` +
 *    `add("jarJar", project(":gterm"))`；
 *  - 代码里用 [terminalAt] 找终端、[openScreen] 开界面。
 *
 * 独立方式：把 gterm 的 jar 单独放进 mods，终端方块可放置、可右键使用。
 */
@Mod(GTerm.MOD_ID)
class GTerm {

    constructor(modEventBus: IEventBus, modContainer: ModContainer) {
        GTermBlocks.BLOCKS.register(modEventBus)
        GTermBlockEntities.TYPES.register(modEventBus)
        GTermItems.ITEMS.register(modEventBus)
        GTermCreativeTabs.TABS.register(modEventBus)
        modEventBus.addListener<net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent> {
            GTermPayloads.register(it)
        }
    }

    companion object {
        const val MOD_ID = "gterm"

        /** 与 gterm/build.gradle.kts 的版本保持一致（单独构建时也是这个值）。 */
        const val VERSION = "0.1.0"

        /** 找到某个坐标上的终端；不是终端/没加载返回 null。 */
        fun terminalAt(level: Level, pos: BlockPos): TerminalAccess? =
            (level.getBlockEntity(pos) as? TerminalHost)?.terminal

        /** 给玩家打开终端界面（服务端调用）。 */
        fun openScreen(player: ServerPlayer, pos: BlockPos) {
            val access = terminalAt(player.level(), pos) ?: return
            PacketDistributor.sendToPlayer(
                player,
                TerminalViewPayload(pos, access.view(-1, true), open = true),
            )
        }
    }
}