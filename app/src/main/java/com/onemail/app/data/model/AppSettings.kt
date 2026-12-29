package com.onemail.app.data.model

enum class AppThemeStyle(val label: String) {
    ORGANIC_TONAL("Organic Tonal"),
    MONO_M3E("Mono M3E")
}

enum class AppAccentPalette(val label: String, val swatchHex: Long) {
    SAGE_GREEN("Sage", 0xFF46644E),
    OCEAN_BLUE("Blue", 0xFF2F6BFF),
    TERRACOTTA("Coral", 0xFFA84B31),
    LAVENDER("Lavender", 0xFF6449A6),
    WARM_AMBER("Amber", 0xFF8E6214),
    SLATE_MONO("Mono", 0xFF18181B)
}

enum class AppFontStyle(val label: String) {
    SANS("Sans"),
    ROUNDED("Rounded"),
    SERIF("Serif"),
    MONO("Mono")
}

enum class BottomBarItem(val id: String, val label: String, val pinned: Boolean = false) {
    INBOX("inbox", "Inbox", pinned = true),
    STARRED("starred", "Starred"),
    SENT("sent", "Sent"),
    ARCHIVE("archive", "Archive"),
    DRAFTS("drafts", "Drafts"),
    SETTINGS("settings", "Settings"),
    SEARCH("search", "Search")
}

enum class DarkModePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ListDensity(val label: String) {
    COMPACT("Compact"),
    COZY("Cozy"),
    COMFORTABLE("Comfortable")
}

enum class SwipeAction(val label: String) {
    ARCHIVE("Archive"),
    TRASH("Trash"),
    MARK_READ("Mark Read / Unread"),
    STAR("Star / Unstar"),
    SNOOZE("Snooze (4h)"),
    NONE("None")
}

data class AccountUiProfile(
    val themeStyle: AppThemeStyle,
    val accentPalette: AppAccentPalette,
    val darkMode: DarkModePreference,
    val fontSizeSp: Float,
    val cornerRadiusDp: Int,
    val fontStyle: AppFontStyle,
    val syncWindowDays: Int,
    val enabledBottomItems: Set<String>
)

data class UserPreferences(
    val themeStyle: AppThemeStyle = AppThemeStyle.ORGANIC_TONAL,
    val accentPalette: AppAccentPalette = AppAccentPalette.SAGE_GREEN,
    val darkMode: DarkModePreference = DarkModePreference.SYSTEM,
    val density: ListDensity = ListDensity.COZY,
    val showAvatars: Boolean = true,
    val showPreviews: Boolean = true,
    val fontSizeSp: Float = 15f,
    val cornerRadiusDp: Int = 24,
    val fontStyle: AppFontStyle = AppFontStyle.SANS,
    val enabledBottomItems: Set<String> = DEFAULT_BOTTOM_ITEMS,
    val isRtl: Boolean = false,
    val reduceMotion: Boolean = false,
    val blockRemoteImages: Boolean = false,
    val requireDeliberateSwipe: Boolean = true,
    val syncWindowDays: Int = 60,
    val leftSwipeAction: SwipeAction = SwipeAction.TRASH,
    val rightSwipeAction: SwipeAction = SwipeAction.ARCHIVE,
    val notificationsEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 22 * 60,
    val quietEndMinutes: Int = 7 * 60,
    val accountOverrides: Map<String, AccountUiProfile> = emptyMap()
) {
    fun toAccountProfile(): AccountUiProfile = AccountUiProfile(
        themeStyle = themeStyle,
        accentPalette = accentPalette,
        darkMode = darkMode,
        fontSizeSp = fontSizeSp,
        cornerRadiusDp = cornerRadiusDp,
        fontStyle = fontStyle,
        syncWindowDays = syncWindowDays,
        enabledBottomItems = enabledBottomItems
    )

    fun resolvedForAccount(accountId: String?): UserPreferences {
        if (accountId.isNullOrBlank()) return this
        val ov = accountOverrides[accountId] ?: return this
        return copy(
            themeStyle = ov.themeStyle,
            accentPalette = ov.accentPalette,
            darkMode = ov.darkMode,
            fontSizeSp = ov.fontSizeSp,
            cornerRadiusDp = ov.cornerRadiusDp,
            fontStyle = ov.fontStyle,
            syncWindowDays = ov.syncWindowDays,
            enabledBottomItems = ov.enabledBottomItems
        )
    }

    companion object {
        val syncDayOptions = listOf(7, 14, 30, 60, 90, 180)
        val cornerRadiusOptions = listOf(10, 18, 24, 32)
        val DEFAULT_BOTTOM_ITEMS: Set<String> = setOf(
            BottomBarItem.INBOX.id,
            BottomBarItem.STARRED.id,
            BottomBarItem.SENT.id,
            BottomBarItem.SETTINGS.id,
            BottomBarItem.SEARCH.id
        )
    }
}
