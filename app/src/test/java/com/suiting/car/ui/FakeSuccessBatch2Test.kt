// 批2 假成功清零单测：更新解析（403/无tag/后缀不误判已是最新）、
// 同步五路汇总、缓存清理文案、版本比较不可比返回 null。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSuccessBatch2Test {

    @Test
    fun updateHttpErrorIsFailureNotUpToDate() {
        val r403 = parseUpdateCheck(
            403, """{"message":"rate limit"}""", "0.7.49",
        )
        assertTrue(r403 is UpdateCheckResult.Failed)
        val r404 = parseUpdateCheck(404, """{"message":"not found"}""", "0.7.49")
        assertTrue(r404 is UpdateCheckResult.Failed)
    }

    @Test
    fun updateMissingTagIsFailure() {
        val r = parseUpdateCheck(200, """{"assets":[]}""", "0.7.49")
        assertTrue(r is UpdateCheckResult.Failed)
        val blank = parseUpdateCheck(200, "", "0.7.49")
        assertTrue(blank is UpdateCheckResult.Failed)
        val garbage = parseUpdateCheck(200, "not json", "0.7.49")
        assertTrue(garbage is UpdateCheckResult.Failed)
    }

    @Test
    fun updateUnknownCurrentVersionIsFailure() {
        val r = parseUpdateCheck(
            200, """{"tag_name":"v0.7.50"}""", null,
        )
        assertTrue(r is UpdateCheckResult.Failed)
    }

    @Test
    fun updateNewerTagWithSuffixAndApk() {
        val body = """
            {"tag_name":"v0.7.50-beta","body":"notes",
             "html_url":"https://example.invalid/release",
             "assets":[{"name":"SuiTing-0.7.50-debug.apk",
                        "browser_download_url":"https://example.invalid/a.apk"}]}
        """.trimIndent()
        val r = parseUpdateCheck(200, body, "0.7.49")
        assertTrue(r is UpdateCheckResult.Available)
        val info = (r as UpdateCheckResult.Available).info
        assertEquals("v0.7.50-beta", info.tagName)
        assertEquals("https://example.invalid/a.apk", info.downloadUrl)
    }

    @Test
    fun updateSameOrOlderIsUpToDate() {
        val same = parseUpdateCheck(
            200, """{"tag_name":"v0.7.49"}""", "0.7.49",
        )
        assertTrue(same is UpdateCheckResult.UpToDate)
        val older = parseUpdateCheck(
            200, """{"tag_name":"v0.7.48"}""", "0.7.49",
        )
        assertTrue(older is UpdateCheckResult.UpToDate)
    }

    @Test
    fun compareVersionsSuffixAndIncomparable() {
        assertTrue(compareVersions("v0.7.50-beta", "0.7.49")!! > 0)
        assertEquals(0, compareVersions("0.7.49+build", "v0.7.49"))
        assertNull(compareVersions("", "0.7.49"))
        assertNull(compareVersions("latest", "0.7.49"))
    }

    @Test
    fun syncOutcomeFourStates() {
        val allOk = listOf(
            "歌单" to true, "资料" to true, "VIP" to true,
            "云盘" to true, "关注" to true,
        )
        assertEquals(SyncState.Ok to emptyList<String>(), syncOutcome(allOk))
        val partial = syncOutcome(
            listOf(
                "歌单" to true, "资料" to true, "VIP" to false,
                "云盘" to false, "关注" to true,
            ),
        )
        assertEquals(SyncState.Partial, partial.first)
        assertEquals(listOf("VIP", "云盘"), partial.second)
        val allFail = syncOutcome(allOk.map { it.first to false })
        assertEquals(SyncState.Failed, allFail.first)
        assertEquals(5, allFail.second.size)
    }

    @Test
    fun cacheClearNoticeHonest() {
        assertTrue(cacheClearNotice(2_000_000L, 0).contains("释放"))
        val partial = cacheClearNotice(1_000L, 3)
        assertTrue(partial.contains("部分缓存清理失败（3 项）"))
    }
}
