package com.onemail.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.onemail.app.ui.screens.AddAccountScreen
import com.onemail.app.ui.screens.ComposeScreen
import com.onemail.app.ui.screens.CreatorScreen
import com.onemail.app.ui.screens.InboxScreen
import com.onemail.app.ui.screens.SettingsScreen
import com.onemail.app.ui.screens.ThreadScreen
import com.onemail.app.ui.theme.OneMailTheme
import com.onemail.app.ui.viewmodel.InboxViewModel

data class PendingMailtoIntent(
    val to: String = "",
    val subject: String = "",
    val body: String = ""
)

object Routes {
    const val ONBOARDING = "onboarding"
    const val INBOX = "inbox"
    const val ADD_ACCOUNT = "add_account"
    const val SETTINGS = "settings"
    const val CREATOR = "creator"
    const val THREAD = "thread/{accountId}/{threadId}"
    const val COMPOSE = "compose?replyTo={replyTo}&mode={mode}&draftId={draftId}&to={to}&subject={subject}&body={body}"

    fun thread(accountId: String, threadId: String): String =
        "thread/${Uri.encode(accountId)}/${Uri.encode(threadId)}"

    fun compose(
        replyTo: String? = null,
        mode: String? = null,
        draftId: String? = null,
        to: String? = null,
        subject: String? = null,
        body: String? = null
    ): String {
        val params = listOfNotNull(
            replyTo?.let { "replyTo=${Uri.encode(it)}" },
            mode?.let { "mode=${Uri.encode(it)}" },
            draftId?.let { "draftId=${Uri.encode(it)}" },
            to?.let { "to=${Uri.encode(it)}" },
            subject?.let { "subject=${Uri.encode(it)}" },
            body?.let { "body=${Uri.encode(it)}" }
        )
        return if (params.isEmpty()) "compose" else "compose?${params.joinToString("&")}"
    }
}

@Composable
fun OneMailRoot(
    pendingMailto: PendingMailtoIntent?,
    onConsumedMailto: () -> Unit,
    inboxViewModel: InboxViewModel = hiltViewModel()
) {
    val accounts by inboxViewModel.accounts.collectAsStateWithLifecycle()
    val preferences by inboxViewModel.preferences.collectAsStateWithLifecycle()
    val selectedAccountId by inboxViewModel.selectedAccountId.collectAsStateWithLifecycle()
    val activePreferences = preferences.resolvedForAccount(selectedAccountId)
    val navController = rememberNavController()

    val startDest = if (accounts.isEmpty()) Routes.ONBOARDING else Routes.INBOX

    LaunchedEffect(accounts.isEmpty()) {
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (accounts.isEmpty() && currentRoute != null && currentRoute != Routes.ONBOARDING && currentRoute != Routes.ADD_ACCOUNT) {
            navController.navigate(Routes.ONBOARDING) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    LaunchedEffect(pendingMailto, accounts.isNotEmpty()) {
        if (pendingMailto != null && accounts.isNotEmpty()) {
            navController.navigate(
                Routes.compose(
                    to = pendingMailto.to,
                    subject = pendingMailto.subject,
                    body = pendingMailto.body
                )
            )
            onConsumedMailto()
        }
    }

    OneMailTheme(preferences = activePreferences) {
        NavHost(
            navController = navController,
            startDestination = startDest,
            enterTransition = {
                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(180)) + fadeIn(tween(150))
            },
            exitTransition = {
                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(180)) + fadeOut(tween(120))
            },
            popEnterTransition = {
                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(180)) + fadeIn(tween(150))
            },
            popExitTransition = {
                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(180)) + fadeOut(tween(120))
            }
        ) {
            composable(Routes.ONBOARDING) {
                AddAccountScreen(
                    isOnboarding = true,
                    onBack = null,
                    onAccountConnected = {
                        navController.navigate(Routes.INBOX) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.INBOX) {
                InboxScreen(
                    viewModel = inboxViewModel,
                    onOpenThread = { accountId, threadId ->
                        navController.navigate(Routes.thread(accountId, threadId))
                    },
                    onOpenCompose = { draftId ->
                        navController.navigate(Routes.compose(draftId = draftId))
                    },
                    onOpenSettings = {
                        navController.navigate(Routes.SETTINGS)
                    },
                    onOpenAddAccount = {
                        navController.navigate(Routes.ADD_ACCOUNT)
                    }
                )
            }

            composable(Routes.ADD_ACCOUNT) {
                AddAccountScreen(
                    isOnboarding = false,
                    onBack = { navController.popBackStack() },
                    onAccountConnected = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onAddAccount = { navController.navigate(Routes.ADD_ACCOUNT) },
                    onOpenCreator = { navController.navigate(Routes.CREATOR) }
                )
            }

            composable(Routes.CREATOR) {
                CreatorScreen(
                    onBack = { navController.popBackStack() },
                    onBackToInbox = {
                        navController.navigate(Routes.INBOX) {
                            popUpTo(Routes.INBOX) { inclusive = true }
                        }
                    }
                )
            }

            composable(
                route = Routes.THREAD,
                arguments = listOf(
                    navArgument("accountId") { type = NavType.StringType },
                    navArgument("threadId") { type = NavType.StringType }
                )
            ) {
                ThreadScreen(
                    onBack = { navController.popBackStack() },
                    onReply = { messageId, mode ->
                        navController.navigate(Routes.compose(replyTo = messageId, mode = mode))
                    },
                    onUnsubscribeMailto = { mailtoAddr ->
                        navController.navigate(
                            Routes.compose(
                                to = mailtoAddr,
                                subject = "Unsubscribe",
                                body = "Please unsubscribe me from this mailing list."
                            )
                        )
                    }
                )
            }

            composable(
                route = Routes.COMPOSE,
                arguments = listOf(
                    navArgument("replyTo") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("draftId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("to") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("subject") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("body") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { backStackEntry ->
                val args = backStackEntry.arguments
                ComposeScreen(
                    replyToMessageId = args?.getString("replyTo"),
                    replyMode = args?.getString("mode"),
                    draftId = args?.getString("draftId"),
                    mailtoTo = args?.getString("to"),
                    mailtoSubject = args?.getString("subject"),
                    mailtoBody = args?.getString("body"),
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
