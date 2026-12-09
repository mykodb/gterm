# GTerm

一个独立的 ANSI 终端模组：既可以直接装进 `mods/` 用，也可以被别的模组用 **jarJar** 内嵌。

> https://github.com/mykodb/gterm · MIT · Minecraft 26.1.2 / NeoForge 26.1.2.122

被 [graft](https://github.com/mykodb/graft) 以 git submodule 的方式挂在 `gterm/`，但两边都是可以独立构建的仓库。

- 终端内核（`cn.mykodb.gterm.terminal`）是纯 Kotlin，零 Minecraft / Lua 依赖；
- 自带一个能放置、右键即用的**最小终端方块**（`gterm:terminal`），内置 `help`/`clear`/`echo`/`size`/`about` 命令；
- 任何模组都可以通过 `TerminalAccess` / `TerminalHost` 接管终端（写字节、读一屏视图、换提示符、接输入）。

## 玩家用法

1. 放置 `终端`（创造模式物品栏 `GTerm` 页，或 `/give @s gterm:terminal`）；
2. 右键打开；输入 `help` 看命令；
3. `Esc` 关闭（Ctrl+Esc 随时关）；选区 Ctrl+C 复制，Ctrl+点击链接打开；
4. 程序接管鼠标时（终端里跑 TUI），滚轮会作为鼠标事件转发。

## 内嵌到别的模组

### 1. 加依赖

`settings.gradle.kts`：

```kotlin
include(":gterm")
```

宿主 `build.gradle.kts`：

```kotlin
dependencies {
    implementation(project(":gterm"))
    add("jarJar", project(":gterm"))   // 打进 META-INF/jarjar/，玩家不用另装
}
```

玩家只装宿主模组即可；想单独用终端的人也可以再放一份独立的 gterm jar（FML 会去重）。

### 2. 用 API

```kotlin
// 找一个终端（方块实体实现 TerminalHost 就行）
val access: TerminalAccess? = GTerm.terminalAt(level, pos)

// 或者给自己的方块实体开界面（服务端调用）
if (player is ServerPlayer) GTerm.openScreen(player, pos)
```

自定义宿主只需要实现一个接口：

```kotlin
class MyTerminalEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(MY_TYPE, pos, state), TerminalHost {

    private val device = TerminalDevice(cols = 100, rows = 30, name = "my-terminal")

    override val terminal: TerminalAccess get() = device
}
```

`TerminalAccess` 的用法：

| 成员 | 作用 |
|:--|:--|
| `view(topLine, replay)` | 取一屏（`TerminalView`），网络层直接用 `TerminalViewCodec` 编码 |
| `write(text)` / `clear()` | 往终端写 ANSI 字节 / 清屏 |
| `input(bytes)` | 客户端输入（UTF-8 字节串） |
| `action(action)` | `TERMINATE` / `REBOOT` / `SHUTDOWN` 等按钮动作 |
| `setTitle` / `setPrompt` | 标题、提示符（支持 `§` 颜色） |
| `setInputHandler` / `setActionHandler` | 接管输入/按钮；返回 `null` 恢复内置 shell |

内置 `TerminalDevice` 在没有人接管时跑一个极简 shell；接管后 shell 自动让位。

## 网络协议（gterm 自己的命名空间）

| 包 | 方向 | 内容 |
|:--|:--|:--|
| `gterm:terminal_view` | S→C | `pos` + `TerminalView` + `open` |
| `gterm:terminal_request` | C→S | `pos` + `TerminalRequest`（topLine / replay / action），40ms 限流 |
| `gterm:terminal_input` | C→S | `pos` + 输入字节（上限 8192） |
| `gterm:terminal_clipboard` | S→C | `pos` + mode（0 写剪贴板 / 1 查询）+ 文本 |
| `gterm:terminal_clipboard_reply` | C→S | `pos` + 剪贴板内容 |

## 开发

单独 checkout 本仓库时：

```bash
./gradlew --offline build        # 构建
./gradlew --offline test         # 单元测试
./gradlew --offline vt           # 终端回归（规范断言 + 会话样本）
```

作为 graft 的 submodule（父仓库根目录）时：

```bash
./gradlew --offline :gterm:build   # 构建
./gradlew --offline :gterm:test    # 单元测试
./gradlew --offline :gterm:vt      # 终端回归
```

要求：Minecraft 26.1.2、NeoForge 26.1.2.122、KotlinForForge 6.4.0、JVM 25。

终端内核规范见 [`src/main/kotlin/cn/mykodb/gterm/terminal/README.md`](src/main/kotlin/cn/mykodb/gterm/terminal/README.md)。