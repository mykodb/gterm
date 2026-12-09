package cn.mykodb.gterm.network

import cn.mykodb.gterm.api.TerminalHost
import cn.mykodb.gterm.block.TerminalBlockEntity
import cn.mykodb.gterm.client.TerminalClient
import cn.mykodb.gterm.terminal.TerminalRequest
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.network.PacketDistributor
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** gterm 自己的网络包：一帧视图、刷新请求、输入、剪贴板。 */
object GTermPayloads {

    /** 每个玩家 40ms 最多刷新一次（客户端 20Hz 轮询，再快就是浪费带宽）。 */
    private val lastViewRequest: MutableMap<UUID, Long> = ConcurrentHashMap()

    private const val MAX_INPUT_CHARS = 8192
    private const val MAX_DISTANCE_SQR = 64.0

    fun register(event: RegisterPayloadHandlersEvent) {
        val registrar = event.registrar("1")

        registrar.playToClient(
            TerminalViewPayload.TYPE,
            TerminalViewPayload.STREAM_CODEC,
        ) { payload, _ -> TerminalClient.onView(payload) }

        registrar.playToClient(
            TerminalClipboardPayload.TYPE,
            TerminalClipboardPayload.STREAM_CODEC,
        ) { payload, _ -> TerminalClient.onClipboard(payload) }

        registrar.playToServer(
            TerminalRequestPayload.TYPE,
            TerminalRequestPayload.STREAM_CODEC,
        ) { payload, context -> onRequest(payload, context.player() as? ServerPlayer) }

        registrar.playToServer(
            TerminalInputPayload.TYPE,
            TerminalInputPayload.STREAM_CODEC,
        ) { payload, context -> onInput(payload, context.player() as? ServerPlayer) }

        registrar.playToServer(
            TerminalClipboardReplyPayload.TYPE,
            TerminalClipboardReplyPayload.STREAM_CODEC,
        ) { payload, context -> onClipboardReply(payload, context.player() as? ServerPlayer) }
    }

    private fun onRequest(payload: TerminalRequestPayload, player: ServerPlayer?) {
        player ?: return
        val host = hostAt(player, payload.pos) ?: return
        val request = payload.request

        if (request.action == TerminalRequest.ACTION_VIEW) {
            val now = System.nanoTime()
            val last = lastViewRequest[player.uuid] ?: 0L
            if (now - last < 40_000_000L) return
            lastViewRequest[player.uuid] = now
        }

        val be = player.level().getBlockEntity(payload.pos) as? TerminalBlockEntity
        when (request.action) {
            TerminalRequest.ACTION_VIEW -> be?.addViewer(player)
            TerminalRequest.ACTION_LEAVE -> be?.removeViewer(player)
            else -> host.terminal.action(request.action)
        }

        PacketDistributor.sendToPlayer(
            player,
            TerminalViewPayload(
                payload.pos,
                host.terminal.view(request.topLine, request.replay),
            ),
        )
    }

    private fun onInput(payload: TerminalInputPayload, player: ServerPlayer?) {
        player ?: return
        val host = hostAt(player, payload.pos) ?: return
        if (payload.bytes.isNotEmpty()) {
            host.terminal.input(payload.bytes.take(MAX_INPUT_CHARS))
        }
    }

    private fun onClipboardReply(payload: TerminalClipboardReplyPayload, player: ServerPlayer?) {
        player ?: return
        if (player.distanceToSqr(Vec3.atCenterOf(payload.pos)) > MAX_DISTANCE_SQR) return
        val be = player.level().getBlockEntity(payload.pos) as? TerminalBlockEntity ?: return
        be.onClipboardReply(payload.text)
    }

    private fun hostAt(player: ServerPlayer, pos: BlockPos): TerminalHost? {
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE_SQR) return null
        return player.level().getBlockEntity(pos) as? TerminalHost
    }
}