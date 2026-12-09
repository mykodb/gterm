package cn.mykodb.gterm.block

import cn.mykodb.gterm.api.TerminalAccess
import cn.mykodb.gterm.api.TerminalHost
import cn.mykodb.gterm.network.TerminalClipboardPayload
import cn.mykodb.gterm.network.TerminalViewPayload
import cn.mykodb.gterm.registry.GTermBlockEntities
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.neoforged.neoforge.network.PacketDistributor
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 最小终端方块实体：一个 [TerminalDevice] + 内置 shell + 观看者列表。
 *
 * 它同时是"宿主"的参考实现：别的模组在自己的方块实体上实现 [TerminalHost]，
 * 就能复用同一套界面和协议。
 */
class TerminalBlockEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(GTermBlockEntities.TERMINAL.get(), pos, state), TerminalHost {

    private val device = TerminalDevice(cols = 80, rows = 24, name = "gterm-terminal")

    override val terminal: TerminalAccess get() = device

    /** 正在看这块终端的玩家：剪贴板事件只发给他们。 */
    private val viewers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    init {
        device.onClipboardWrite = { text -> broadcastClipboard(0, text) }
        device.onClipboardQuery = { broadcastClipboard(1, "") }
    }

    override fun onLoad() {
        super.onLoad()
        if (level?.isClientSide == false) device.start()
    }

    /** 给某个玩家推一帧（[open] = true 时客户端会新建界面）。 */
    fun sendView(
        player: ServerPlayer,
        topLine: Int = -1,
        replay: Boolean = false,
        open: Boolean = false,
    ) {
        PacketDistributor.sendToPlayer(
            player,
            TerminalViewPayload(worldPosition, device.view(topLine, replay), open),
        )
    }

    fun addViewer(player: ServerPlayer) {
        viewers.add(player.uuid)
    }

    fun removeViewer(player: ServerPlayer) {
        viewers.remove(player.uuid)
    }

    fun onClipboardReply(text: String) {
        device.supplyClipboard(text)
    }

    private fun broadcastClipboard(mode: Int, text: String) {
        val server = level?.server ?: return
        if (viewers.isEmpty()) return
        for (uuid in viewers) {
            val player = server.playerList.getPlayer(uuid) ?: continue
            PacketDistributor.sendToPlayer(
                player,
                TerminalClipboardPayload(worldPosition, mode, text.take(MAX_CLIPBOARD_CHARS)),
            )
        }
    }

    private companion object {
        const val MAX_CLIPBOARD_CHARS = 8192
    }
}