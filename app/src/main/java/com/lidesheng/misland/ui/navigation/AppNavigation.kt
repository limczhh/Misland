package com.lidesheng.misland.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.lidesheng.misland.ui.page.MainPage
import com.lidesheng.misland.ui.page.FocusNotificationPage
import io.github.libxposed.service.XposedService

@Composable
fun AppNavigation(xposedService: XposedService?) {
    val backStack = remember { mutableStateListOf<NavKey>(Route.Main) }
    val navigator = remember { Navigator(backStack) }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        val entryProvider = remember(backStack, xposedService) {
            entryProvider<NavKey> {
                entry<Route.Main> { MainPage(xposedService) }
                entry<Route.FocusNotification> { FocusNotificationPage(onBack = { navigator.pop() }) }
            }
        }
        val entries = rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
            entryProvider = entryProvider
        )

        NavDisplay(
            entries = entries,
            onBack = { navigator.pop() }
        )
    }
}
