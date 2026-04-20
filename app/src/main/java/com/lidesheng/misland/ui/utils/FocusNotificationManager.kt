package com.lidesheng.misland.ui.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.lidesheng.misland.ui.Constants

data class AppInfo(
    val packageName: String,
    val label: String,
    var isEnabled: Boolean = false,
    var isNotificationAllowed: Boolean = true
)

object FocusNotificationManager {
    private const val TAG = "FocusNotificationManager"
    
    // 内存中的状态镜像 (包名 -> Pair(焦点开启, 通知开启))
    private val appStatusMap = mutableMapOf<String, Pair<Boolean, Boolean>>()
    
    // 全量应用列表内存缓存 (用于秒开)
    private var cachedAppList: List<AppInfo>? = null

    /**
     * 获取当前内存中的应用列表缓存
     */
    fun getCachedApps(): List<AppInfo> = cachedAppList ?: emptyList()

    private val handler = Handler(Looper.getMainLooper())

    /**
     * 向设置 App 请求应用列表及其焦点通知状态
     * 极致优化版：内存缓存秒开 + 后台扫描异步化 + Looper 线程切换
     */
    fun loadApps(context: Context, onResult: (List<AppInfo>) -> Unit) {
        // 1. 内存缓存秒开 (已经在主线程，直接返回)
        cachedAppList?.let { 
            onResult(it)
        }

        // 2. 开启后台线程进行耗时的本地扫描（防止阻塞过度动画）
        Thread {
            val pm = context.packageManager
            val prefs = context.getSharedPreferences(Constants.PREF_NAME, Context.MODE_PRIVATE)
            val cachedFocusSet = prefs.getStringSet("focus_enabled_set", emptySet()) ?: emptySet()
            val cachedNotifSet = prefs.getStringSet("notif_allowed_set", null)

            val localApps = try {
                pm.getInstalledApplications(0).filter { app ->
                    if (!app.enabled) return@filter false
                    val isSystem = (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    val isUpdatedSystem = (app.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    if (isSystem && !isUpdatedSystem) return@filter false
                    pm.getLaunchIntentForPackage(app.packageName) != null
                }.map { app ->
                    val focusEnabled = appStatusMap[app.packageName]?.first
                        ?: cachedFocusSet.contains(app.packageName)

                    // notif_allowed_set == null 表示从未同步过，全部默认 true
                    // notif_allowed_set != null 表示已同步过，以缓存为准
                    val notifAllowed = appStatusMap[app.packageName]?.second
                        ?: (cachedNotifSet?.contains(app.packageName) ?: true)

                    appStatusMap[app.packageName] = Pair(focusEnabled, notifAllowed)

                    AppInfo(
                        packageName = app.packageName,
                        label = app.loadLabel(pm).toString(),
                        isEnabled = focusEnabled,
                        isNotificationAllowed = notifAllowed
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Local scan failed: ${e.message}")
                emptyList()
            }

            val sortedApps = localApps.sortedBy { it.label }

            // 切换回主线程处理 UI 逻辑
            handler.post {
                if (cachedAppList == null || cachedAppList?.size != sortedApps.size) {
                    cachedAppList = sortedApps
                    onResult(sortedApps)
                }

                // 3. 注册同步广播接收器并请求数据
                registerSyncReceiver(context, localApps, prefs, onResult)
            }
        }.start()
    }

    private fun registerSyncReceiver(
        context: Context, 
        localApps: List<AppInfo>, 
        prefs: android.content.SharedPreferences,
        onResult: (List<AppInfo>) -> Unit
    ) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Constants.ACTION_FOCUS_RESPONSE_APPS) {
                    val enabledArray = intent.getStringArrayExtra("enabledPackageNames")?.toSet() ?: emptySet()
                    val allowedArray = intent.getStringArrayExtra("allowedNotifPackageNames")?.toSet() ?: emptySet()
                    
                    Log.d(TAG, "Sync Response: Focus=${enabledArray.size}, Notif=${allowedArray.size}")

                    val editor = prefs.edit()
                    val focusSet = mutableSetOf<String>()
                    val notifSet = mutableSetOf<String>()

                    localApps.forEach { app ->
                        val isFocus = enabledArray.contains(app.packageName)
                        val isNotif = allowedArray.contains(app.packageName)
                        appStatusMap[app.packageName] = Pair(isFocus, isNotif)
                        if (isFocus) focusSet.add(app.packageName)
                        if (isNotif) notifSet.add(app.packageName)
                    }
                    
                    editor.putStringSet("focus_enabled_set", focusSet)
                    editor.putStringSet("notif_allowed_set", notifSet)
                    editor.apply()

                    val updatedApps = localApps.map { app ->
                        val status = appStatusMap[app.packageName]!!
                        app.copy(isEnabled = status.first, isNotificationAllowed = status.second)
                    }.sortedBy { it.label }
                    
                    cachedAppList = updatedApps
                    onResult(updatedApps)
                    
                    try { context.unregisterReceiver(this) } catch (_: Exception) {}
                }
            }
        }
        
        context.registerReceiver(receiver, IntentFilter(Constants.ACTION_FOCUS_RESPONSE_APPS), Context.RECEIVER_EXPORTED)
        context.sendBroadcast(Intent(Constants.ACTION_FOCUS_GET_APPS).apply { `package` = "com.android.settings" })
    }

    /**
     * 实时监听广播（建议在 Application 或 Activity 生命周期中注册）
     */
    fun registerRealtimeObserver(context: Context, onUpdate: (String, Boolean) -> Unit): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Constants.ACTION_FOCUS_CHANGED) {
                    val pkg = intent.getStringExtra("package") ?: return
                    val enabled = intent.getBooleanExtra("enabled", false)
                    
                    val old = appStatusMap[pkg] ?: Pair(false, true)
                    appStatusMap[pkg] = Pair(enabled, old.second)

                    // 同步更新内存列表中的那一项，确保下次进入或切换时数据一致
                    cachedAppList = cachedAppList?.map { 
                        if (it.packageName == pkg) it.copy(isEnabled = enabled) else it
                    }
                    
                    Log.d(TAG, "Realtime Sync: $pkg -> $enabled")
                    onUpdate(pkg, enabled)
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(Constants.ACTION_FOCUS_CHANGED), Context.RECEIVER_EXPORTED)
        return receiver
    }

    fun setShowFocus(context: Context, packageName: String, enabled: Boolean) {
        val intent = Intent(Constants.ACTION_FOCUS_SET_STATE).apply {
            `package` = "com.android.settings"
            putExtra("package", packageName)
            putExtra("enable", enabled)
        }
        context.sendBroadcast(intent)
    }
}
