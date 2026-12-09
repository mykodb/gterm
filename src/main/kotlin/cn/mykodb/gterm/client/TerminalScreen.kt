package cn.mykodb.gterm.client

import cn.mykodb.gterm.network.TerminalInputPayload
import cn.mykodb.gterm.network.TerminalRequestPayload
import cn.mykodb.gterm.terminal.AnsiTerminal
import cn.mykodb.gterm.terminal.TerminalInput
import cn.mykodb.gterm.terminal.TerminalRequest
import cn.mykodb.gterm.terminal.TerminalView
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.util.Util
import net.neoforged.neoforge.client.network.ClientPacketDistributor
import org.lwjgl.glfw.GLFW
import java.net.URI

/**
 * 最小终端界面：一个仿终端面板 + 一行标题。
 *
 * 它由 gterm 自己发帧（gterm:terminal 方块、或宿主用 [cn.mykodb.gterm.GTerm.openScreen]），
 * 不掺任何模组业务。
 */
class TerminalScreen(private val pos: BlockPos) : Screen(Component.translatable("gterm.terminal.title")) {

    private var cols = 80
    private var rows = 24
    private var enabled = true
    private var disabled = false

    private var output = ""
    private var titleText = ""
    private var session = ""
    private var sessionCwd = ""
    private var promptMarks = IntArray(0)

    private var topLine = -1
    private var maxTop = 0
    private var minTop = 0

    private var mouseMode = false
    private var mouseSgr = false
    private var bracketedPaste = false
    private var foregroundProgram = false
    private var mouseDownSent = false

    private var renderMode = 0
    private var localTerminal: AnsiTerminal? = null
    private var localTop = -1

    private var refreshTimer = 0
    private var needsReplay = true

    private val terminal: TerminalPanel by lazy {
        TerminalPanel(
            x = panelX(),
            y = panelY(),
            width = cols * CHAR_WIDTH + 12,
            height = rows * LINE_HEIGHT + 12,
            font = TerminalFont.get(),
            inputEnabled = false,
            lineHeight = LINE_HEIGHT,
            charWidth = CHAR_WIDTH,
        )
    }

    init {
        // 服务端推第一帧前先按 80x24 占位，避免界面空白
        terminal.setText("")
        terminal.showCursor = false
    }

    fun matches(target: BlockPos): Boolean = pos == target

    fun update(view: TerminalView) {
        enabled = view.enabled
        if (!enabled) {
            terminal.setText("")
            terminal.clearSelection()
            terminal.showCursor = false
            disabled = true
            return
        }
        disabled = false
        renderMode = view.mode

        cols = view.cols.coerceAtLeast(1)
        rows = view.rows.coerceAtLeast(1)

        if (view.mode == MODE_CLIENT) {
            // 客户端解析模式：服务端只发原始字节，这里自己维护回滚缓冲
            var local = localTerminal ?: AnsiTerminal(cols, rows).also { localTerminal = it }
            if (local.cols != cols || local.rows != rows) {
                local.resize(cols, rows)
                localTop = -1
            }
            if (view.replay) {
                local.reset()
                localTop = -1
            }
            if (view.output.isNotEmpty()) local.write(view.output)
            val top = if (localTop < 0) local.topLine else localTop.coerceIn(local.minTop, local.topLine)
            terminal.setText(local.render(top))
            terminal.cursorRow = local.cursorRow
            terminal.cursorCol = local.cursorCol
            terminal.showCursor = local.cursorVisible && top >= local.topLine
            terminal.cursorShape = local.cursorShape
            maxTop = local.topLine
            minTop = local.minTop
            topLine = if (top >= local.topLine) -1 else top
            mouseMode = local.mouseReporting
            mouseSgr = local.mouseSgr || local.cols > 223
            bracketedPaste = local.bracketedPasteEnabled
            foregroundProgram = local.isAltScreen
            titleText = local.title
            return
        }

        val previousOutput = output
        output = view.output
        topLine = if (topLine < 0) -1 else topLine.coerceIn(view.minTop, view.maxTop)
        maxTop = view.maxTop
        minTop = view.minTop
        mouseMode = view.mouse
        mouseSgr = view.mouseSgr
        bracketedPaste = view.bracketedPaste
        foregroundProgram = view.foregroundProgram
        titleText = view.title
        promptMarks = view.prompts.split(',').mapNotNull { it.toIntOrNull() }.toIntArray()
        session = view.session
        sessionCwd = view.sessionCwd

        // 内容没变就别重建，否则每次刷新都会清掉正在拖的选区
        if (view.output != previousOutput) terminal.setText(view.output)
        terminal.cursorRow = view.cursorRow
        terminal.cursorCol = view.cursorCol
        terminal.showCursor = view.cursorVisible
        terminal.cursorShape = view.cursorShape
    }

    override fun init() {
        // 触发 lazy 初始化；尺寸在每帧渲染时按当前 cols/rows 重算
        terminal
        requestView()
    }

    override fun tick() {
        super.tick()
        if (++refreshTimer >= REFRESH_TICKS) {
            refreshTimer = 0
            requestView()
        }
    }

    override fun isPauseScreen(): Boolean = false

    override fun extractRenderState(
        graphics: GuiGraphicsExtractor,
        mouseX: Int,
        mouseY: Int,
        partialTick: Float,
    ) {
        val px = panelX()
        val py = panelY()
        terminal.x = px
        terminal.y = py
        terminal.width = cols * CHAR_WIDTH + 12
        terminal.height = rows * LINE_HEIGHT + 12

        val header = buildString {
            append(titleText.ifEmpty { Component.translatable("gterm.terminal.title").string })
            if (session.isNotEmpty()) append("  ·  ").append(session)
            if (sessionCwd.isNotEmpty()) append("  ·  ").append(sessionCwd.take(40))
            if (topLine >= 0 && topLine < maxTop) append("  ·  scroll ").append(maxTop - topLine)
        }
        val headerY = py - HEADER_H + HEADER_TEXT_Y
        graphics.text(font, header, px, headerY, HEADER_COLOR, false)
        val hint = Component.translatable("gterm.terminal.idle").string
        graphics.text(font, hint, px + terminal.width - font.width(hint), headerY, HINT_COLOR, false)

        if (disabled) {
            val x0 = px
            val y0 = py
            val x1 = px + terminal.width
            val y1 = py + terminal.height
            graphics.fill(x0, y0, x1, y1, PANEL_BG)
            graphics.fill(x0, y0, x1, y0 + 1, PANEL_LINE)
            graphics.fill(x0, y1 - 1, x1, y1, PANEL_LINE)
            graphics.fill(x0, y0, x0 + 1, y1, PANEL_LINE)
            graphics.fill(x1 - 1, y0, x1, y1, PANEL_LINE)
            val text = Component.translatable("gterm.terminal.driver_detached").string
            graphics.text(
                font,
                text,
                x0 + (terminal.width - font.width(text)) / 2,
                y0 + terminal.height / 2 - 4,
                HINT_COLOR,
                false,
            )
        } else {
            terminal.render(graphics)
        }
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        terminal.setHover(mouseX.toInt(), mouseY.toInt())
        super.mouseMoved(mouseX, mouseY)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isEscape()) {
            when {
                event.hasControlDown() -> onClose()
                event.hasShiftDown() -> sendInput("\u001b")
                foregroundProgram -> sendInput("\u001b")
                else -> onClose()
            }
            return true
        }
        if (event.isCopy() && terminal.hasSelection()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(terminal.selectionText())
            terminal.clearSelection()
            return true
        }
        if (event.hasControlDown() && (event.key() == GLFW.GLFW_KEY_UP || event.key() == GLFW.GLFW_KEY_DOWN)) {
            jumpPrompt(if (event.key() == GLFW.GLFW_KEY_UP) -1 else 1)
            return true
        }
        if (event.isPaste()) {
            val clip = Minecraft.getInstance().keyboardHandler.clipboard
            if (clip.isNotEmpty()) {
                val pasted = TerminalInput.paste(clip.take(MAX_PASTE))
                sendInput(if (bracketedPaste) "\u001b[200~$pasted\u001b[201~" else pasted)
            }
            return true
        }
        sendInput(TerminalInput.key(event.key(), 0, event.hasControlDown()))
        return true
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        if (event.isAllowedChatCharacter() && !ctrlDown()) {
            sendInput(TerminalInput.key(0, event.codepoint(), false))
        }
        return true
    }

    override fun onClose() {
        ClientPacketDistributor.sendToServer(
            TerminalRequestPayload(pos, TerminalRequest(action = TerminalRequest.ACTION_LEAVE)),
        )
        super.onClose()
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (event.button() == 0 && event.hasControlDown()) {
            val link = terminal.linkAt(event.x().toInt(), event.y().toInt())
            if (link != null) {
                Minecraft.getInstance().setScreen(
                    ConfirmLinkScreen(
                        { confirmed ->
                            if (confirmed) runCatching { Util.getPlatform().openUri(URI(link)) }
                            Minecraft.getInstance().setScreen(this)
                        },
                        link,
                        false,
                    ),
                )
                return true
            }
        }
        val cell = terminal.cellAt(event.x().toInt(), event.y().toInt())
            ?: return super.mouseClicked(event, doubleClick)
        if (!mouseMode && event.button() == 0) terminal.beginSelection(cell[0], cell[1])
        mouseDownSent = mouseMode
        if (mouseDownSent) sendMouse(cell, event.button(), action = 0)
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (terminal.hasSelection()) {
            val cell = terminal.cellAt(event.x().toInt(), event.y().toInt(), clamp = true) ?: return true
            terminal.extendSelection(cell[0], cell[1])
            return true
        }
        if (mouseDownSent) {
            val cell = terminal.cellAt(event.x().toInt(), event.y().toInt(), clamp = true) ?: return true
            sendMouse(cell, event.button(), action = 2)
            return true
        }
        return super.mouseDragged(event, dragX, dragY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (terminal.isPointSelection()) terminal.clearSelection()
        if (mouseDownSent) {
            mouseDownSent = false
            val cell = terminal.cellAt(event.x().toInt(), event.y().toInt(), clamp = true)
            if (cell != null) sendMouse(cell, event.button(), action = 1)
            return true
        }
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (scrollY == 0.0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        if (mouseMode) {
            val cell = terminal.cellAt(mouseX.toInt(), mouseY.toInt(), clamp = true) ?: return true
            sendMouse(cell, if (scrollY > 0) 64 else 65, action = 3)
            return true
        }
        if (renderMode == MODE_CLIENT) {
            val local = localTerminal ?: return true
            val current = if (localTop < 0) local.topLine else localTop
            val next = (current - (scrollY.toInt() * LINES_PER_SCROLL)).coerceIn(local.minTop, local.topLine)
            localTop = if (next >= local.topLine) -1 else next
            val top = if (localTop < 0) local.topLine else localTop
            terminal.setText(local.render(top))
            maxTop = local.topLine
            minTop = local.minTop
            topLine = if (top >= local.topLine) -1 else top
            return true
        }
        val current = if (topLine < 0) maxTop else topLine
        val next = (current - (scrollY.toInt() * LINES_PER_SCROLL)).coerceIn(minTop, maxTop)
        topLine = if (next >= maxTop) -1 else next
        requestView()
        return true
    }

    /** Ctrl+↑/↓：在历史里跳到上一条/下一条命令（OSC 133 标记）。 */
    private fun jumpPrompt(direction: Int) {
        if (promptMarks.isEmpty()) return
        val current = if (topLine < 0) maxTop else topLine
        val target = if (direction < 0) {
            promptMarks.lastOrNull { it < current }
        } else {
            promptMarks.firstOrNull { it > current }
        }
        topLine = when {
            target != null -> if (target >= maxTop) -1 else target.coerceIn(minTop, maxTop)
            direction > 0 -> -1
            else -> topLine
        }
        requestView()
    }

    private fun requestView() {
        ClientPacketDistributor.sendToServer(
            TerminalRequestPayload(pos, TerminalRequest(topLine, needsReplay)),
        )
        needsReplay = false
    }

    private fun sendMouse(cell: IntArray, button: Int, action: Int) {
        sendInput(TerminalInput.mouse(cell[1], cell[0], button, action, mouseSgr))
    }

    private fun sendInput(bytes: String) {
        if (bytes.isEmpty()) return
        ClientPacketDistributor.sendToServer(TerminalInputPayload(pos, bytes))
    }

    private fun ctrlDown(): Boolean {
        val window = Minecraft.getInstance().window
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL) ||
            InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL)
    }

    private fun panelX(): Int = (width - (cols * CHAR_WIDTH + 12)) / 2

    private fun panelY(): Int = (height - (HEADER_H + rows * LINE_HEIGHT + 12)) / 2 + HEADER_H

    private companion object {
        const val CHAR_WIDTH = 4
        const val LINE_HEIGHT = 9
        const val REFRESH_TICKS = 1
        const val MODE_CLIENT = 1
        const val LINES_PER_SCROLL = 3
        const val MAX_PASTE = 4096
        const val HEADER_H = 20
        const val HEADER_TEXT_Y = 6
        const val HINT_COLOR = 0xFFA0A0A0.toInt()
        const val HEADER_COLOR = 0xFF7FC0FF.toInt()
        const val PANEL_BG = 0x33000000
        const val PANEL_LINE = 0x553A3A44
    }
}
