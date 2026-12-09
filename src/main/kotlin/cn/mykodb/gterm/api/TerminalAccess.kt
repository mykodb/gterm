package cn.mykodb.gterm.api

import cn.mykodb.gterm.terminal.TerminalView

/**
 * 一个可被宿主驱动的终端实例。
 *
 * 这是 gterm 对外的主接口：宿主模组拿到它就能读屏、写输出、接管输入，
 * 不需要关心 VT 解析、网络同步、界面渲染。
 *
 * 线程约定：除 [view] 外都可以在主线程调用；[write] 只是入队，任意线程安全。
 * 输入/动作回调（[setInputHandler] / [setActionHandler]）在服务端主线程执行。
 */
interface TerminalAccess {

    /** 当前列数。 */
    val cols: Int

    /** 当前行数。 */
    val rows: Int

    /** 是否已被宿主接管输入（true 时内置 shell 停止工作）。 */
    val driven: Boolean

    /**
     * 生成一屏快照。
     *
     * @param topLine 想看的第一行（绝对行号）；-1 表示贴底。
     * @param replay 是否要求"从头重放"（终端实例自己解析时用；服务端解析可忽略）。
     */
    fun view(topLine: Int = -1, replay: Boolean = false): TerminalView

    /** 写终端输出（ANSI/VT 序列可用）。只是入队，立即返回。 */
    fun write(text: String)

    /** 清屏并回到左上角。 */
    fun clear()

    /** 改终端尺寸（会触发 VT 重排）。 */
    fun resize(cols: Int, rows: Int)

    /** 喂入客户端原始输入字节（[cn.mykodb.gterm.terminal.TerminalInput] 编码后的）。 */
    fun input(bytes: String)

    /** 界面动作（[cn.mykodb.gterm.terminal.TerminalRequest] 的 ACTION_*）。 */
    fun action(action: Int)

    /** 用 OSC 设置窗口标题。 */
    fun setTitle(title: String)

    /** 设置内置 shell 的提示符（只在没有宿主接管时可见）。 */
    fun setPrompt(prompt: String)

    /**
     * 接管键盘输入；传 null 交还内置 shell。
     *
     * [handler] 收到的是已经过 [cn.mykodb.gterm.terminal.TerminalInput] 编码的
     * 原始输入字节（含 ESC 序列），可以直接喂给 PTY/自己解析。
     */
    fun setInputHandler(handler: ((String) -> Unit)?)

    /**
     * 接管界面动作（[cn.mykodb.gterm.terminal.TerminalRequest] 的 ACTION_*）；
     * 传 null 恢复默认（终止 = 丢弃当前行，重启/关机 = 清屏重开 shell，离开 = 忽略）。
     */
    fun setActionHandler(handler: ((Int) -> Unit)?)
}