package com.eucagit.langswitch

import com.eucagit.langswitch.core.SystemLocaleManager
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemLocaleManagerTest {

    @Test
    fun buildOrderedLocaleTags_switchesChineseToEnglishAndPreservesOtherLocales() {
        val result = SystemLocaleManager.buildOrderedLocaleTags(
            targetTag = "en-US",
            alternateTag = "zh-CN",
            existingTags = listOf("zh-CN", "ja-JP", "en-US")
        )
        assertEquals(listOf("en-US", "zh-CN", "ja-JP"), result)
    }

    @Test
    fun buildOrderedLocaleTags_switchesEnglishToChineseAndDeduplicatesCaseInsensitively() {
        val result = SystemLocaleManager.buildOrderedLocaleTags(
            targetTag = "zh-CN",
            alternateTag = "en-US",
            existingTags = listOf("en_us", "ZH-cn", "ko-KR")
        )
        assertEquals(listOf("zh-CN", "en-US", "ko-KR"), result)
    }

    @Test
    fun buildOrderedLocaleTags_handlesEmptyExistingList() {
        val result = SystemLocaleManager.buildOrderedLocaleTags(
            targetTag = "zh-TW",
            alternateTag = "en-GB",
            existingTags = emptyList()
        )
        assertEquals(listOf("zh-TW", "en-GB"), result)
    }
}
