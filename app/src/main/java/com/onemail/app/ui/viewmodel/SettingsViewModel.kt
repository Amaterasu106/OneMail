package com.onemail.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.model.AppAccentPalette
import com.onemail.app.data.model.AppFontStyle
import com.onemail.app.data.model.AppThemeStyle
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.DarkModePreference
import com.onemail.app.data.model.ListDensity
import com.onemail.app.data.model.SwipeAction
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.data.preferences.SettingsDataStore
import com.onemail.app.data.repository.MailRepository
import com.onemail.app.sync.NotificationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val repository: MailRepository,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val accounts: StateFlow<List<AccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun updateThemeStyle(style: AppThemeStyle, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateThemeStyle(style)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(themeStyle = style) }
    }

    fun updateAccentPalette(palette: AppAccentPalette, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateAccentPalette(palette)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(accentPalette = palette) }
    }

    fun updateSyncWindowDays(days: Int, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateSyncWindowDays(days)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(syncWindowDays = days) }
    }

    fun updateDarkMode(mode: DarkModePreference, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateDarkMode(mode)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(darkMode = mode) }
    }

    fun updateCornerRadius(dp: Int, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateCornerRadius(dp)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(cornerRadiusDp = dp) }
    }

    fun updateFontStyle(style: AppFontStyle, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateFontStyle(style)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(fontStyle = style) }
    }

    fun toggleBottomBarItem(itemId: String, accountId: String? = null) = viewModelScope.launch {
        if (itemId == BottomBarItem.INBOX.id) return@launch
        if (accountId == null) {
            settingsDataStore.toggleBottomBarItem(itemId)
        } else {
            settingsDataStore.updateAccountOverride(accountId) { prof ->
                val next = prof.enabledBottomItems.toMutableSet()
                if (!next.add(itemId)) next.remove(itemId)
                next.add(BottomBarItem.INBOX.id)
                prof.copy(enabledBottomItems = next)
            }
        }
    }

    fun copyProfileToAccounts(sourceAccountId: String?, targetAccountIds: List<String>) = viewModelScope.launch {
        if (targetAccountIds.isEmpty()) return@launch
        settingsDataStore.copyProfileToAccounts(sourceAccountId, targetAccountIds)
        _toastMessage.value = "Applied profile to ${targetAccountIds.size} account(s)"
    }

    fun resetAccountProfile(accountId: String) = viewModelScope.launch {
        settingsDataStore.clearAccountOverride(accountId)
        _toastMessage.value = "Account reset to Global defaults"
    }

    fun updateDensity(density: ListDensity) = viewModelScope.launch {
        settingsDataStore.updateDensity(density)
    }

    fun setShowAvatars(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setShowAvatars(enabled)
    }

    fun setShowPreviews(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setShowPreviews(enabled)
    }

    fun updateFontSize(sp: Float, accountId: String? = null) = viewModelScope.launch {
        if (accountId == null) settingsDataStore.updateFontSize(sp)
        else settingsDataStore.updateAccountOverride(accountId) { it.copy(fontSizeSp = sp.coerceIn(12f, 20f)) }
    }

    fun setRtl(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setRtl(enabled)
    }

    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setReduceMotion(enabled)
    }

    fun setBlockRemoteImages(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setBlockRemoteImages(enabled)
    }

    fun setRequireDeliberateSwipe(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setRequireDeliberateSwipe(enabled)
    }

    fun setLeftSwipeAction(action: SwipeAction) = viewModelScope.launch {
        settingsDataStore.setLeftSwipeAction(action)
    }

    fun setRightSwipeAction(action: SwipeAction) = viewModelScope.launch {
        settingsDataStore.setRightSwipeAction(action)
    }

    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setNotificationsEnabled(enabled)
    }

    fun setQuietHoursEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.setQuietHoursEnabled(enabled)
    }

    fun setQuietHoursWindow(startMinutes: Int, endMinutes: Int) = viewModelScope.launch {
        settingsDataStore.setQuietHoursWindow(startMinutes, endMinutes)
    }

    fun ensureChannelId(account: AccountEntity): String =
        notificationHelper.ensureAccountChannel(account)

    fun updateSignature(accountId: String, signature: String) = viewModelScope.launch {
        repository.updateAccountSignature(accountId, signature)
        _toastMessage.value = "Signature saved"
    }

    fun disconnectAccount(accountId: String) = viewModelScope.launch {
        repository.disconnectAccount(accountId)
        _toastMessage.value = "Account disconnected and credentials wiped"
    }

    fun clearCache() = viewModelScope.launch {
        repository.clearLocalCache()
        _toastMessage.value = "Local cache cleared"
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
