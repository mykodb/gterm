package cn.mykodb.gterm.api

/**
 * 任何"拥有一个终端"的方块实体实现这个接口，gterm 的界面/网络就能找到它。
 *
 * 宿主模组可以：
 *  - 直接放置 gterm 的终端方块，用 [cn.mykodb.gterm.GTerm.terminalAt] 找到它的
 *    [TerminalAccess] 来写输出/接管输入（最小内嵌方式）；
 *  - 或者在自己的方块实体上实现本接口，返回自己实现的 [TerminalAccess]，
 *    复用 gterm 的界面与同步协议。
 */
interface TerminalHost {
    val terminal: TerminalAccess
}