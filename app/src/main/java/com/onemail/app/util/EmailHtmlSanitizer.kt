package com.onemail.app.util

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.safety.Safelist

object EmailHtmlSanitizer {

    private val emailSafelist: Safelist = Safelist.relaxed()
        .addTags(
            "div", "span", "section", "header", "footer", "article", "main",
            "hr", "center", "font", "style"
        )
        .addAttributes(
            ":all",
            "style", "class", "id", "dir", "align", "valign",
            "width", "height", "bgcolor", "color"
        )
        .addAttributes("a", "href", "title", "target")
        .addAttributes("img", "src", "alt", "width", "height", "style")
        .addAttributes("td", "colspan", "rowspan", "width", "height", "bgcolor", "align", "valign")
        .addAttributes("th", "colspan", "rowspan", "width", "height", "bgcolor", "align", "valign")
        .addAttributes("table", "width", "cellpadding", "cellspacing", "border", "bgcolor", "align")
        .addAttributes("font", "color", "size", "face")
        .addProtocols("a", "href", "http", "https", "mailto", "tel")
        .addProtocols("img", "src", "http", "https", "cid", "data")

    private val dangerousCssRegex = Regex(
        """(expression\s*\(|javascript:|vbscript:|-moz-binding|behavior\s*:|@import)""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Sanitizes incoming email HTML while preserving safe alignment, inline styles,
     * responsive newsletter layout, and image sources.
     */
    fun sanitize(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val cleaned = Jsoup.clean(
            rawHtml,
            "https://onemail.invalid/",
            emailSafelist,
            Document.OutputSettings().prettyPrint(false)
        )
        val doc = Jsoup.parseBodyFragment(cleaned)

        // Strip dangerous CSS constructs from <style> blocks
        doc.select("style").forEach { styleEl ->
            val css = styleEl.data()
            if (dangerousCssRegex.containsMatchIn(css)) {
                styleEl.text(css.replace(dangerousCssRegex, "/* blocked */"))
            }
        }

        // Strip dangerous inline style values and fixed positioning
        doc.select("[style]").forEach { el ->
            val inlineStyle = el.attr("style")
            if (dangerousCssRegex.containsMatchIn(inlineStyle)) {
                el.attr("style", inlineStyle.replace(dangerousCssRegex, ""))
            }
        }

        // Enforce safe external links
        doc.select("a[href]").forEach { link ->
            val href = link.attr("href").trim()
            if (href.startsWith("javascript:", ignoreCase = true) ||
                href.startsWith("vbscript:", ignoreCase = true)
            ) {
                link.removeAttr("href")
            } else {
                link.attr("rel", "noopener noreferrer")
            }
        }

        // Strip common 1x1 / 0x0 external spy tracking pixels
        doc.select("img[src]").forEach { img ->
            val src = img.attr("src").trim()
            val isRemote = src.startsWith("http://", ignoreCase = true) || src.startsWith("https://", ignoreCase = true)
            if (isRemote && isLikelyTrackingPixel(img)) {
                img.remove()
            }
        }
        return doc.body().html()
    }

    private fun isLikelyTrackingPixel(img: Element): Boolean {
        val wAttr = img.attr("width").trim().removeSuffix("px")
        val hAttr = img.attr("height").trim().removeSuffix("px")
        val w = wAttr.toIntOrNull()
        val h = hAttr.toIntOrNull()
        if ((w != null && w <= 1) && (h != null && h <= 1)) return true
        val style = img.attr("style").lowercase()
        return style.contains("display:none") ||
            style.contains("display: none") ||
            style.contains("visibility:hidden") ||
            style.contains("visibility: hidden")
    }

    /**
     * Rewrites inline `cid:...` image references to resolved `data:<mime>;base64,...` URIs.
     */
    fun resolveCidImages(html: String, cidToDataUri: Map<String, String>): String {
        if (html.isBlank() || cidToDataUri.isEmpty()) return html
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("img[src]").forEach { img ->
            val src = img.attr("src").trim()
            if (src.startsWith("cid:", ignoreCase = true)) {
                val rawCid = src.removePrefix("cid:").removePrefix("CID:").trim('<', '>')
                val resolved = cidToDataUri[rawCid]
                    ?: cidToDataUri.entries.firstOrNull {
                        it.key.equals(rawCid, ignoreCase = true) ||
                            it.key.substringBefore("@").equals(rawCid.substringBefore("@"), ignoreCase = true)
                    }?.value
                if (!resolved.isNullOrBlank()) {
                    img.attr("src", resolved)
                }
            }
        }
        return doc.body().html()
    }

    /**
     * Wraps sanitized email HTML in a responsive mobile-first document that preserves
     * newsletter alignment, loads images cleanly, and avoids dark-mode contrast breakage.
     */
    fun wrapForWebView(
        sanitizedHtml: String,
        plainTextFallback: String,
        isDarkMode: Boolean,
        fontSizeSp: Float,
        blockRemoteImages: Boolean,
        cidToDataUri: Map<String, String> = emptyMap()
    ): String {
        val withCid = resolveCidImages(sanitizedHtml, cidToDataUri)
        val hasHtml = withCid.isNotBlank()

        val bodyContent = if (hasHtml) {
            if (blockRemoteImages) stripRemoteImages(withCid) else withCid
        } else {
            val escaped = Jsoup.parseBodyFragment("").text(plainTextFallback).html()
            "<pre class=\"onemail-plain\">$escaped</pre>"
        }

        // Rich HTML newsletters often define explicit light table/cell colors; render them on
        // a clean light card in dark mode so dark-on-light typography never turns unreadable.
        val hasRichEmailLayout = hasHtml && (
            withCid.contains("<table", ignoreCase = true) ||
                withCid.contains("bgcolor", ignoreCase = true) ||
                withCid.contains("background-color", ignoreCase = true)
            )

        val outerBg = if (isDarkMode) "#1B1B1F" else "#FFFFFF"
        val contentBg = when {
            !isDarkMode -> "#FFFFFF"
            hasRichEmailLayout -> "#FFFFFF"
            else -> "#1B1B1F"
        }
        val contentText = when {
            !isDarkMode -> "#18181B"
            hasRichEmailLayout -> "#18181B"
            else -> "#ECECEF"
        }
        val linkColor = if (contentBg == "#FFFFFF") "#2F6BFF" else "#7AA2FF"
        val quoteBorder = if (contentBg == "#FFFFFF") "#D4D4D8" else "#3F3F46"
        val quoteText = if (contentBg == "#FFFFFF") "#52525B" else "#A1A1AA"
        val cardRadius = if (isDarkMode && hasRichEmailLayout) "16px" else "0px"
        val cardPad = if (isDarkMode && hasRichEmailLayout) "12px" else "4px"

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes" />
              <style>
                * { box-sizing: border-box; }
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  background-color: $outerBg;
                  color: $contentText;
                  font-family: -apple-system, BlinkMacSystemFont, 'Roboto', 'Segoe UI', sans-serif;
                  font-size: ${fontSizeSp.toInt()}px;
                  line-height: 1.55;
                  -webkit-text-size-adjust: 100%;
                  word-wrap: break-word;
                  overflow-wrap: anywhere;
                }
                .onemail-wrapper {
                  width: 100%;
                  background-color: $contentBg;
                  color: $contentText;
                  border-radius: $cardRadius;
                  padding: $cardPad;
                  overflow-x: auto;
                }
                .onemail-plain {
                  margin: 0;
                  white-space: pre-wrap;
                  word-wrap: break-word;
                  font-family: inherit;
                  font-size: ${fontSizeSp.toInt()}px;
                  line-height: 1.62;
                }
                p { margin: 0 0 12px 0; }
                h1, h2, h3, h4 {
                  line-height: 1.3;
                  letter-spacing: -0.01em;
                  margin: 14px 0 8px 0;
                }
                a { color: $linkColor; text-decoration: underline; text-underline-offset: 2px; }
                img, svg, video {
                  max-width: 100% !important;
                  height: auto !important;
                  border-radius: 12px;
                }
                table {
                  max-width: 100% !important;
                }
                td, th {
                  word-break: break-word;
                }
                pre, code {
                  white-space: pre-wrap;
                  word-break: break-word;
                  font-size: ${(fontSizeSp - 1f).coerceAtLeast(12f).toInt()}px;
                }
                blockquote {
                  margin: 10px 0;
                  padding-left: 12px;
                  border-left: 3px solid $quoteBorder;
                  color: $quoteText;
                }
                .onemail-blocked-img {
                  display: inline-block;
                  padding: 4px 10px;
                  margin: 2px 0;
                  border-radius: 8px;
                  border: 1px dashed $quoteBorder;
                  color: $quoteText;
                  font-size: 12px;
                }
              </style>
            </head>
            <body>
              <div class="onemail-wrapper">$bodyContent</div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun stripRemoteImages(html: String): String {
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("img").forEach { img ->
            val src = img.attr("src").trim()
            if (src.startsWith("http://", ignoreCase = true) ||
                src.startsWith("https://", ignoreCase = true)
            ) {
                val alt = img.attr("alt").ifBlank { "Remote image blocked" }
                img.replaceWith(
                    Element("span")
                        .addClass("onemail-blocked-img")
                        .text("[Image: $alt]")
                )
            }
        }
        return doc.body().html()
    }

    fun extractPlainText(html: String): String {
        if (html.isBlank()) return ""
        return Jsoup.parse(html).text().trim()
    }

    fun extractUnsubscribeLinkFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html)
        val candidate = doc.select("a[href]").firstOrNull { el ->
            val text = el.text().lowercase()
            val href = el.attr("href").lowercase()
            (text.contains("unsubscribe") || text.contains("opt out") || href.contains("unsubscribe")) &&
                (href.startsWith("http://") || href.startsWith("https://"))
        }
        return candidate?.attr("href")
    }
}
