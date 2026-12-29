package com.onemail.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.onemail.app.data.model.AccountUiProfile
import com.onemail.app.data.model.AppAccentPalette
import com.onemail.app.data.model.AppFontStyle
import com.onemail.app.data.model.AppThemeStyle
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.DarkModePreference
import com.onemail.app.data.model.ListDensity
import com.onemail.app.data.model.SwipeAction
import com.onemail.app.data.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "onemail_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val DENSITY = stringPreferencesKey("density")
        val SHOW_AVATARS = booleanPreferencesKey("show_avatars")
        val SHOW_PREVIEWS = booleanPreferencesKey("show_previews")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val IS_RTL = booleanPreferencesKey("is_rtl")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val BLOCK_REMOTE_IMAGES = booleanPreferencesKey("block_remote_images")
        val REQUIRE_DELIBERATE_SWIPE = booleanPreferencesKey("require_deliberate_swipe")
        val SYNC_WINDOW_DAYS = intPreferencesKey("sync_window_days")
        val LEFT_SWIPE = stringPreferencesKey("left_swipe")
        val RIGHT_SWIPE = stringPreferencesKey("right_swipe")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_MINUTES = intPreferencesKey("quiet_start_minutes")
        val QUIET_END_MINUTES = intPreferencesKey("quiet_end_minutes")
        val CORNER_RADIUS_DP = intPreferencesKey("corner_radius_dp")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val ENABLED_BOTTOM_ITEMS = stringPreferencesKey("enabled_bottom_items")
        val ACCOUNT_OVERRIDES_JSON = stringPreferencesKey("account_overrides_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val rawBottom = prefs[Keys.ENABLED_BOTTOM_ITEMS]
        val bottomSet = if (rawBottom.isNullOrBlank()) {
            UserPreferences.DEFAULT_BOTTOM_ITEMS
        } else {
            rawBottom.split(",").filter { it.isNotBlank() }.toMutableSet().apply {
                add(BottomBarItem.INBOX.id)
            }
        }
        val base = UserPreferences(
            themeStyle = prefs[Keys.THEME_STYLE]?.let { name ->
                AppThemeStyle.entries.firstOrNull { it.name == name }
            } ?: AppThemeStyle.ORGANIC_TONAL,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { name ->
                AppAccentPalette.entries.firstOrNull { it.name == name }
            } ?: AppAccentPalette.SAGE_GREEN,
            darkMode = prefs[Keys.DARK_MODE]?.let { name ->
                DarkModePreference.entries.firstOrNull { it.name == name }
            } ?: DarkModePreference.SYSTEM,
            density = prefs[Keys.DENSITY]?.let { name ->
                ListDensity.entries.firstOrNull { it.name == name }
            } ?: ListDensity.COZY,
            showAvatars = prefs[Keys.SHOW_AVATARS] ?: true,
            showPreviews = prefs[Keys.SHOW_PREVIEWS] ?: true,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 15f,
            cornerRadiusDp = (prefs[Keys.CORNER_RADIUS_DP] ?: 24).coerceIn(8, 34),
            fontStyle = prefs[Keys.FONT_STYLE]?.let { name ->
                AppFontStyle.entries.firstOrNull { it.name == name }
            } ?: AppFontStyle.SANS,
            enabledBottomItems = bottomSet,
            isRtl = prefs[Keys.IS_RTL] ?: false,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            blockRemoteImages = prefs[Keys.BLOCK_REMOTE_IMAGES] ?: false,
            requireDeliberateSwipe = prefs[Keys.REQUIRE_DELIBERATE_SWIPE] ?: true,
            syncWindowDays = (prefs[Keys.SYNC_WINDOW_DAYS] ?: 60).coerceIn(1, 365),
            leftSwipeAction = prefs[Keys.LEFT_SWIPE]?.let { name ->
                SwipeAction.entries.firstOrNull { it.name == name }
            } ?: SwipeAction.TRASH,
            rightSwipeAction = prefs[Keys.RIGHT_SWIPE]?.let { name ->
                SwipeAction.entries.firstOrNull { it.name == name }
            } ?: SwipeAction.ARCHIVE,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartMinutes = prefs[Keys.QUIET_START_MINUTES] ?: (22 * 60),
            quietEndMinutes = prefs[Keys.QUIET_END_MINUTES] ?: (7 * 60)
        )
        base.copy(accountOverrides = decodeAccountOverrides(prefs[Keys.ACCOUNT_OVERRIDES_JSON], base))
    }

    suspend fun updateThemeStyle(style: AppThemeStyle) {
        context.settingsDataStore.edit { it[Keys.THEME_STYLE] = style.name }
    }

    suspend fun toggleThemeStyle() {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.THEME_STYLE]
            prefs[Keys.THEME_STYLE] = if (current == AppThemeStyle.MONO_M3E.name) {
                AppThemeStyle.ORGANIC_TONAL.name
            } else {
                AppThemeStyle.MONO_M3E.name
            }
        }
    }

    suspend fun updateAccentPalette(palette: AppAccentPalette) {
        context.settingsDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun updateDarkMode(mode: DarkModePreference) {
        context.settingsDataStore.edit { it[Keys.DARK_MODE] = mode.name }
    }

    suspend fun updateDensity(density: ListDensity) {
        context.settingsDataStore.edit { it[Keys.DENSITY] = density.name }
    }

    suspend fun setShowAvatars(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_AVATARS] = enabled }
    }

    suspend fun setShowPreviews(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_PREVIEWS] = enabled }
    }

    suspend fun updateFontSize(sp: Float) {
        context.settingsDataStore.edit { it[Keys.FONT_SIZE_SP] = sp.coerceIn(12f, 20f) }
    }

    suspend fun setRtl(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.IS_RTL] = enabled }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setBlockRemoteImages(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BLOCK_REMOTE_IMAGES] = enabled }
    }

    suspend fun setRequireDeliberateSwipe(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REQUIRE_DELIBERATE_SWIPE] = enabled }
    }

    suspend fun updateSyncWindowDays(days: Int) {
        context.settingsDataStore.edit { it[Keys.SYNC_WINDOW_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun setLeftSwipeAction(action: SwipeAction) {
        context.settingsDataStore.edit { it[Keys.LEFT_SWIPE] = action.name }
    }

    suspend fun setRightSwipeAction(action: SwipeAction) {
        context.settingsDataStore.edit { it[Keys.RIGHT_SWIPE] = action.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietHoursWindow(startMinutes: Int, endMinutes: Int) {
        context.settingsDataStore.edit {
            it[Keys.QUIET_START_MINUTES] = startMinutes
            it[Keys.QUIET_END_MINUTES] = endMinutes
        }
    }

    suspend fun updateCornerRadius(dp: Int) {
        context.settingsDataStore.edit { it[Keys.CORNER_RADIUS_DP] = dp.coerceIn(8, 34) }
    }

    suspend fun updateFontStyle(style: AppFontStyle) {
        context.settingsDataStore.edit { it[Keys.FONT_STYLE] = style.name }
    }

    suspend fun toggleBottomBarItem(itemId: String) {
        if (itemId == BottomBarItem.INBOX.id) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_BOTTOM_ITEMS]?.split(",")?.filter { it.isNotBlank() }?.toMutableSet()
                ?: UserPreferences.DEFAULT_BOTTOM_ITEMS.toMutableSet()
            if (!current.add(itemId)) {
                current.remove(itemId)
            }
            current.add(BottomBarItem.INBOX.id)
            prefs[Keys.ENABLED_BOTTOM_ITEMS] = current.joinToString(",")
        }
    }

    suspend fun updateAccountOverride(accountId: String, transform: (AccountUiProfile) -> AccountUiProfile) {
        context.settingsDataStore.edit { prefs ->
            val fallback = readBasePrefs(prefs)
            val map = decodeAccountOverrides(prefs[Keys.ACCOUNT_OVERRIDES_JSON], fallback).toMutableMap()
            val current = map[accountId] ?: fallback.toAccountProfile()
            map[accountId] = transform(current)
            prefs[Keys.ACCOUNT_OVERRIDES_JSON] = encodeAccountOverrides(map)
        }
    }

    suspend fun copyProfileToAccounts(sourceAccountId: String?, targetAccountIds: List<String>) {
        context.settingsDataStore.edit { prefs ->
            val fallback = readBasePrefs(prefs)
            val map = decodeAccountOverrides(prefs[Keys.ACCOUNT_OVERRIDES_JSON], fallback).toMutableMap()
            val sourceProfile = if (sourceAccountId == null) {
                fallback.toAccountProfile()
            } else {
                map[sourceAccountId] ?: fallback.toAccountProfile()
            }
            targetAccountIds.forEach { targetId ->
                map[targetId] = sourceProfile
            }
            // If copying from a specific account to all, also align global defaults if requested
            prefs[Keys.ACCOUNT_OVERRIDES_JSON] = encodeAccountOverrides(map)
        }
    }

    suspend fun clearAccountOverride(accountId: String) {
        context.settingsDataStore.edit { prefs ->
            val fallback = readBasePrefs(prefs)
            val map = decodeAccountOverrides(prefs[Keys.ACCOUNT_OVERRIDES_JSON], fallback).toMutableMap()
            map.remove(accountId)
            prefs[Keys.ACCOUNT_OVERRIDES_JSON] = encodeAccountOverrides(map)
        }
    }

    private fun readBasePrefs(prefs: Preferences): UserPreferences {
        val rawBottom = prefs[Keys.ENABLED_BOTTOM_ITEMS]
        val bottomSet = if (rawBottom.isNullOrBlank()) {
            UserPreferences.DEFAULT_BOTTOM_ITEMS
        } else {
            rawBottom.split(",").filter { it.isNotBlank() }.toMutableSet().apply {
                add(BottomBarItem.INBOX.id)
            }
        }
        return UserPreferences(
            themeStyle = prefs[Keys.THEME_STYLE]?.let { n -> AppThemeStyle.entries.firstOrNull { it.name == n } }
                ?: AppThemeStyle.ORGANIC_TONAL,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { n -> AppAccentPalette.entries.firstOrNull { it.name == n } }
                ?: AppAccentPalette.SAGE_GREEN,
            darkMode = prefs[Keys.DARK_MODE]?.let { n -> DarkModePreference.entries.firstOrNull { it.name == n } }
                ?: DarkModePreference.SYSTEM,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 15f,
            cornerRadiusDp = (prefs[Keys.CORNER_RADIUS_DP] ?: 24).coerceIn(8, 34),
            fontStyle = prefs[Keys.FONT_STYLE]?.let { n -> AppFontStyle.entries.firstOrNull { it.name == n } }
                ?: AppFontStyle.SANS,
            enabledBottomItems = bottomSet,
            syncWindowDays = (prefs[Keys.SYNC_WINDOW_DAYS] ?: 60).coerceIn(1, 365)
        )
    }

    private fun encodeAccountOverrides(map: Map<String, AccountUiProfile>): String {
        val root = JSONObject()
        map.forEach { (accountId, profile) ->
            val obj = JSONObject()
            obj.put("themeStyle", profile.themeStyle.name)
            obj.put("accentPalette", profile.accentPalette.name)
            obj.put("darkMode", profile.darkMode.name)
            obj.put("fontSizeSp", profile.fontSizeSp.toDouble())
            obj.put("cornerRadiusDp", profile.cornerRadiusDp)
            obj.put("fontStyle", profile.fontStyle.name)
            obj.put("syncWindowDays", profile.syncWindowDays)
            obj.put("enabledBottomItems", JSONArray(profile.enabledBottomItems.toList()))
            root.put(accountId, obj)
        }
        return root.toString()
    }

    private fun decodeAccountOverrides(raw: String?, fallback: UserPreferences): Map<String, AccountUiProfile> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, AccountUiProfile>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                val itemsArr = obj.optJSONArray("enabledBottomItems")
                val bottomSet = if (itemsArr != null) {
                    buildSet {
                        for (i in 0 until itemsArr.length()) {
                            val item = itemsArr.optString(i)
                            if (item.isNotBlank()) add(item)
                        }
                        add(BottomBarItem.INBOX.id)
                    }
                } else {
                    fallback.enabledBottomItems
                }
                result[id] = AccountUiProfile(
                    themeStyle = AppThemeStyle.entries.firstOrNull { it.name == obj.optString("themeStyle") } ?: fallback.themeStyle,
                    accentPalette = AppAccentPalette.entries.firstOrNull { it.name == obj.optString("accentPalette") } ?: fallback.accentPalette,
                    darkMode = DarkModePreference.entries.firstOrNull { it.name == obj.optString("darkMode") } ?: fallback.darkMode,
                    fontSizeSp = obj.optDouble("fontSizeSp", fallback.fontSizeSp.toDouble()).toFloat().coerceIn(12f, 20f),
                    cornerRadiusDp = obj.optInt("cornerRadiusDp", fallback.cornerRadiusDp).coerceIn(8, 34),
                    fontStyle = AppFontStyle.entries.firstOrNull { it.name == obj.optString("fontStyle") } ?: fallback.fontStyle,
                    syncWindowDays = obj.optInt("syncWindowDays", fallback.syncWindowDays).coerceIn(1, 365),
                    enabledBottomItems = bottomSet
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }
}
