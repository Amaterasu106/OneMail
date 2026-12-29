package com.onemail.app

import com.onemail.app.util.EmailHtmlSanitizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailHtmlSanitizerTest {

    @Test
    fun sanitize_stripsScriptsAndPreservesSafeAlignmentStyles() {
        val html = """
            <div style="text-align: center; padding: 16px;">
              <p onclick="alert('xss')" style="color: #2F6BFF;">Hello One Mail</p>
              <script>window.location='https://evil.test'</script>
              <a href="javascript:alert(1)">Click</a>
              <a href="https://example.com" style="border-radius: 99px;">Safe Link</a>
            </div>
        """.trimIndent()

        val cleaned = EmailHtmlSanitizer.sanitize(html)
        assertFalse(cleaned.contains("<script", ignoreCase = true))
        assertFalse(cleaned.contains("onclick", ignoreCase = true))
        assertFalse(cleaned.contains("javascript:", ignoreCase = true))
        assertTrue(cleaned.contains("text-align: center"))
        assertTrue(cleaned.contains("Hello One Mail"))
        assertTrue(cleaned.contains("https://example.com"))
    }

    @Test
    fun wrapForWebView_rendersRemoteImagesByDefaultAndResolvesCid() {
        val html = """<p>News</p><img src="https://cdn.example/banner.png" /><img src="cid:hero123@mail" />"""
        val wrapped = EmailHtmlSanitizer.wrapForWebView(
            sanitizedHtml = html,
            plainTextFallback = "",
            isDarkMode = false,
            fontSizeSp = 15f,
            blockRemoteImages = false,
            cidToDataUri = mapOf("hero123@mail" to "data:image/png;base64,AAA=")
        )
        assertTrue(wrapped.contains("https://cdn.example/banner.png"))
        assertTrue(wrapped.contains("data:image/png;base64,AAA="))
        assertFalse(wrapped.contains("cid:hero123@mail"))
    }

    @Test
    fun wrapForWebView_blocksRemoteImagesWhenEnabled() {
        val html = """<p>News</p><img src="https://tracker.example/pixel.png" alt="Logo" />"""
        val wrapped = EmailHtmlSanitizer.wrapForWebView(
            sanitizedHtml = html,
            plainTextFallback = "",
            isDarkMode = true,
            fontSizeSp = 15f,
            blockRemoteImages = true
        )
        assertFalse(wrapped.contains("https://tracker.example/pixel.png"))
        assertTrue(wrapped.contains("onemail-blocked-img"))
    }
}
