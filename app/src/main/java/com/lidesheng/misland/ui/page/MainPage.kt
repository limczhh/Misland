package com.lidesheng.misland.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lidesheng.misland.R
import com.lidesheng.misland.ui.Constants
import com.lidesheng.misland.ui.utils.ConfigSync
import com.lidesheng.misland.ui.utils.FocusNotificationManager
import com.lidesheng.misland.ui.navigation.LocalNavigator
import com.lidesheng.misland.ui.navigation.Route
import io.github.libxposed.service.XposedService
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.core.content.edit

@Composable
fun MainPage(service: XposedService?) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val prefs = remember { context.getSharedPreferences(Constants.PREF_NAME, android.content.Context.MODE_PRIVATE) }
    
    var islandWidth by remember { mutableFloatStateOf(prefs.getFloat(Constants.KEY_ISLAND_WIDTH, Constants.DEFAULT_ISLAND_WIDTH)) }
    var islandHeight by remember { mutableFloatStateOf(prefs.getFloat(Constants.KEY_ISLAND_HEIGHT, Constants.DEFAULT_ISLAND_HEIGHT)) }
    var showInSettings by remember { mutableStateOf(prefs.getBoolean(Constants.KEY_SETTINGS_ICON, Constants.DEFAULT_SETTINGS_ICON)) }

    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())

    // 当服务绑定时，同步一次配置到 Xposed
    LaunchedEffect(service) {
        service?.let {
            ConfigSync.syncAll(context, it)
        }
    }

    // 预加载焦点通知底表及状态，确保点击即秒开
    LaunchedEffect(Unit) {
        FocusNotificationManager.loadApps(context) { /* 仅做静默预热 */ }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(R.string.app_name),
                color = Color.Transparent,
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                start = 12.dp,
                end = 12.dp,
                bottom = padding.calculateBottomPadding() + 16.dp
            )
        ) {
            item {
                SmallTitle(
                    text = stringResource(R.string.island_settings),
                    insideMargin = PaddingValues(10.dp, 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // 宽度调节
                        ArrowPreference(
                            title = stringResource(R.string.island_width),
                            endActions = {
                                Text(
                                    text = islandWidth.toInt().toString(),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions
                                )
                            },
                            bottomAction = {
                                Slider(
                                    value = islandWidth,
                                    onValueChange = {
                                        islandWidth = it
                                        prefs.edit { putFloat(Constants.KEY_ISLAND_WIDTH, it) }
                                        service?.let { s -> ConfigSync.syncPreference(s, Constants.KEY_ISLAND_WIDTH, it) }
                                    },
                                    valueRange = 50f..300f
                                )
                            }
                        )

                        // 高度调节
                        ArrowPreference(
                            title = stringResource(R.string.island_height),
                            endActions = {
                                Text(
                                    text = islandHeight.toInt().toString(),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions
                                )
                            },
                            bottomAction = {
                                Slider(
                                    value = islandHeight,
                                    onValueChange = {
                                        islandHeight = it
                                        prefs.edit { putFloat(Constants.KEY_ISLAND_HEIGHT, it) }
                                        service?.let { s -> ConfigSync.syncPreference(s, Constants.KEY_ISLAND_HEIGHT, it) }
                                    },
                                    valueRange = 20f..100f
                                )
                            }
                        )
                    }
                }

                SmallTitle(
                    text = "模块设置",
                    insideMargin = PaddingValues(10.dp, 4.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        ArrowPreference(
                            title = "焦点通知",
                            onClick = { navigator.navigate(Route.FocusNotification) }
                        )

                        SwitchPreference(
                        title = stringResource(R.string.show_in_settings),
                        summary = stringResource(R.string.show_in_settings_summary),
                        checked = showInSettings,
                        onCheckedChange = {
                            showInSettings = it
                            prefs.edit { putBoolean(Constants.KEY_SETTINGS_ICON, it) }
                            service?.let { s -> ConfigSync.syncPreference(s, Constants.KEY_SETTINGS_ICON, it) }
                        }
                    )
                }
            }
        }
    }
    }
}
