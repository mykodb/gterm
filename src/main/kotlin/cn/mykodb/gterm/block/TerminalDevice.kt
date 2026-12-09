package cn.mykodb.gterm.block

import cn.mykodb.gterm.api.TerminalAccess
import cn.mykodb.gterm.shell.TerminalShell
import cn.mykodb.gterm.terminal.AnsiTerminal
import cn.mykodb.gterm.terminal.TerminalRequest
import cn.mykodb.gterm.terminal.TerminalView
import cn.mykodb.gterm.terminal.TerminalWriter

/**
 * 终端内核的"运行时实例"：一个 VT 网格 + 后台解析线程 + 内置 shell。
 *
 * 这是 gterm 能内嵌的最小单元：别的模组可以不注册方块，直接 new 一个
 * [TerminalDevice]，把它接到自己的界面/网络层即可。
 */
class TerminalDevice(
    cols: Int = 80,
    rows: Int = 24,
    name: String = "gterm",
) : TerminalAccess {

    val terminal: AnsiTerminal = AnsiTerminal(cols, rows)
    private val writer = TerminalWriter(terminal, name)
    private val shell = TerminalShell(this)

    @Volatile
    private var inputHandler: ((String) -> Unit)? = null

    @Volatile
    private var actionHandler: ((Int) -> Unit)? = null

    @Volatile
    private var started = false

    @Volatile
    private var cachedView: TerminalView? = null

    @Volatile
    private var busySince = 0L

    /** OSC 52：要把文本写进客户端剪贴板时回调（宿主转成网络包）。 */
    @Volatile
    var onClipboardWrite: ((String) -> Unit)? = null

    /** OSC 52：程序查询剪贴板时回调（宿主向客户端要内容）。 */
    @Volatile
    var onClipboardQuery: (() -> Unit)? = null

    init {
        terminal.onClipboardWrite = { text -> onClipboardWrite?.invoke(text) }
        terminal.onClipboardQuery = { onClipboardQuery?.invoke() }
    }

    override val cols: Int get() = terminal.cols

    override val rows: Int get() = terminal.rows

    override val driven: Boolean get() = inputHandler != null

    /** 启动内置 shell（方块实体在服务端 onLoad 时调用；幂等）。 */
    fun start() {
        if (started) return
        started = true
        shell.start()
    }

    override fun write(text: String) {
        if (text.isEmpty()) return
        writer.write(text)
    }

    override fun clear() {
        writer.write("\u001b[0m\u001b[2J\u001b[H")
    }

    override fun resize(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        writer.withLock { terminal.resize(cols, rows) }
    }

    override fun setTitle(title: String) {
        writer.write("\u001b]0;" + title.replace("\u0007", "") + "\u0007")
    }

    override fun setPrompt(prompt: String) {
        shell.applyPrompt(prompt)
    }

    override fun setInputHandler(handler: ((String) -> Unit)?) {
        inputHandler = handler
        if (handler == null) shell.afterDriver() else shell.suspend()
    }

    override fun setActionHandler(handler: ((Int) -> Unit)?) {
        actionHandler = handler
    }

    /** 有没有还没解析完的输出（宿主可据此避免推半帧）。 */
    fun busy(): Boolean = writer.busy()

    /** 等输出解析完（测试 / 关屏前刷完用）。 */
    fun flush(timeoutMs: Long = 1000) {
        writer.flush(timeoutMs)
        cachedView = null
    }

    /** 喂入原始输入字节。服务端主线程调用；没有宿主接管时交给内置 shell。 */
    override fun input(bytes: String) {
        if (bytes.isEmpty()) return
        val handler = inputHandler
        if (handler != null) {
            runCatching { handler(bytes) }
        } else {
            shell.feed(bytes)
        }
    }

    /** OSC 52 查询的回复。 */
    fun supplyClipboard(text: String) {
        writer.withLock { terminal.supplyClipboard(text) }
    }

    /**
     * 界面动作：有宿主接管就全部转给宿主，否则走默认语义
     * （终止=丢弃当前行，重启/关机=清屏重开 shell）。
     */
    override fun action(action: Int) {
        val handler = actionHandler
        if (handler != null) {
            runCatching { handler(action) }
            return
        }
        when (action) {
            TerminalRequest.ACTION_TERMINATE -> shell.cancelLine()
            TerminalRequest.ACTION_REBOOT, TerminalRequest.ACTION_SHUTDOWN -> {
                clear()
                shell.restart()
            }

            else -> Unit
        }
    }

    override fun view(topLine: Int, replay: Boolean): TerminalView {
        // 帧粘滞：还有积压时先给上一帧，最多 150ms，避免把半帧推给客户端。
        if (writer.busy()) {
            if (busySince == 0L) busySince = System.nanoTime()
            val cached = cachedView
            if (cached != null && System.nanoTime() - busySince < VIEW_HOLD_NANOS) {
                return cached
            }
        } else {
            busySince = 0L
        }
        val view = writer.withLock {
            val maxTop = terminal.topLine
            val minTop = terminal.minTop
            val top = if (topLine < 0) maxTop else topLine.coerceIn(minTop, maxTop)
            val text = terminal.render(top).lines()
                .dropLastWhile { it.isBlank() }
                .joinToString("\n")
            TerminalView(
                output = text,
                topLine = top,
                maxTop = maxTop,
                minTop = minTop,
                cursorRow = terminal.cursorRow,
                cursorCol = terminal.cursorCol,
                cursorVisible = terminal.cursorVisible && top >= maxTop,
                cursorShape = terminal.cursorShape,
                title = terminal.title,
                prompts = terminal.promptMarks().takeLast(100).joinToString(","),
                session = if (terminal.sessionUser.isEmpty() && terminal.sessionHost.isEmpty()) {
                    ""
                } else {
                    terminal.sessionUser + "@" + terminal.sessionHost
                },
                sessionCwd = terminal.sessionCwd,
                cols = terminal.cols,
                rows = terminal.rows,
                mouse = terminal.mouseReporting,
                mouseSgr = terminal.mouseSgr || terminal.cols > 223,
                bracketedPaste = terminal.bracketedPasteEnabled,
                foregroundProgram = terminal.isAltScreen,
            )
        }
        cachedView = view
        return view
    }

    private companion object {
        /** 有积压时最多把旧帧粘住这么久。 */
        const val VIEW_HOLD_NANOS = 150_000_000L
    }
}