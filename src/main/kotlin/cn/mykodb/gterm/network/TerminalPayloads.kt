package cn.mykodb.gterm.network

import cn.mykodb.gterm.GTerm
import cn.mykodb.gterm.terminal.TerminalRequest
import cn.mykodb.gterm.terminal.TerminalView
import net.minecraft.core.BlockPos
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier

private inline fun <reified T : CustomPacketPayload> type(path: String): CustomPacketPayload.Type<T> =
    CustomPacketPayload.Type(Identifier.fromNamespaceAndPath(GTerm.MOD_ID, path))

/** 服务端 -> 客户端：终端一屏。 */
data class TerminalViewPayload(
    val pos: BlockPos,
    val view: TerminalView,
    /** true = 玩家主动打开界面；false = 轮询响应（界面不在就丢弃）。 */
    val open: Boolean = false,
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = type<TerminalViewPayload>("terminal_view")

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalViewPayload> =
            StreamCodec.of(
                { buffer, value ->
                    BlockPos.STREAM_CODEC.encode(buffer, value.pos)
                    ByteBufCodecs.BOOL.encode(buffer, value.open)
                    TerminalViewCodec.encode(buffer, value.view)
                },
                { buffer ->
                    TerminalViewPayload(
                        pos = BlockPos.STREAM_CODEC.decode(buffer),
                        open = ByteBufCodecs.BOOL.decode(buffer),
                        view = TerminalViewCodec.decode(buffer),
                    )
                },
            )
    }
}

/** 客户端 -> 服务端：刷新/滚屏/按钮动作。 */
data class TerminalRequestPayload(
    val pos: BlockPos,
    val request: TerminalRequest = TerminalRequest(),
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = type<TerminalRequestPayload>("terminal_request")

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalRequestPayload> =
            StreamCodec.of(
                { buffer, value ->
                    BlockPos.STREAM_CODEC.encode(buffer, value.pos)
                    ByteBufCodecs.VAR_INT.encode(buffer, value.request.topLine)
                    ByteBufCodecs.BOOL.encode(buffer, value.request.replay)
                    ByteBufCodecs.VAR_INT.encode(buffer, value.request.action)
                },
                { buffer ->
                    TerminalRequestPayload(
                        pos = BlockPos.STREAM_CODEC.decode(buffer),
                        request = TerminalRequest(
                            topLine = ByteBufCodecs.VAR_INT.decode(buffer),
                            replay = ByteBufCodecs.BOOL.decode(buffer),
                            action = ByteBufCodecs.VAR_INT.decode(buffer),
                        ),
                    )
                },
            )
    }
}

/** 客户端 -> 服务端：键盘/鼠标/粘贴的原始输入字节。 */
data class TerminalInputPayload(
    val pos: BlockPos,
    val bytes: String,
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = type<TerminalInputPayload>("terminal_input")

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalInputPayload> =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, TerminalInputPayload::pos,
                ByteBufCodecs.STRING_UTF8, TerminalInputPayload::bytes,
                ::TerminalInputPayload,
            )
    }
}

/** 服务端 -> 客户端：剪贴板操作（mode 0 = 写入，1 = 查询当前内容）。 */
data class TerminalClipboardPayload(
    val pos: BlockPos,
    val mode: Int,
    val text: String,
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = type<TerminalClipboardPayload>("terminal_clipboard")

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalClipboardPayload> =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, TerminalClipboardPayload::pos,
                ByteBufCodecs.VAR_INT, TerminalClipboardPayload::mode,
                ByteBufCodecs.STRING_UTF8, TerminalClipboardPayload::text,
                ::TerminalClipboardPayload,
            )
    }
}

/** 客户端 -> 服务端：剪贴板查询结果（OSC 52 查询的回复）。 */
data class TerminalClipboardReplyPayload(
    val pos: BlockPos,
    val text: String,
) : CustomPacketPayload {

    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE = type<TerminalClipboardReplyPayload>("terminal_clipboard_reply")

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalClipboardReplyPayload> =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, TerminalClipboardReplyPayload::pos,
                ByteBufCodecs.STRING_UTF8, TerminalClipboardReplyPayload::text,
                ::TerminalClipboardReplyPayload,
            )
    }
}