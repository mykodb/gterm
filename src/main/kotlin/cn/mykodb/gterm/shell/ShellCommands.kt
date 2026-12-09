package cn.mykodb.gterm.shell

import cn.mykodb.gterm.GTerm
import cn.mykodb.gterm.api.TerminalAccess
import java.util.concurrent.ConcurrentHashMap

/**
 * 内置 shell 的命令表。
 *
 * 别的模组可以注册自己的命令，作为"把终端暴露给玩家"的轻量扩展点；
 * 不需要碰 gterm 的代码。
 *
 * [name] 大小写不敏感，只允许一个词（不含空白）。
 */
object ShellCommands {

    class Command(
        val name: String,
        val usage: String,
        val description: String,
        val handler: (TerminalAccess, List<String>) -> Unit,
    )

    private val commands = ConcurrentHashMap<String, Command>()

    init {
        register("help", "help", "列出命令") { access, _ ->
            val lines = commands.values.sortedBy { it.name }
                .joinToString("\r\n") { "  ${it.name.padEnd(10)} ${it.description}" }
            access.write("可用命令：\r\n$lines\r\n")
        }
        register("clear", "clear", "清屏") { access, _ -> access.clear() }
        register("echo", "echo <文本>", "原样输出") { access, args ->
            access.write(args.joinToString(" ").replace("\n", "\r\n") + "\r\n")
        }
        register("size", "size", "显示终端尺寸") { access, _ ->
            access.write("${access.cols} x ${access.rows}\r\n")
        }
        register("about", "about", "关于 gterm") { access, _ ->
            access.write("GTerm ${GTerm.VERSION} — 可独立安装、也可被别的模组内嵌的 ANSI 终端。\r\n")
        }
    }

    fun register(
        name: String,
        usage: String,
        description: String,
        handler: (TerminalAccess, List<String>) -> Unit,
    ): Boolean {
        if (name.isBlank() || name.any { it.isWhitespace() }) return false
        return commands.putIfAbsent(
            name.lowercase(),
            Command(name.lowercase(), usage, description, handler),
        ) == null
    }

    fun find(name: String): Command? = commands[name.lowercase()]

    fun all(): List<Command> = commands.values.sortedBy { it.name }
}