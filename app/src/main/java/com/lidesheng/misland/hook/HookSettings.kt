package com.lidesheng.misland.hook

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import com.lidesheng.misland.ui.Constants
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

class HookSettings(private val module: HookIsland, private val param: PackageLoadedParam) {

    private var isReceiverRegistered = false

    fun init() {
        module.log("!!!! HookSettings: FORCE INITIALIZING for ${param.packageName} !!!!")
        
        // 1. 尝试立即抓取
        try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentApplicationMethod = activityThreadClass.getDeclaredMethod("currentApplication")
            currentApplicationMethod.isAccessible = true
            val app = currentApplicationMethod.invoke(null) as? Context
            if (app != null) {
                module.log("HookSettings: Captured context via ActivityThread immediately")
                registerRelayReceiver(app)
            }
        } catch (e: Exception) {
            module.log("HookSettings: Immediate capture failed: ${e.message}")
        }

        // 2. 兜待 Hook 入口
        val targetClasses = listOf(
            "com.android.settings.SettingsApplication",
            "android.app.ContextWrapper"
        )
        for (className in targetClasses) {
            try {
                val clazz = param.defaultClassLoader.loadClass(className)
                val onCreateMethod = clazz.getDeclaredMethod("onCreate")
                module.hook(onCreateMethod).intercept { chain ->
                    val res = chain.proceed()
                    (chain.thisObject as? Context)?.let {
                        module.log("HookSettings: Captured context via $className.onCreate")
                        registerRelayReceiver(it)
                    }
                    res
                }
                module.log("HookSettings: Hooked $className.onCreate")
            } catch (_: Exception) {}
        }

        // 3. 原生设置 Hook
        initMiuiSettingsHook()
    }

    private fun initMiuiSettingsHook() {
        try {
            val helperClass = param.defaultClassLoader.loadClass("com.android.settings.notification.NotificationSettingsHelper")
            val notifyMethod = helperClass.getDeclaredMethod("notifyShowFocus", Context::class.java, String::class.java, Boolean::class.javaPrimitiveType, android.database.ContentObserver::class.java)
            
            module.hook(notifyMethod).intercept { chain ->
                val result = chain.proceed()
                val context = chain.args[0] as? Context
                val pkg = chain.args[1] as? String
                val enabled = chain.args[2] as? Boolean
                if (context != null && pkg != null && enabled != null) {
                    module.log("HookSettings: notifyShowFocus INTERCEPTED for $pkg -> $enabled")
                    val intent = Intent(Constants.ACTION_FOCUS_CHANGED).apply {
                        putExtra("package", pkg)
                        putExtra("enabled", enabled)
                        `package` = "com.lidesheng.misland"
                    }
                    context.sendBroadcast(intent)
                }
                result
            }
            module.log("HookSettings: notifyShowFocus hook applied for real-time sync")
            
            val miuiSettingsClass = param.defaultClassLoader.loadClass("com.android.settings.MiuiSettings")
            val updateHeaderListMethod = miuiSettingsClass.getDeclaredMethod("updateHeaderList", List::class.java)
            module.deoptimize(updateHeaderListMethod)
// ... (rest of the code remains but I should make sure I don't break simple replacement)
            module.hook(updateHeaderListMethod).intercept { chain ->
                val result = chain.proceed()
                val prefs = module.getRemotePreferences(Constants.PREF_NAME)
                if (!prefs.getBoolean(Constants.KEY_SETTINGS_ICON, Constants.DEFAULT_SETTINGS_ICON)) {
                    return@intercept result
                }

                @Suppress("UNCHECKED_CAST")
                val headers = chain.args[0] as? MutableList<Any> ?: return@intercept result
                val activity = chain.thisObject as? Activity ?: return@intercept result
                
                // 检查是否已经存在
                if (headers.any { it.javaClass.name.contains("PreferenceActivity\$Header") && 
                    try { it.javaClass.getField("id").get(it) == 666L } catch(_: Exception) { false } }) {
                    return@intercept result
                }

                createMislandHeader(activity, param.defaultClassLoader)?.let { header ->
                    insertHeaderAtTop(headers, activity, header)
                }
                result
            }
            module.log("RelayServer: MiuiSettings hook applied")
        } catch (e: Exception) {
            module.log("RelayServer: MiuiSettings hook failed: ${e.message}")
        }
    }

    private fun registerRelayReceiver(context: Context) {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Constants.ACTION_FOCUS_GET_APPS)
            addAction(Constants.ACTION_FOCUS_SET_STATE)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                module.log("RelayServer HANDSHAKE: Action ${intent.action}")
                when (intent.action) {
                    Constants.ACTION_FOCUS_GET_APPS -> handleGetApps(context)
                    Constants.ACTION_FOCUS_SET_STATE -> {
                        val pkg = intent.getStringExtra("package") ?: return
                        val enable = intent.getBooleanExtra("enable", false)
                        handleSetState(context, pkg, enable)
                    }
                }
            }
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        isReceiverRegistered = true
        module.log("RelayServer: Receiver registered successfully!")
    }

    private fun handleGetApps(context: Context) {
        module.log("HookSettings: Processing handleGetApps request (v3)...")
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(0)
        
        val helperClass = try {
            param.defaultClassLoader.loadClass("com.android.settings.notification.NotificationSettingsHelper")
        } catch (_: Exception) { null } ?: return

        val enabledPkgNames = ArrayList<String>()
        val allowedNotifPkgNames = ArrayList<String>()

        // 获取 INotificationManager 用于查询真实通知权限
        val inm = try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getServiceMethod = serviceManagerClass.getMethod("getService", String::class.java)
            val binder = getServiceMethod.invoke(null, "notification") as android.os.IBinder
            val stubClass = Class.forName("android.app.INotificationManager\$Stub")
            val asInterfaceMethod = stubClass.getMethod("asInterface", android.os.IBinder::class.java)
            asInterfaceMethod.invoke(null, binder)
        } catch (e: Exception) {
            module.log("HookSettings: Failed to get INotificationManager: ${e.message}")
            null
        }

        val areNotifEnabledMethod = try {
            inm?.javaClass?.getMethod("areNotificationsEnabledForPackage", String::class.java, Int::class.javaPrimitiveType)
        } catch (_: Exception) { null }

        try {
            val canShowFocusMethod = helperClass.getDeclaredMethod("canShowFocus", Context::class.java, String::class.java)
            canShowFocusMethod.isAccessible = true

            apps.forEach { app ->
                if (!app.enabled) return@forEach
                
                val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                
                if (!isSystem || isUpdatedSystem) {
                    val hasLauncher = pm.getLaunchIntentForPackage(app.packageName) != null
                    if (hasLauncher) {
                        try {
                            // 1. 焦点通知权限 (MIUI 专有)
                            val isFocusEnabled = canShowFocusMethod.invoke(null, context, app.packageName) as Boolean
                            if (isFocusEnabled) {
                                enabledPkgNames.add(app.packageName)
                            }
                            
                            // 2. 通知总开关 (系统权威 API)
                            val isNotifAllowed = try {
                                areNotifEnabledMethod?.invoke(inm, app.packageName, app.uid) as? Boolean ?: true
                            } catch (_: Exception) { true }
                            if (isNotifAllowed) {
                                allowedNotifPkgNames.add(app.packageName)
                            }
                        } catch (e: Exception) {
                            module.log("HookSettings: Check failed for ${app.packageName}: ${e.message}")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            module.log("HookSettings: Loop error: ${e.message}")
        }
        
        val response = Intent(Constants.ACTION_FOCUS_RESPONSE_APPS).apply {
            putExtra("enabledPackageNames", enabledPkgNames.toTypedArray())
            putExtra("allowedNotifPackageNames", allowedNotifPkgNames.toTypedArray())
            `package` = "com.lidesheng.misland"
        }
        context.sendBroadcast(response)
        module.log("HookSettings: Sent ${enabledPkgNames.size} focus-enabled and ${allowedNotifPkgNames.size} notification-allowed apps")
    }

    private fun handleSetState(context: Context, packageName: String, enabled: Boolean) {
        try {
            val helperClass = param.defaultClassLoader.loadClass("com.android.settings.notification.NotificationSettingsHelper")
            val notifyMethod = helperClass.getDeclaredMethod("notifyShowFocus", Context::class.java, String::class.java, Boolean::class.javaPrimitiveType, android.database.ContentObserver::class.java)
            notifyMethod.isAccessible = true
            notifyMethod.invoke(null, context, packageName, enabled, null)
            module.log("RelayServer: Set focus for $packageName to $enabled")
        } catch (e: Exception) {
            module.log("HookSettings: State change failed: ${e.message}")
        }
    }

    private fun createMislandHeader(context: Context, classLoader: ClassLoader): Any? {
        val headerClass = try {
            classLoader.loadClass("com.android.settingslib.miuisettings.preference.PreferenceActivity\$Header")
        } catch (_: Exception) { null } ?: return null

        try {
            val header = headerClass.getDeclaredConstructor().newInstance()
            headerClass.getField("id").set(header, 666L)
            val pkg = "com.lidesheng.misland"
            val moduleContext = context.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
            val moduleRes = moduleContext.resources
            headerClass.getField("iconRes").set(header, moduleRes.getIdentifier("ic_launcher", "mipmap", pkg))
            headerClass.getField("title").set(header, moduleRes.getString(moduleRes.getIdentifier("app_name", "string", pkg)))

            val intent = Intent().apply {
                component = ComponentName(pkg, "$pkg.ui.MainActivity")
                putExtra("isDisplayHomeAsUpEnabled", true)
            }
            headerClass.getField("intent").set(header, intent)

            val bundle = Bundle()
            val userHandle = try {
                UserHandle::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).newInstance(0)
            } catch (_: Exception) { Process.myUserHandle() }
            bundle.putParcelableArrayList("header_user", arrayListOf(userHandle))
            headerClass.getField("extras").set(header, bundle)

            return header
        } catch (_: Exception) { return null }
    }

    private fun insertHeaderAtTop(headers: MutableList<Any>, context: Context, header: Any) {
        try {
            val deviceId = context.resources.getIdentifier("my_device", "id", "com.android.settings")
            var inserted = false
            for (i in headers.indices) {
                try {
                    val h = headers[i]
                    val id = (h.javaClass.getField("id").get(h) as? Number)?.toLong() ?: -1L
                    if (id == deviceId.toLong() && deviceId != 0) {
                        headers.add(i + 1, header)
                        inserted = true
                        break
                    }
                } catch (_: Exception) {}
            }
            if (!inserted) {
                if (headers.isNotEmpty()) headers.add(0, header) else headers.add(header)
            }
        } catch (_: Exception) {
            headers.add(0, header)
        }
    }
}
