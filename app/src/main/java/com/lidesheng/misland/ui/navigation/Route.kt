package com.lidesheng.misland.ui.navigation

import androidx.navigation3.runtime.NavKey

sealed interface Route : NavKey {
    data object Main : Route
    data object FocusNotification : Route
}
