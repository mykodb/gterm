package cn.mykodb.gterm.shell

import cn.mykodb.gterm.GTerm
import cn.mykodb.gterm.block.TerminalDevice
import cn.mykodb.gterm.terminal.TerminalText

/**
 * 内置的极简 shell：行编辑 + 历史 + 命令表。
 *
 * 它只是"最小实例"的默认宿主，宿主模组随时可以
 * [TerminalDevice.setInputHandler] 接管输入把它停掉。
 */
class TerminalShell(private val device: TerminalDevice) {

    private val line = StringBuilder()
    private val history = ArrayDeque<String>()
    private var historyPos = -1
    private var draft = ""
    private var suspended = false

    /** 提示符（可用 `§` 颜色编码）。 */
    var prompt: String = "gterm> "

    fun start() {
        if (suspended) return
        device.write("GTerm ${GTerm.VERSION} — 输入 help 查看命令。\r\n")
        newPrompt()
    }

    /** 宿主接管输入：停止回显与命令执行。 */
    fun suspend() {
        suspended = true
    }

    /** 宿主交还输入：换行、重画提示符。 */
    fun afterDriver() {
        if (!suspended) return
        suspended = false
        device.write("\r\n")
        newPrompt()
    }

    /** 清屏并从空行重新开始（重启/关机动作）。 */
    fun restart() {
        suspended = false
        line.clear()
        historyPos = -1
        newPrompt()
    }

    fun applyPrompt(value: String) {
        prompt = value
    }

    /** 终止当前行（STOP 按钮 / ^C）。 */
    fun cancelLine() {
        if (suspended) return
        device.write("^C\r\n")
        line.clear()
        historyPos = -1
        newPrompt()
    }

    /**
     * 喂入 [cn.mykodb.gterm.terminal.TerminalInput] 编码后的原始字节。
     * 服务端主线程调用。
     */
    fun feed(bytes: String) {
        if (suspended || bytes.isEmpty()) return
        var index = 0
        while (index < bytes.length) {
            val code = bytes.codePointAt(index)
            when {
                code == '\r'.code || code == '\n'.code -> {
                    device.write("\r\n")
                    val input = line.toString()
                    line.clear()
                    historyPos = -1
                    execute(input)
                    newPrompt()
                }

                code == 0x7f || code == 0x08 -> backspace()
                code == 0x03 -> cancelLine()
                code == 0x0c -> {
                    device.clear()
                    newPrompt()
                }

                code == 0x15 -> { // Ctrl+U：删掉整行
                    line.clear()
                    redraw()
                }

                code == 0x17 -> { // Ctrl+W：删一个词
                    deleteWord()
                    redraw()
                }

                code == 0x01 -> { // Ctrl+A：行首
                    redraw()
                }

                code == 0x05 -> { // Ctrl+E：行尾
                    redraw()
                }

                code == 0x1b -> {
                    index = escape(bytes, index)
                    continue
                }

                code == '\t'.code -> { /* 补全留待以后 */ }
                code >= 0x20 -> {
                    val text = String(Character.toChars(code))
                    line.append(text)
                    device.write(text)
                }
            }
            index += Character.charCount(code)
        }
    }

    // ------------------------------------------------------------ 行内操作

    private fun backspace() {
        if (line.isEmpty()) return
        val cut = line.offsetByCodePoints(line.length, -1)
        line.setLength(cut)
        redraw()
    }

    private fun deleteWord() {
        var endpoint = line.length
        while (endpoint > 0 && line[endpoint - 1].isWhitespace()) endpoint--
        while (endpoint > 0 && !line[endpoint - 1].isWhitespace()) endpoint--
        line.setLength(endpoint)
    }

    /** 整行重画：\r 回行首 → 清到行尾 → 提示符 + 内容。 */
    private fun redraw() {
        device.write("\r" + prompt + line + "\u001b[K")
    }

    // ------------------------------------------------------------ 历史 / 转义

    private fun escape(bytes: String, start: Int): Int {
        if (start + 1 >= bytes.length) return start + 1
        if (bytes[start + 1] == '[') {
            var index = start + 2
            val params = StringBuilder()
            while (index < bytes.length) {
                val ch = bytes[index]
                if (ch in '0'..'9' || ch == ';' || ch == '?') {
                    params.append(ch)
                    index++
                } else {
                    break
                }
            }
            if (index >= bytes.length) return index
            when (bytes[index]) {
                'A' -> history(-1)
                'B' -> history(1)
                'H' -> redraw()
                'F' -> redraw()
                '~' -> when (params.toString()) {
                    "200", "201" -> { /* 括号粘贴标记，剥掉 */ }
                    "3" -> { /* Delete：行尾编辑暂不支持 */ }
                }
            }
            return index + 1
        }
        if (bytes[start + 1] == 'O') return minOf(start + 3, bytes.length)
        return start + 2
    }

    private fun history(direction: Int) {
        if (history.isEmpty()) return
        if (historyPos < 0) {
            draft = line.toString()
            historyPos = history.size
        }
        val next = (historyPos + direction).coerceIn(0, history.size)
        historyPos = next
        line.setLength(0)
        line.append(if (next >= history.size) draft else history[next])
        redraw()
    }

    // ------------------------------------------------------------ 执行

    private fun execute(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        if (history.lastOrNull() != text) {
            history.addLast(text)
            if (history.size > MAX_HISTORY) history.removeFirst()
        }
        val parts = tokenize(text)
        if (parts.isEmpty()) return
        val command = ShellCommands.find(parts[0])
        if (command == null) {
            device.write("未找到命令：${parts[0]}（输入 help 查看）\r\n")
            return
        }
        runCatching { command.handler(device, parts.drop(1)) }
            .onFailure { error ->
                device.write("命令出错：${error.message ?: error.javaClass.simpleName}\r\n")
            }
    }

    private fun newPrompt() {
        device.write(prompt)
    }

    private fun tokenize(input: String): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var any = false
        for (ch in input) {
            when {
                quote != null -> if (ch == quote) quote = null else current.append(ch)
                ch == '"' || ch == '\'' -> {
                    quote = ch
                    any = true
                }

                ch.isWhitespace() -> if (any) {
                    out.add(current.toString())
                    current.setLength(0)
                    any = false
                }

                else -> {
                    current.append(ch)
                    any = true
                }
            }
        }
        if (any) out.add(current.toString())
        return out
    }

    private companion object {
        const val MAX_HISTORY = 200
    }
}