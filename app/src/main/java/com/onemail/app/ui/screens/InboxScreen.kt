package com.onemail.app.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.model.AppThemeStyle
import com.onemail.app.data.model.BottomBarItem
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.MailFilter
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.remote.RemoteMailAction
import com.onemail.app.ui.components.CurvedNotchBottomBar
import com.onemail.app.ui.components.FloatingPillBottomBar
import com.onemail.app.ui.components.MessageCard
import com.onemail.app.ui.components.OneMailLogo
import com.onemail.app.ui.components.OrganicCutoutContainer
import com.onemail.app.ui.components.SyncCapsuleToast
import com.onemail.app.ui.components.extractInitials
import com.onemail.app.ui.theme.LocalOneMailColors
import com.onemail.app.ui.theme.isEffectiveDarkTheme
import com.onemail.app.ui.viewmodel.InboxViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel,
    onOpenThread: (accountId: String, threadId: String) -> Unit,
    onOpenCompose: (draftId: String?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddAccount: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()
    val currentFolder by viewModel.currentFolder.collectAsStateWithLifecycle()
    val currentFilter by viewModel.currentFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedMessageIds.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val statusError by viewModel.statusError.collectAsStateWithLifecycle()
    val undoBanner by viewModel.undoBanner.collectAsStateWithLifecycle()
    val syncCapsule by viewModel.syncCapsule.collectAsStateWithLifecycle()

    var showSearchBar by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    val tokens = LocalOneMailColors.current
    val activePrefs = preferences.resolvedForAccount(selectedAccountId)
    val isDarkTheme = isEffectiveDarkTheme(activePrefs)
    val isOrganic = activePrefs.themeStyle == AppThemeStyle.ORGANIC_TONAL
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val activeAccount = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()

    // Status bar icons match light/dark outer canvas (or Deep Black in Mono M3E)
    val view = LocalView.current
    DisposableEffect(view, isDarkTheme, isOrganic) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = if (!isOrganic) false else !isDarkTheme
        onDispose { }
    }

    Scaffold(
        containerColor = if (isOrganic) tokens.outerBg else Color.Black,
        bottomBar = {
            if (isOrganic) {
                FloatingPillBottomBar(
                    selectedFolder = currentFolder,
                    enabledItems = activePrefs.enabledBottomItems,
                    isSearchActive = showSearchBar,
                    onSelectFolder = viewModel::selectFolder,
                    onToggleSearch = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) viewModel.updateSearchQuery("")
                    },
                    onOpenSettings = onOpenSettings,
                    onOpenCompose = { onOpenCompose(null) }
                )
            } else {
                CurvedNotchBottomBar(
                    selectedFolder = currentFolder,
                    reduceMotion = activePrefs.reduceMotion,
                    enabledItems = activePrefs.enabledBottomItems,
                    onSelectFolder = viewModel::selectFolder
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                if (selectedIds.isNotEmpty()) {
                    BulkSelectionBar(
                        selectedCount = selectedIds.size,
                        onClear = viewModel::clearSelection,
                        onMarkRead = { viewModel.performBatchAction(RemoteMailAction.MARK_READ) },
                        onStar = { viewModel.performBatchAction(RemoteMailAction.STAR) },
                        onArchive = { viewModel.performBatchAction(RemoteMailAction.ARCHIVE) },
                        onTrash = { viewModel.performBatchAction(RemoteMailAction.TRASH) }
                    )
                }

                if (isOrganic) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        val badgeInitials = activeAccount?.let {
                            extractInitials(it.displayName, it.email)
                        } ?: "1"
                        val badgeAccent = activeAccount?.let { Color(it.accentColorHex) } ?: tokens.fabBg

                        OrganicCutoutContainer(
                            accountInitials = badgeInitials,
                            accountAccentColor = badgeAccent,
                            isDarkTheme = isDarkTheme,
                            sheetRadiusDp = activePrefs.cornerRadiusDp + 6,
                            onBadgeClick = { showAccountSheet = true },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            OrganicSheetContent(
                                currentFolder = currentFolder,
                                selectedAccount = if (selectedAccountId == null) null else activeAccount,
                                syncWindowDays = activePrefs.syncWindowDays,
                                messages = messages,
                                accountMap = accountMap,
                                preferences = activePrefs,
                                selectedIds = selectedIds,
                                isRefreshing = isRefreshing,
                                statusError = statusError,
                                currentFilter = currentFilter,
                                showSearchBar = showSearchBar,
                                searchQuery = searchQuery,
                                onToggleTheme = viewModel::toggleThemeStyle,
                                onOpenAccountSheet = { showAccountSheet = true },
                                onSelectFilter = viewModel::selectFilter,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onRefresh = { viewModel.refresh(showSpinner = true, showCapsule = true) },
                                onDismissError = viewModel::dismissError,
                                onOpenThread = onOpenThread,
                                onOpenCompose = onOpenCompose,
                                onToggleSelection = viewModel::toggleMessageSelection,
                                onToggleStar = viewModel::toggleStar,
                                onSwipeLeft = { msg -> viewModel.performSwipeAction(msg, activePrefs.leftSwipeAction) },
                                onSwipeRight = { msg -> viewModel.performSwipeAction(msg, activePrefs.rightSwipeAction) }
                            )
                        }
                    }
                } else {
                    // Restored Deep Black Mono M3E Layout
                    MonoThemeHeader(
                        currentFolder = currentFolder,
                        syncWindowDays = activePrefs.syncWindowDays,
                        accounts = accounts,
                        selectedAccountId = selectedAccountId,
                        onSelectAccount = viewModel::selectAccount,
                        onToggleTheme = viewModel::toggleThemeStyle,
                        onOpenAddAccount = onOpenAddAccount
                    )
                    val monoSheetBg = if (isDarkTheme) Color(0xFF121214) else Color.White
                    val monoSheetRadius = (activePrefs.cornerRadiusDp + 6).coerceIn(14, 34).dp
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(topStart = monoSheetRadius, topEnd = monoSheetRadius),
                        color = monoSheetBg
                    ) {
                        MonoSheetContent(
                            currentFolder = currentFolder,
                            syncWindowDays = activePrefs.syncWindowDays,
                            messages = messages,
                            accountMap = accountMap,
                            preferences = activePrefs,
                            selectedIds = selectedIds,
                            isRefreshing = isRefreshing,
                            statusError = statusError,
                            currentFilter = currentFilter,
                            showSearchBar = showSearchBar,
                            searchQuery = searchQuery,
                            isDarkTheme = isDarkTheme,
                            onSelectFilter = viewModel::selectFilter,
                            onToggleSearch = {
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) viewModel.updateSearchQuery("")
                            },
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onOpenSettings = onOpenSettings,
                            onRefresh = { viewModel.refresh(showSpinner = true, showCapsule = true) },
                            onDismissError = viewModel::dismissError,
                            onOpenThread = onOpenThread,
                            onOpenCompose = onOpenCompose,
                            onToggleSelection = viewModel::toggleMessageSelection,
                            onToggleStar = viewModel::toggleStar,
                            onSwipeLeft = { msg -> viewModel.performSwipeAction(msg, activePrefs.leftSwipeAction) },
                            onSwipeRight = { msg -> viewModel.performSwipeAction(msg, activePrefs.rightSwipeAction) }
                        )
                    }
                }
            }

            // Capsule-Shaped Mail Fetch Toaster
            SyncCapsuleToast(
                state = syncCapsule,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
            )

            // 5-second Undo Toast Banner
            AnimatedVisibility(
                visible = undoBanner != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                undoBanner?.let { banner ->
                    Surface(
                        shape = CircleShape,
                        color = tokens.fabBg,
                        contentColor = tokens.fabText,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = banner.label, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = viewModel::undoLastAction) {
                                Text(
                                    text = "Undo",
                                    color = tokens.fabText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            containerColor = tokens.sheetBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Switch Inbox Account", style = MaterialTheme.typography.titleLarge)
                AccountPickerRow(
                    title = "All Inboxes",
                    subtitle = "${accounts.size} connected account${if (accounts.size == 1) "" else "s"}",
                    selected = selectedAccountId == null,
                    onClick = {
                        viewModel.selectAccount(null)
                        showAccountSheet = false
                    }
                )
                accounts.forEach { acc ->
                    val provider = EmailProviderType.fromId(acc.provider)
                    AccountPickerRow(
                        title = acc.displayName,
                        subtitle = "${provider.displayName} • ${acc.email}",
                        selected = selectedAccountId == acc.id,
                        onClick = {
                            viewModel.selectAccount(acc.id)
                            showAccountSheet = false
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MailFolder.entries.forEach { folder ->
                        val selectedFolder = currentFolder == folder
                        Surface(
                            onClick = {
                                viewModel.selectFolder(folder)
                                showAccountSheet = false
                            },
                            shape = CircleShape,
                            color = if (selectedFolder) tokens.pillActiveBg else tokens.cardUnreadBg,
                            border = BorderStroke(1.dp, tokens.sheetBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = folder.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedFolder) tokens.pillActiveText else tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = {
                        showAccountSheet = false
                        onOpenSettings()
                    },
                    shape = CircleShape,
                    color = tokens.chipBg,
                    contentColor = tokens.textPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Settings, Theme & Creator", fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(
                    onClick = {
                        showAccountSheet = false
                        onOpenAddAccount()
                    },
                    shape = CircleShape,
                    color = tokens.fabBg,
                    contentColor = tokens.fabText,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Connect Another Account", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun OrganicSheetContent(
    currentFolder: MailFolder,
    selectedAccount: AccountEntity?,
    syncWindowDays: Int,
    messages: List<com.onemail.app.data.local.MessageListItem>,
    accountMap: Map<String, AccountEntity>,
    preferences: com.onemail.app.data.model.UserPreferences,
    selectedIds: Set<String>,
    isRefreshing: Boolean,
    statusError: String?,
    currentFilter: MailFilter,
    showSearchBar: Boolean,
    searchQuery: String,
    onToggleTheme: () -> Unit,
    onOpenAccountSheet: () -> Unit,
    onSelectFilter: (MailFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenThread: (String, String) -> Unit,
    onOpenCompose: (String?) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleStar: (com.onemail.app.data.local.MessageListItem) -> Unit,
    onSwipeLeft: (com.onemail.app.data.local.MessageListItem) -> Unit,
    onSwipeRight: (com.onemail.app.data.local.MessageListItem) -> Unit
) {
    val tokens = LocalOneMailColors.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        // Exact Match to Reference Cutout Header: One Mail + Mono Toggle, then Account & Unread pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isRtl) Modifier.padding(end = 92.dp) else Modifier.padding(start = 92.dp))
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (currentFolder == MailFolder.INBOX) "One Mail • ${syncWindowDays}d"
                           else "One Mail • ${currentFolder.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = onToggleTheme,
                    shape = CircleShape,
                    color = tokens.cardUnreadBg,
                    border = BorderStroke(1.dp, tokens.sheetBorder)
                ) {
                    Text(
                        text = "Mono UI ↔",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.fabBg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenAccountSheet,
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.chipBg
                ) {
                    Text(
                        text = selectedAccount?.email?.substringBefore("@") ?: "All Inboxes",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                val unreadSelected = currentFilter == MailFilter.UNREAD
                Surface(
                    onClick = {
                        onSelectFilter(if (unreadSelected) MailFilter.ALL else MailFilter.UNREAD)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (unreadSelected) tokens.fabBg else tokens.chipBg
                ) {
                    Text(
                        text = "Unread",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (unreadSelected) tokens.fabText else tokens.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (!statusError.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Message List
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                EmptyFolderPlaceholder(
                    folder = currentFolder,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { "message" }
                    ) { message ->
                        val isSelected = message.id in selectedIds
                        MessageCard(
                            message = message,
                            account = accountMap[message.accountId],
                            preferences = preferences,
                            isSelected = isSelected,
                            inSelectionMode = selectedIds.isNotEmpty(),
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onToggleSelection(message.id)
                                } else if (message.isDraft) {
                                    onOpenCompose(message.id)
                                } else {
                                    onOpenThread(message.accountId, message.threadId)
                                }
                            },
                            onLongClick = { onToggleSelection(message.id) },
                            onToggleStar = { onToggleStar(message) },
                            onSwipeLeft = { onSwipeLeft(message) },
                            onSwipeRight = { onSwipeRight(message) }
                        )
                    }
                }
            }
        }

        // Expandable Bottom Search Field (controlled by Bottom Bar Search button)
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search ${syncWindowDays}d cached mail...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun MonoThemeHeader(
    currentFolder: MailFolder,
    syncWindowDays: Int,
    accounts: List<AccountEntity>,
    selectedAccountId: String?,
    onSelectAccount: (String?) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenAddAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OneMailLogo(
                    isDarkTheme = true,
                    size = 40.dp,
                    cornerRadius = 11.dp
                )
                Column {
                    Text(
                        text = "One Mail • ${syncWindowDays}d Cache",
                        color = Color(0xFF9E9EA8),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = currentFolder.label,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            Surface(
                onClick = onToggleTheme,
                shape = CircleShape,
                color = Color(0xFF18181B),
                border = BorderStroke(1.dp, Color(0xFF2E2E34))
            ) {
                Text(
                    text = "Mono M3E ↔",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = { onSelectAccount(null) },
                shape = CircleShape,
                color = if (selectedAccountId == null) Color.White else Color(0xFF17171A),
                border = if (selectedAccountId == null) null else BorderStroke(1.dp, Color(0xFF2A2A30))
            ) {
                Text(
                    text = "All Inboxes",
                    color = if (selectedAccountId == null) Color.Black else Color(0xFFD4D4D8),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            accounts.forEach { acc ->
                val selected = selectedAccountId == acc.id
                Surface(
                    onClick = { onSelectAccount(acc.id) },
                    shape = CircleShape,
                    color = if (selected) Color.White else Color(0xFF17171A),
                    border = if (selected) null else BorderStroke(1.dp, Color(0xFF2A2A30))
                ) {
                    Text(
                        text = acc.email.substringBefore("@"),
                        color = if (selected) Color.Black else Color(0xFFD4D4D8),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Surface(
                onClick = onOpenAddAccount,
                shape = CircleShape,
                color = Color(0xFF17171A),
                border = BorderStroke(1.dp, Color(0xFF2A2A30))
            ) {
                Text(
                    text = "+ Add",
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun MonoSheetContent(
    currentFolder: MailFolder,
    syncWindowDays: Int,
    messages: List<com.onemail.app.data.local.MessageListItem>,
    accountMap: Map<String, AccountEntity>,
    preferences: com.onemail.app.data.model.UserPreferences,
    selectedIds: Set<String>,
    isRefreshing: Boolean,
    statusError: String?,
    currentFilter: MailFilter,
    showSearchBar: Boolean,
    searchQuery: String,
    isDarkTheme: Boolean,
    onSelectFilter: (MailFilter) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenThread: (String, String) -> Unit,
    onOpenCompose: (String?) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleStar: (com.onemail.app.data.local.MessageListItem) -> Unit,
    onSwipeLeft: (com.onemail.app.data.local.MessageListItem) -> Unit,
    onSwipeRight: (com.onemail.app.data.local.MessageListItem) -> Unit
) {
    val cardBg = if (isDarkTheme) Color(0xFF1C1C20) else Color(0xFFF4F4F6)
    val textColor = if (isDarkTheme) Color(0xFFF4F4F5) else Color(0xFF111113)
    val mutedColor = if (isDarkTheme) Color(0xFFA1A1AA) else Color(0xFF6B7280)
    val borderColor = if (isDarkTheme) Color(0xFF27272A) else Color(0xFFE4E4E7)
    val showSearch = BottomBarItem.SEARCH.id in preferences.enabledBottomItems
    val showSettings = BottomBarItem.SETTINGS.id in preferences.enabledBottomItems

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MailFilter.entries.forEach { filter ->
                val selected = currentFilter == filter
                Surface(
                    onClick = { onSelectFilter(filter) },
                    shape = CircleShape,
                    color = if (selected) (if (isDarkTheme) Color.White else Color(0xFF111113)) else cardBg,
                    border = if (selected) null else BorderStroke(1.dp, borderColor)
                ) {
                    Text(
                        text = if (filter == MailFilter.HAS_ATTACHMENT) "Files" else filter.label,
                        color = if (selected) (if (isDarkTheme) Color(0xFF111113) else Color.White) else mutedColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (!statusError.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                EmptyFolderPlaceholder(
                    folder = currentFolder,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { "message" }
                    ) { message ->
                        val isSelected = message.id in selectedIds
                        MessageCard(
                            message = message,
                            account = accountMap[message.accountId],
                            preferences = preferences,
                            isSelected = isSelected,
                            inSelectionMode = selectedIds.isNotEmpty(),
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onToggleSelection(message.id)
                                } else if (message.isDraft) {
                                    onOpenCompose(message.id)
                                } else {
                                    onOpenThread(message.accountId, message.threadId)
                                }
                            },
                            onLongClick = { onToggleSelection(message.id) },
                            onToggleStar = { onToggleStar(message) },
                            onSwipeLeft = { onSwipeLeft(message) },
                            onSwipeRight = { onSwipeRight(message) }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search ${syncWindowDays}d Mono cache...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )
        }

        // Bottom Thumb-Reach Action Row right above the CurvedNotchBottomBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (showSearch || showSettings) {
                Surface(
                    shape = CircleShape,
                    color = if (isDarkTheme) Color(0xFF18181B) else Color.White,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSearch) {
                            Surface(
                                onClick = onToggleSearch,
                                shape = CircleShape,
                                color = cardBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Outlined.Search, null, tint = textColor, modifier = Modifier.size(15.dp))
                                    Text("Search", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textColor)
                                }
                            }
                        }
                        if (showSettings) {
                            Surface(
                                onClick = onOpenSettings,
                                shape = CircleShape,
                                color = cardBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Outlined.Settings, null, tint = textColor, modifier = Modifier.size(15.dp))
                                    Text("Settings", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textColor)
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (selectedIds.isEmpty()) {
                Surface(
                    onClick = { onOpenCompose(null) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDarkTheme) Color.White else Color(0xFF111113),
                    contentColor = if (isDarkTheme) Color(0xFF111113) else Color.White,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Compose", modifier = Modifier.size(17.dp))
                        Text("Compose", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountPickerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalOneMailColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) tokens.pillActiveBg else tokens.cardUnreadBg,
        border = BorderStroke(1.dp, tokens.sheetBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) tokens.pillActiveText else tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) tokens.pillActiveText.copy(alpha = 0.8f) else tokens.textMuted
                )
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = tokens.pillActiveText)
            }
        }
    }
}

@Composable
private fun BulkSelectionBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onMarkRead: () -> Unit,
    onStar: () -> Unit,
    onArchive: () -> Unit,
    onTrash: () -> Unit
) {
    val tokens = LocalOneMailColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(22.dp),
        color = tokens.pillActiveBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear selection", tint = tokens.pillActiveText)
                }
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.pillActiveText
                )
            }
            Row {
                IconButton(onClick = onMarkRead) {
                    Icon(Icons.Outlined.MarkEmailRead, contentDescription = "Mark Read", tint = tokens.pillActiveText)
                }
                IconButton(onClick = onStar) {
                    Icon(Icons.Outlined.StarOutline, contentDescription = "Star", tint = tokens.pillActiveText)
                }
                IconButton(onClick = onArchive) {
                    Icon(Icons.Outlined.Archive, contentDescription = "Archive", tint = tokens.pillActiveText)
                }
                IconButton(onClick = onTrash) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Trash", tint = tokens.pillActiveText)
                }
            }
        }
    }
}

@Composable
private fun EmptyFolderPlaceholder(
    folder: MailFolder,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val tokens = LocalOneMailColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Inbox,
            contentDescription = null,
            tint = tokens.textMuted.copy(alpha = 0.55f),
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "No messages in ${folder.label}",
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isRefreshing) "Syncing mail..." else "Pull down or tap Sync to check for new mail.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted
        )
        Spacer(Modifier.height(14.dp))
        Surface(
            onClick = onRefresh,
            shape = CircleShape,
            color = tokens.cardUnreadBg,
            border = BorderStroke(1.dp, tokens.sheetBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp), tint = tokens.fabBg)
                Text("Sync Now", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            }
        }
    }
}
