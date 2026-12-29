package com.onemail.app

import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ProviderPresets
import com.onemail.app.data.model.TlsMode
import com.onemail.app.util.MimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MimeUtilsTest {

    @Test
    fun normalizeSubjectForThread_stripsReplyForwardPrefixes() {
        assertEquals("project kickoff", MimeUtils.normalizeSubjectForThread("Re: Fwd: Re: Project Kickoff"))
        assertEquals("(no subject)", MimeUtils.normalizeSubjectForThread("   "))
    }

    @Test
    fun parseListUnsubscribe_extractsHttpsAndMailto() {
        val (url, mailto) = MimeUtils.parseListUnsubscribe(
            "<mailto:unsub@news.example.com?subject=unsubscribe>, <https://news.example.com/unsub?id=42>"
        )
        assertEquals("https://news.example.com/unsub?id=42", url)
        assertEquals("mailto:unsub@news.example.com?subject=unsubscribe", mailto)

        val (noneUrl, noneMailto) = MimeUtils.parseListUnsubscribe(null)
        assertNull(noneUrl)
        assertNull(noneMailto)
    }

    @Test
    fun providerPresets_haveExpectedHostsAndPorts() {
        assertEquals("imap.mail.me.com", ProviderPresets.icloud.imapHost)
        assertEquals(993, ProviderPresets.icloud.imapPort)
        assertEquals("smtp.mail.me.com", ProviderPresets.icloud.smtpHost)
        assertEquals(587, ProviderPresets.icloud.smtpPort)
        assertEquals(TlsMode.STARTTLS, ProviderPresets.icloud.smtpTls)

        assertEquals("imap.mail.yahoo.com", ProviderPresets.yahoo.imapHost)
        assertEquals("smtp.mail.yahoo.com", ProviderPresets.yahoo.smtpHost)
        assertEquals(465, ProviderPresets.yahoo.smtpPort)

        assertEquals(EmailProviderType.ZOHO, ProviderPresets.zoho.provider)
        assertEquals(3, ProviderPresets.zoho.regions.size)
    }
}
