// 批4包A：overlay 退场状态机/返回关最上层/柄拖拽判定纯逻辑单测。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayStateTest {

    private fun entry(id: Int) = CanvasOverlayEntry(
        id = id,
        kind = CanvasOverlayKind.Dialog,
        paneTitle = "t$id",
        onDismiss = {},
        content = {},
    )

    @Test
    fun backClosesTopVisibleOnly() {
        val sheet = entry(1)
        val dialog = entry(2)
        val entries = listOf(sheet, dialog)
        // 弹窗叠抽屉：返回只关最上层弹窗
        assertSame(dialog, topVisibleOverlay(entries))
        // 弹窗退场中：返回落到下一层可见抽屉，不重复关退场条目
        dialog.visible = false
        assertSame(sheet, topVisibleOverlay(entries))
        // 全退场：null（宿主仍拦截返回但 no-op，不穿透页面）
        sheet.visible = false
        assertNull(topVisibleOverlay(entries))
        assertNull(topVisibleOverlay(emptyList()))
    }

    @Test
    fun hostStateExitLifecycle() {
        val host = CanvasOverlayHostState()
        val a = entry(1)
        val b = entry(2)
        host.upsert(a)
        host.upsert(b)
        assertEquals(listOf(1, 2), host.entries.map { it.id })
        // 调用方卸载：条目保留播退场，只置不可见不移除
        host.beginExit(2)
        assertEquals(listOf(1, 2), host.entries.map { it.id })
        assertFalse(host.entries[1].visible)
        // 退场中调用方重挂载（upsert 同 id）：原地刷新并恢复可见，
        // 不新增条目、不换对象
        host.upsert(entry(2))
        assertEquals(listOf(1, 2), host.entries.map { it.id })
        assertSame(b, host.entries[1])
        assertTrue(b.visible)
        // 退场播完 remove：只删该条，其余层序不变
        host.beginExit(1)
        host.remove(1)
        assertEquals(listOf(2), host.entries.map { it.id })
        // remove 不存在 id 无副作用
        host.remove(99)
        assertEquals(listOf(2), host.entries.map { it.id })
    }

    @Test
    fun exitFinishedOnlyWhenSettledInvisible() {
        // 退场播完：不可见 + idle + current/target 皆 false
        assertTrue(overlayExitFinished(false, true, false, false))
        // 仍可见（入场完成 idle）不移除
        assertFalse(overlayExitFinished(true, true, true, true))
        // 退场动画进行中（非 idle）不移除
        assertFalse(overlayExitFinished(false, false, true, false))
        // target 已翻 false 但 current 仍 true（动画未落）不移除
        assertFalse(overlayExitFinished(false, true, true, false))
        // 重挂载把 target 翻回 true：取消移除
        assertFalse(overlayExitFinished(false, true, false, true))
    }

    @Test
    fun sheetDragCloseThresholds() {
        // 官方阈值 56dp/125dp/s（density=1 默认）：过 56 关闭
        assertTrue(sheetDragShouldClose(57f, 1000f, 0f))
        assertFalse(sheetDragShouldClose(56f, 1000f, 0f))
        assertFalse(sheetDragShouldClose(0f, 1000f, 0f))
        // 下甩 >125dp/s 关闭；恰 125 不关；上甩不关
        assertTrue(sheetDragShouldClose(0f, 1000f, 126f))
        assertFalse(sheetDragShouldClose(0f, 1000f, 125f))
        assertFalse(sheetDragShouldClose(0f, 1000f, -3000f))
        // density=2 时 px 阈值翻倍
        assertFalse(sheetDragShouldClose(100f, 1000f, 0f, 2f))
        assertTrue(sheetDragShouldClose(113f, 1000f, 0f, 2f))
    }
}
