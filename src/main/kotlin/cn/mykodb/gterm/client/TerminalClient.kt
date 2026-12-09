package cn.mykodb.gterm.client

import cn.mykodb.gterm.network.TerminalClipboardPayload
import cn.mykodb.gterm.network.TerminalClipboardReplyPayload
import cn.mykodb.gterm.network.TerminalViewPayload
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.neoforged.neoforge.client.network.ClientPacketDistributor

/** 客户端：把服务端推来的帧交给当前界面，剪贴板事件在两个方向转发。 */
object TerminalClient {

    fun onView(payload: TerminalViewPayload) {
        val minecraft = Minecraft.getInstance()
        val screen = minecraft.screen
        if (screen is TerminalScreen && screen.matches(payload.pos)) {
            screen.update(payload.view)
            return
        }
        // 不是自己这一屏：只有在对方明确要求打开时才新建界面（别人的终端不会顶掉当前界面）
        if (!payload.open) return
        minecraft.setScreen(TerminalScreen(payload.pos))
    }

    fun onClipboard(payload: TerminalClipboardPayload) {
        val minecraft = Minecraft.getInstance()
        val screen = minecraft.screen
        if (screen !is TerminalScreen || !screen.matches(payload.pos)) return
        when (payload.mode) {
            0 -> minecraft.keyboardHandler.setClipboard(payload.text)
            1 -> ClientPacketDistributor.sendToServer(
                TerminalClipboardReplyPayload(payload.pos, minecraft.keyboardHandler.clipboard.take(8192)),
            )
        }
    }
}
