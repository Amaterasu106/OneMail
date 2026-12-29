package com.onemail.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.local.MessageListItem
import com.onemail.app.data.model.AppThemeStyle
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.MailFilter
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.model.SwipeAction
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.data.preferences.SettingsDataStore
import com.onemail.app.data.remote.RemoteMailAction
import com.onemail.app.data.repository.MailRepository
import com.onemail.app.sync.NotificationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InboxFilterParams(
    val accountId: String?,
    val folder: MailFolder,
    val query: String,
    val filter: MailFilter
)

data class UndoBannerState(
    val label: String,
    val messages: List<MessageEntity>,
    val reverseAction: RemoteMailAction? = null,
    val wasSnooze: Boolean = false
)

@Immutable
data class SyncCapsuleState(
    val isSyncing: Boolean,
    val daysWindow: Int,
    val fetchedCount: Int,
    val newCount: Int
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InboxViewModel @Inject constructor(
    private val repository: MailRepository,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    private val _selectedAccountId = MutableStateFlow<String?>(null)
    val selectedAccountId: StateFlow<String?> = _selectedAccountId.asStateFlow()

    private val _currentFolder = MutableStateFlow(MailFolder.INBOX)
    val currentFolder: StateFlow<MailFolder> = _currentFolder.asStateFlow()

    private val _currentFilter = MutableStateFlow(MailFilter.ALL)
    val currentFilter: StateFlow<MailFilter> = _currentFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMessageIds: StateFlow<Set<String>> = _selectedMessageIds.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _statusError = MutableStateFlow<String?>(null)
    val statusError: StateFlow<String?> = _statusError.asStateFlow()

    private val _undoBanner = MutableStateFlow<UndoBannerState?>(null)
    val undoBanner: StateFlow<UndoBannerState?> = _undoBanner.asStateFlow()

    private val _syncCapsule = MutableStateFlow<SyncCapsuleState?>(null)
    val syncCapsule: StateFlow<SyncCapsuleState?> = _syncCapsule.asStateFlow()

    private var undoTimerJob: Job? = null
    private var activeSyncJob: Job? = null
    private var capsuleHideJob: Job? = null
    private var hydrationJob: Job? = null
    private val lastSyncedAtByFolder = mutableMapOf<String, Long>()

    val accounts: StateFlow<List<AccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<UserPreferences> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val upcomingInvites: StateFlow<List<MessageEntity>> = repository.observeUpcomingInvites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val messages: StateFlow<List<MessageListItem>> = combine(
        _selectedAccountId,
        _currentFolder,
        _searchQuery,
        _currentFilter
    ) { accId, folder, query, filter ->
        InboxFilterParams(accId, folder, query, filter)
    }.flatMapLatest { params ->
        repository.observeMessageSummaries(
            accountId = params.accountId,
            folder = params.folder,
            query = params.query,
            filter = params.filter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            var didInitialSync = false
            accounts.collect { list ->
                if (list.isNotEmpty() && _selectedAccountId.value != null &&
                    list.none { it.id == _selectedAccountId.value }
                ) {
                    _selectedAccountId.value = null
                }
                if (list.isNotEmpty() && !didInitialSync) {
                    didInitialSync = true
                    // Let first UI frame paint from local Room DB immediately before network sync
                    delay(400L)
                    refresh(showSpinner = false, showCapsule = true)
                    delay(3_000L)
                    startImapIdleListeners(list)
                }
            }
        }

        // Re-sync chosen day window automatically when user changes syncWindowDays in Settings
        viewModelScope.launch {
            var lastDays: Int? = null
            preferences.map { it.syncWindowDays }.distinctUntilChanged().collect { newDays ->
                if (lastDays != null && lastDays != newDays && accounts.value.isNotEmpty()) {
                    lastSyncedAtByFolder.clear()
                    refresh(showSpinner = false, showCapsule = true, overrideDays = newDays)
                }
                lastDays = newDays
            }
        }

        // Continuous low-priority background recent-mail sync (last 3 days / newest 15)
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(25_000L)
                if (accounts.value.isNotEmpty() && !_isRefreshing.value) {
                    syncRecentQuietly()
                }
            }
        }
    }

    private fun startImapIdleListeners(accountList: List<AccountEntity>) {
        accountList.filter { acc ->
            val p = EmailProviderType.fromId(acc.provider)
            p != EmailProviderType.GMAIL && p != EmailProviderType.OUTLOOK
        }.forEach { imapAccount ->
            viewModelScope.launch(Dispatchers.IO) {
                while (isActive) {
                    val arrived = repository.awaitImapIdle(imapAccount.id)
                    if (arrived) {
                        syncRecentQuietly()
                    } else {
                        delay(15_000L)
                    }
                }
            }
        }
    }

    private suspend fun syncRecentQuietly() {
        val result = repository.syncFolderWindow(
            accountId = _selectedAccountId.value,
            folder = _currentFolder.value,
            syncWindowDays = 3,
            maxResults = 15
        )
        result.onSuccess { summary ->
            if (summary.newlyArrivedUnread.isNotEmpty()) {
                val days = preferences.value.syncWindowDays
                showCompletedCapsule(summary.totalFetchedInWindow, days, summary.newlyArrivedUnread.size)
                if (_currentFolder.value == MailFolder.INBOX) {
                    val prefs = settingsDataStore.preferencesFlow.first()
                    val accountMap = accounts.value.associateBy { it.id }
                    summary.newlyArrivedUnread.groupBy { it.accountId }.forEach { (accId, msgs) ->
                        accountMap[accId]?.let { acc ->
                            notificationHelper.showNewMessagesNotification(acc, msgs, prefs)
                        }
                    }
                }
            }
        }
    }

    fun selectAccount(accountId: String?) {
        _selectedAccountId.value = accountId
        _selectedMessageIds.value = emptySet()
    }

    fun selectFolder(folder: MailFolder) {
        if (_currentFolder.value == folder) return
        _currentFolder.value = folder
        _selectedMessageIds.value = emptySet()

        val key = "${_selectedAccountId.value ?: "all"}::${folder.id}"
        val last = lastSyncedAtByFolder[key] ?: 0L
        if (System.currentTimeMillis() - last > 30_000L) {
            refresh(showSpinner = false, showCapsule = true)
        } else {
            _isRefreshing.value = false
        }
    }

    fun selectFilter(filter: MailFilter) {
        _currentFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleThemeStyle() {
        viewModelScope.launch {
            val accId = _selectedAccountId.value
            val currentPrefs = preferences.value
            if (accId != null && currentPrefs.accountOverrides.containsKey(accId)) {
                settingsDataStore.updateAccountOverride(accId) { ov ->
                    ov.copy(
                        themeStyle = if (ov.themeStyle == AppThemeStyle.MONO_M3E) {
                            AppThemeStyle.ORGANIC_TONAL
                        } else {
                            AppThemeStyle.MONO_M3E
                        }
                    )
                }
            } else {
                settingsDataStore.toggleThemeStyle()
            }
        }
    }

    fun refresh(
        showSpinner: Boolean = true,
        showCapsule: Boolean = true,
        overrideDays: Int? = null
    ) {
        activeSyncJob?.cancel()
        val targetAccount = _selectedAccountId.value
        val targetFolder = _currentFolder.value
        val daysWindow = overrideDays ?: preferences.value.resolvedForAccount(targetAccount).syncWindowDays

        activeSyncJob = viewModelScope.launch {
            if (showSpinner) _isRefreshing.value = true
            _statusError.value = null
            if (showCapsule) {
                capsuleHideJob?.cancel()
                _syncCapsule.value = SyncCapsuleState(
                    isSyncing = true,
                    daysWindow = daysWindow,
                    fetchedCount = messages.value.size,
                    newCount = 0
                )
            }

            val res = repository.syncFolderWindow(
                accountId = targetAccount,
                folder = targetFolder,
                syncWindowDays = daysWindow,
                maxResults = 80,
                onAccountBatchSynced = { count ->
                    if (showCapsule) {
                        _syncCapsule.value = SyncCapsuleState(
                            isSyncing = true,
                            daysWindow = daysWindow,
                            fetchedCount = count,
                            newCount = 0
                        )
                    }
                }
            )

            res.onSuccess { summary ->
                lastSyncedAtByFolder["${targetAccount ?: "all"}::${targetFolder.id}"] =
                    System.currentTimeMillis()
                if (showCapsule) {
                    showCompletedCapsule(
                        fetchedCount = summary.totalFetchedInWindow.coerceAtLeast(messages.value.size),
                        daysWindow = daysWindow,
                        newCount = summary.newlyArrivedUnread.size
                    )
                }
                // Quietly pre-hydrate recent IMAP bodies in background for instant offline opens
                hydrationJob?.cancel()
                hydrationJob = viewModelScope.launch(Dispatchers.IO) {
                    repository.hydrateMissingBodiesInBackground(targetAccount, targetFolder, limit = 10)
                }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _statusError.value = err.message ?: "Unable to sync messages"
                    _syncCapsule.value = null
                }
            }
            _isRefreshing.value = false
        }
    }

    private fun showCompletedCapsule(fetchedCount: Int, daysWindow: Int, newCount: Int) {
        capsuleHideJob?.cancel()
        _syncCapsule.value = SyncCapsuleState(
            isSyncing = false,
            daysWindow = daysWindow,
            fetchedCount = fetchedCount,
            newCount = newCount
        )
        capsuleHideJob = viewModelScope.launch {
            delay(3_200L)
            _syncCapsule.value = null
        }
    }

    fun dismissError() {
        _statusError.value = null
    }

    fun toggleMessageSelection(messageId: String) {
        val current = _selectedMessageIds.value.toMutableSet()
        if (!current.add(messageId)) current.remove(messageId)
        _selectedMessageIds.value = current
    }

    fun clearSelection() {
        _selectedMessageIds.value = emptySet()
    }

    fun toggleStar(message: MessageListItem) {
        viewModelScope.launch {
            val action = if (message.isStarred) RemoteMailAction.UNSTAR else RemoteMailAction.STAR
            repository.modifyMessageById(message.id, action)
        }
    }

    fun performSwipeAction(message: MessageListItem, action: SwipeAction) {
        if (action == SwipeAction.NONE) return
        viewModelScope.launch {
            when (action) {
                SwipeAction.ARCHIVE -> {
                    repository.modifyMessageById(message.id, RemoteMailAction.ARCHIVE)?.let {
                        showUndoBanner("Archived", listOf(it), RemoteMailAction.UNARCHIVE)
                    }
                }
                SwipeAction.TRASH -> {
                    repository.modifyMessageById(message.id, RemoteMailAction.TRASH)?.let {
                        showUndoBanner("Moved to Trash", listOf(it), RemoteMailAction.UNTRASH)
                    }
                }
                SwipeAction.MARK_READ -> {
                    val remoteAction = if (message.isUnread) RemoteMailAction.MARK_READ else RemoteMailAction.MARK_UNREAD
                    val reverse = if (message.isUnread) RemoteMailAction.MARK_UNREAD else RemoteMailAction.MARK_READ
                    repository.modifyMessageById(message.id, remoteAction)?.let {
                        showUndoBanner(
                            if (message.isUnread) "Marked as read" else "Marked as unread",
                            listOf(it),
                            reverse
                        )
                    }
                }
                SwipeAction.STAR -> {
                    val remoteAction = if (message.isStarred) RemoteMailAction.UNSTAR else RemoteMailAction.STAR
                    repository.modifyMessageById(message.id, remoteAction)
                }
                SwipeAction.SNOOZE -> {
                    val full = repository.getMessageById(message.id) ?: return@launch
                    repository.snoozeMessage(message.id)
                    showUndoBanner("Snoozed for 4 hours", listOf(full), wasSnooze = true)
                }
                SwipeAction.NONE -> Unit
            }
        }
    }

    fun performBatchAction(action: RemoteMailAction) {
        val selectedIds = _selectedMessageIds.value
        if (selectedIds.isEmpty()) return
        _selectedMessageIds.value = emptySet()

        viewModelScope.launch {
            val targets = selectedIds.mapNotNull { repository.modifyMessageById(it, action) }
            val (label, reverse) = when (action) {
                RemoteMailAction.ARCHIVE -> "Archived ${targets.size}" to RemoteMailAction.UNARCHIVE
                RemoteMailAction.TRASH -> "Trashed ${targets.size}" to RemoteMailAction.UNTRASH
                RemoteMailAction.MARK_READ -> "Marked ${targets.size} read" to RemoteMailAction.MARK_UNREAD
                RemoteMailAction.MARK_UNREAD -> "Marked ${targets.size} unread" to RemoteMailAction.MARK_READ
                RemoteMailAction.STAR -> "Starred ${targets.size}" to RemoteMailAction.UNSTAR
                else -> "Updated ${targets.size}" to null
            }
            if (reverse != null && targets.isNotEmpty()) {
                showUndoBanner(label, targets, reverse)
            }
        }
    }

    fun undoLastAction() {
        val banner = _undoBanner.value ?: return
        undoTimerJob?.cancel()
        _undoBanner.value = null

        viewModelScope.launch {
            if (banner.wasSnooze) {
                banner.messages.forEach { repository.unsnoozeMessage(it.id) }
            } else if (banner.reverseAction != null) {
                banner.messages.forEach { repository.modifyMessage(it, banner.reverseAction) }
            }
        }
    }

    private fun showUndoBanner(
        label: String,
        messages: List<MessageEntity>,
        reverseAction: RemoteMailAction? = null,
        wasSnooze: Boolean = false
    ) {
        undoTimerJob?.cancel()
        _undoBanner.value = UndoBannerState(
            label = label,
            messages = messages,
            reverseAction = reverseAction,
            wasSnooze = wasSnooze
        )
        undoTimerJob = viewModelScope.launch {
            delay(5_000L)
            _undoBanner.value = null
        }
    }
}
