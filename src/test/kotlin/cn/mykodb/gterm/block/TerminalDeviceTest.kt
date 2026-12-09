package cn.mykodb.gterm.block

import cn.mykodb.gterm.terminal.TerminalRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 最小实例（内置 shell）的行为，不依赖 Minecraft。 */
class TerminalDeviceTest {

    @Test
    fun `builtin shell answers help`() {
        val device = TerminalDevice(80, 24, "test-shell")
        device.start()
        device.input("help\r")
        device.flush()
        val view = device.view(-1, false)
        assertTrue(view.enabled)
        assertTrue(view.output.contains("help"), view.output)
        assertTrue(view.output.contains("echo"), view.output)
    }

    @Test
    fun `unknown command reports and keeps shell alive`() {
        val device = TerminalDevice()
        device.start()
        device.input("nope\r")
        device.flush()
        val view = device.view(-1, false)
        assertTrue(view.output.contains("nope"), view.output)
        assertTrue(view.output.contains("gterm>"), view.output)
    }

    @Test
    fun `input handler takes over and gives input back`() {
        val device = TerminalDevice()
        device.start()
        val got = StringBuilder()
        device.setInputHandler { text -> got.append(text) }
        device.input("abc")
        assertEquals("abc", got.toString())
        assertTrue(device.driven)

        device.setInputHandler(null)
        device.flush()
        assertFalse(device.driven)
        assertTrue(device.view(-1, false).output.contains("gterm>"))
    }

    @Test
    fun `terminate action drops the current line but keeps the prompt`() {
        val device = TerminalDevice()
        device.start()
        device.input("half-typed")
        device.action(TerminalRequest.ACTION_TERMINATE)
        device.flush()
        val text = device.view(-1, false).output
        assertTrue(text.contains("^C"), text)
        assertTrue(text.contains("gterm>"), text)
    }
}