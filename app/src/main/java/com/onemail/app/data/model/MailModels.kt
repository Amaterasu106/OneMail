package com.onemail.app.data.model

import kotlinx.serialization.Serializable

enum class EmailProviderType(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val brandColorHex: Long
) {
    GMAIL("gmail", "Gmail", "Google", 0xFFEA4335),
    OUTLOOK("outlook", "Outlook / M365", "Outlook", 0xFF0078D4),
    ICLOUD("icloud", "Apple iCloud Mail", "iCloud", 0xFF0A84FF),
    YAHOO("yahoo", "Yahoo Mail", "Yahoo", 0xFF6001D2),
    ZOHO("zoho", "Zoho Mail", "Zoho", 0xFFD93829),
    CUSTOM("custom", "Custom IMAP / SMTP", "IMAP", 0xFF52525B);

    companion object {
        fun fromId(id: String): EmailProviderType =
            entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

enum class TlsMode(val label: String) {
    SSL_TLS("SSL/TLS"),
    STARTTLS("STARTTLS"),
    NONE("None")
}

data class ImapSmtpPreset(
    val provider: EmailProviderType,
    val title: String,
    val imapHost: String,
    val imapPort: Int,
    val imapTls: TlsMode,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpTls: TlsMode,
    val helperTitle: String,
    val helperNote: String,
    val helperUrl: String,
    val regions: List<ZohoRegion> = emptyList()
)

data class ZohoRegion(
    val label: String,
    val imapHost: String,
    val smtpHost: String
)

object ProviderPresets {
    val icloud = ImapSmtpPreset(
        provider = EmailProviderType.ICLOUD,
        title = "Apple iCloud Mail",
        imapHost = "imap.mail.me.com",
        imapPort = 993,
        imapTls = TlsMode.SSL_TLS,
        smtpHost = "smtp.mail.me.com",
        smtpPort = 587,
        smtpTls = TlsMode.STARTTLS,
        helperTitle = "App-Specific Password Required",
        helperNote = "Sign in at account.apple.com -> Sign-In and Security -> App-Specific Passwords, generate a password for \"One Mail\", and enter it below.",
        helperUrl = "https://account.apple.com"
    )

    val yahoo = ImapSmtpPreset(
        provider = EmailProviderType.YAHOO,
        title = "Yahoo Mail",
        imapHost = "imap.mail.yahoo.com",
        imapPort = 993,
        imapTls = TlsMode.SSL_TLS,
        smtpHost = "smtp.mail.yahoo.com",
        smtpPort = 465,
        smtpTls = TlsMode.SSL_TLS,
        helperTitle = "Yahoo App Password Required",
        helperNote = "Open login.yahoo.com -> Account Security -> Generate app password, select Other App (\"One Mail\"), and paste the generated password.",
        helperUrl = "https://login.yahoo.com/account/security"
    )

    val zoho = ImapSmtpPreset(
        provider = EmailProviderType.ZOHO,
        title = "Zoho Mail",
        imapHost = "imap.zoho.com",
        imapPort = 993,
        imapTls = TlsMode.SSL_TLS,
        smtpHost = "smtp.zoho.com",
        smtpPort = 465,
        smtpTls = TlsMode.SSL_TLS,
        helperTitle = "Zoho IMAP Access",
        helperNote = "Enable IMAP Access in Zoho Mail Settings. If 2FA is enabled, generate an Application-Specific Password in Zoho Accounts Security.",
        helperUrl = "https://accounts.zoho.com",
        regions = listOf(
            ZohoRegion("Global (.com)", "imap.zoho.com", "smtp.zoho.com"),
            ZohoRegion("India (.in)", "imap.zoho.in", "smtp.zoho.in"),
            ZohoRegion("Europe (.eu)", "imap.zoho.eu", "smtp.zoho.eu")
        )
    )

    val custom = ImapSmtpPreset(
        provider = EmailProviderType.CUSTOM,
        title = "Custom IMAP / SMTP",
        imapHost = "",
        imapPort = 993,
        imapTls = TlsMode.SSL_TLS,
        smtpHost = "",
        smtpPort = 465,
        smtpTls = TlsMode.SSL_TLS,
        helperTitle = "Manual Server Settings",
        helperNote = "Enter your domain's IMAP and SMTP hostnames, ports, and credentials (cPanel, Hostinger, Fastmail, etc.).",
        helperUrl = ""
    )

    fun forProvider(provider: EmailProviderType): ImapSmtpPreset = when (provider) {
        EmailProviderType.ICLOUD -> icloud
        EmailProviderType.YAHOO -> yahoo
        EmailProviderType.ZOHO -> zoho
        else -> custom
    }
}

enum class MailFolder(val id: String, val label: String) {
    INBOX("INBOX", "Inbox"),
    STARRED("STARRED", "Starred"),
    SENT("SENT", "Sent"),
    ARCHIVE("ARCHIVE", "Archive"),
    DRAFTS("DRAFTS", "Drafts"),
    TRASH("TRASH", "Trash");

    companion object {
        val bottomNavFolders = listOf(INBOX, STARRED, SENT, ARCHIVE, DRAFTS)
        fun fromId(id: String): MailFolder = entries.firstOrNull { it.id == id } ?: INBOX
    }
}

enum class MailFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    STARRED("Starred"),
    HAS_ATTACHMENT("Has Attachment")
}

@Serializable
data class EmailAddress(
    val name: String = "",
    val email: String = ""
) {
    val displayLabel: String
        get() = name.ifBlank { email }
}

@Serializable
data class DraftAttachmentRef(
    val uriString: String,
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class ImapConfigInput(
    val provider: EmailProviderType,
    val displayName: String,
    val email: String,
    val username: String,
    val password: String,
    val imapHost: String,
    val imapPort: Int,
    val imapTls: TlsMode,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpTls: TlsMode
)
