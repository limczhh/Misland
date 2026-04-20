package com.lidesheng.misland.ui.page

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lidesheng.misland.ui.utils.AppInfo
import com.lidesheng.misland.ui.utils.FocusNotificationManager
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 全局图标内存缓存，避免反复解码 Bitmap
private val iconCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()

@Composable
fun FocusNotificationPage(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    var allApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var hasLoaded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }

    val filteredApps = remember(allApps, searchQuery) {
        if (searchQuery.isEmpty()) {
            allApps
        } else {
            allApps.filter { 
                it.label.contains(searchQuery, ignoreCase = true) || 
                it.packageName.contains(searchQuery, ignoreCase = true) 
            }
        }
    }

    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())

    // 状态刷新与实时监听逻辑
    DisposableEffect(lifecycleOwner) {
        // 1. 初始/恢复时加载（触发先缓存后异步流程）
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                FocusNotificationManager.loadApps(context) { apps ->
                    allApps = apps
                    hasLoaded = true
                }
            }
        }
        
        // 2. 注册全时实时监听器（异步嘛，那边一变这边立刻更新）
        val realtimeReceiver = FocusNotificationManager.registerRealtimeObserver(context) { pkg, enabled ->
            allApps = allApps.map { 
                if (it.packageName == pkg) it.copy(isEnabled = enabled) else it
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try { context.unregisterReceiver(realtimeReceiver) } catch(_: Exception) {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "焦点通知",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回"
                        )
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(
                top = paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding() + 16.dp
            )
        ) {
            // 搜索栏
            item {
                SearchBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    inputField = {
                        InputField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSearch = { isSearchExpanded = false },
                            expanded = isSearchExpanded,
                            onExpandedChange = { isSearchExpanded = it },
                            label = "搜索应用...",
                            leadingIcon = {
                                Icon(
                                    modifier = Modifier.padding(start = 12.dp, end = 8.dp),
                                    imageVector = MiuixIcons.Search,
                                    contentDescription = "搜索"
                                )
                            }
                        )
                    },
                    expanded = isSearchExpanded,
                    onExpandedChange = { isSearchExpanded = it }
                ) {
                    // 这里可以留空，因为我们是在下面的列表里直接展示过滤结果
                }
            }

            if (allApps.isNotEmpty()) {
                val enabledApps = filteredApps.filter { it.isNotificationAllowed && it.isEnabled }
                val disabledApps = filteredApps.filter { it.isNotificationAllowed && !it.isEnabled }
                val noPermissionApps = filteredApps.filter { !it.isNotificationAllowed }

                // 1. 已开启焦点通知
                if (enabledApps.isNotEmpty()) {
                    item {
                        top.yukonga.miuix.kmp.basic.SmallTitle(
                            text = "已开启焦点通知权限",
                            insideMargin = PaddingValues(10.dp, 4.dp)
                        )
                    }
                    val chunked = enabledApps.chunked(30)
                    chunked.forEachIndexed { index, chunk ->
                        item {
                            val cornerRadius = 14.dp
                            val shape = when {
                                chunked.size == 1 -> RoundedCornerShape(cornerRadius)
                                index == 0 -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
                                index == chunked.size - 1 -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
                                else -> RectangleShape
                            }
                            top.yukonga.miuix.kmp.basic.Card(
                                modifier = Modifier.fillMaxWidth().clip(shape),
                                cornerRadius = 0.dp
                            ) {
                                androidx.compose.foundation.layout.Column {
                                    chunk.forEach { app ->
                                        AppPreferenceItem(app) { isEnabled ->
                                            FocusNotificationManager.setShowFocus(context, app.packageName, isEnabled)
                                            // 立即乐观更新 UI
                                            allApps = allApps.map {
                                                if (it.packageName == app.packageName) it.copy(isEnabled = isEnabled) else it
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 未开启焦点通知（但允许了普通通知）
                if (disabledApps.isNotEmpty()) {
                    item {
                        top.yukonga.miuix.kmp.basic.SmallTitle(
                            text = "未开启焦点通知权限",
                            insideMargin = PaddingValues(10.dp, 4.dp + (if (enabledApps.isNotEmpty()) 12.dp else 0.dp))
                        )
                    }
                    val chunked = disabledApps.chunked(30)
                    chunked.forEachIndexed { index, chunk ->
                        item {
                            val cornerRadius = 14.dp
                            val shape = when {
                                chunked.size == 1 -> RoundedCornerShape(cornerRadius)
                                index == 0 -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
                                index == chunked.size - 1 -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
                                else -> RectangleShape
                            }
                            top.yukonga.miuix.kmp.basic.Card(
                                modifier = Modifier.fillMaxWidth().clip(shape),
                                cornerRadius = 0.dp
                            ) {
                                androidx.compose.foundation.layout.Column {
                                    chunk.forEach { app ->
                                        AppPreferenceItem(app) { isEnabled ->
                                            FocusNotificationManager.setShowFocus(context, app.packageName, isEnabled)
                                            allApps = allApps.map {
                                                if (it.packageName == app.packageName) it.copy(isEnabled = isEnabled) else it
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. 未允许通知权限 (BasicComponent 风格)
                if (noPermissionApps.isNotEmpty()) {
                    item {
                        top.yukonga.miuix.kmp.basic.SmallTitle(
                            text = "未允许通知权限",
                            insideMargin = PaddingValues(10.dp, 4.dp + (if (enabledApps.isNotEmpty() || disabledApps.isNotEmpty()) 12.dp else 0.dp))
                        )
                    }
                    val chunked = noPermissionApps.chunked(30)
                    chunked.forEachIndexed { index, chunk ->
                        item {
                            val cornerRadius = 14.dp
                            val shape = when {
                                chunked.size == 1 -> RoundedCornerShape(cornerRadius)
                                index == 0 -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
                                index == chunked.size - 1 -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
                                else -> RectangleShape
                            }
                            top.yukonga.miuix.kmp.basic.Card(
                                modifier = Modifier.fillMaxWidth().clip(shape),
                                cornerRadius = 0.dp
                            ) {
                                androidx.compose.foundation.layout.Column {
                                    chunk.forEach { app ->
                                        AppNoPermissionItem(app)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (hasLoaded) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "未发现应用",
                            color = MiuixTheme.colorScheme.onSurfaceVariantActions
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppPreferenceItem(app: AppInfo, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    var icon by remember(app.packageName) { mutableStateOf(iconCache[app.packageName]) }

    LaunchedEffect(app.packageName) {
        if (icon == null) {
            icon = withContext(Dispatchers.IO) {
                try {
                    context.packageManager.getApplicationIcon(app.packageName).toBitmap().also {
                        iconCache[app.packageName] = it
                    }
                } catch (_: Exception) { null }
            }
        }
    }

    SwitchPreference(
        title = app.label,
        checked = app.isEnabled,
        onCheckedChange = onToggle,
        startAction = {
            if (icon != null) {
                Image(
                    bitmap = icon!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .padding(end = 5.dp)
                )
            } else {
                Box(modifier = Modifier.size(40.dp).padding(end = 5.dp))
            }
        }
    )
}

@Composable
fun AppNoPermissionItem(app: AppInfo) {
    val context = LocalContext.current
    var icon by remember(app.packageName) { mutableStateOf(iconCache[app.packageName]) }

    LaunchedEffect(app.packageName) {
        if (icon == null) {
            icon = withContext(Dispatchers.IO) {
                try {
                    context.packageManager.getApplicationIcon(app.packageName).toBitmap().also {
                        iconCache[app.packageName] = it
                    }
                } catch (_: Exception) { null }
            }
        }
    }

    BasicComponent(
        title = app.label,
        onClick = {
            val intent = Intent("android.settings.APP_NOTIFICATION_SETTINGS").apply {
                putExtra("android.provider.extra.APP_PACKAGE", app.packageName)
            }
            context.startActivity(intent)
        },
        startAction = {
            if (icon != null) {
                Image(
                    bitmap = icon!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .padding(end = 5.dp)
                )
            } else {
                Box(modifier = Modifier.size(40.dp).padding(end = 5.dp))
            }
        }
    )
}
