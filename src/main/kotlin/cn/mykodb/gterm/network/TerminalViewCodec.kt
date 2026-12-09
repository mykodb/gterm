package cn.mykodb.gterm.network

import cn.mykodb.gterm.terminal.TerminalView
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec

/**
 * [TerminalView] 的网络编码。
 *
 * 终端内核本身不依赖 Minecraft，所以编解码放在这里；
 * 宿主自己的包可以用它内嵌一屏终端数据（graft 的计算机终端就是这么做的）。
 */
object TerminalViewCodec {

    val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, TerminalView> =
        StreamCodec.of({ buffer, view -> encode(buffer, view) }, { buffer -> decode(buffer) })

    fun encode(buffer: RegistryFriendlyByteBuf, view: TerminalView) {
        ByteBufCodecs.BOOL.encode(buffer, view.enabled)
        ByteBufCodecs.STRING_UTF8.encode(buffer, view.output)
        ByteBufCodecs.VAR_INT.encode(buffer, view.mode)
        ByteBufCodecs.BOOL.encode(buffer, view.replay)
        ByteBufCodecs.VAR_INT.encode(buffer, view.topLine)
        ByteBufCodecs.VAR_INT.encode(buffer, view.maxTop)
        ByteBufCodecs.VAR_INT.encode(buffer, view.minTop)
        ByteBufCodecs.VAR_INT.encode(buffer, view.cursorRow)
        ByteBufCodecs.VAR_INT.encode(buffer, view.cursorCol)
        ByteBufCodecs.BOOL.encode(buffer, view.cursorVisible)
        ByteBufCodecs.VAR_INT.encode(buffer, view.cursorShape)
        ByteBufCodecs.STRING_UTF8.encode(buffer, view.title)
        ByteBufCodecs.STRING_UTF8.encode(buffer, view.prompts)
        ByteBufCodecs.STRING_UTF8.encode(buffer, view.session)
        ByteBufCodecs.STRING_UTF8.encode(buffer, view.sessionCwd)
        ByteBufCodecs.VAR_INT.encode(buffer, view.cols)
        ByteBufCodecs.VAR_INT.encode(buffer, view.rows)
        ByteBufCodecs.BOOL.encode(buffer, view.mouse)
        ByteBufCodecs.BOOL.encode(buffer, view.mouseSgr)
        ByteBufCodecs.BOOL.encode(buffer, view.bracketedPaste)
        ByteBufCodecs.BOOL.encode(buffer, view.foregroundProgram)
    }

    fun decode(buffer: RegistryFriendlyByteBuf): TerminalView = TerminalView(
        enabled = ByteBufCodecs.BOOL.decode(buffer),
        output = ByteBufCodecs.STRING_UTF8.decode(buffer),
        mode = ByteBufCodecs.VAR_INT.decode(buffer),
        replay = ByteBufCodecs.BOOL.decode(buffer),
        topLine = ByteBufCodecs.VAR_INT.decode(buffer),
        maxTop = ByteBufCodecs.VAR_INT.decode(buffer),
        minTop = ByteBufCodecs.VAR_INT.decode(buffer),
        cursorRow = ByteBufCodecs.VAR_INT.decode(buffer),
        cursorCol = ByteBufCodecs.VAR_INT.decode(buffer),
        cursorVisible = ByteBufCodecs.BOOL.decode(buffer),
        cursorShape = ByteBufCodecs.VAR_INT.decode(buffer),
        title = ByteBufCodecs.STRING_UTF8.decode(buffer),
        prompts = ByteBufCodecs.STRING_UTF8.decode(buffer),
        session = ByteBufCodecs.STRING_UTF8.decode(buffer),
        sessionCwd = ByteBufCodecs.STRING_UTF8.decode(buffer),
        cols = ByteBufCodecs.VAR_INT.decode(buffer),
        rows = ByteBufCodecs.VAR_INT.decode(buffer),
        mouse = ByteBufCodecs.BOOL.decode(buffer),
        mouseSgr = ByteBufCodecs.BOOL.decode(buffer),
        bracketedPaste = ByteBufCodecs.BOOL.decode(buffer),
        foregroundProgram = ByteBufCodecs.BOOL.decode(buffer),
    )
}