package com.lidesheng.misland.hook

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

class HookIsland : XposedModule() {

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        super.onModuleLoaded(param)
        log("onModuleLoaded: Misland module is active in system")
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        super.onPackageLoaded(param)
        // 使用最原始的 Log.i 确保不被系统过滤，且不依赖任何自定义方法
        android.util.Log.i("Misland", "!!!! onPackageLoaded: ${param.packageName} !!!!")

        when (param.packageName) {
            "com.android.systemui" -> {
                log("SystemUI loaded, starting hooks...")
                initSystemUIHooks(param)
            }
            "miui.systemui.plugin" -> {
                log("SystemUI Plugin loaded, starting hooks...")
                initPluginHooks(param)
            }
            "com.android.settings" -> {
                log("Settings loaded, starting hooks...")
                initSettingsHooks(param)
            }
        }
    }

    private fun initSystemUIHooks(param: PackageLoadedParam) {
        val classLoader = param.defaultClassLoader
        log("SystemUI ClassLoader: $classLoader")
    }

    private fun initPluginHooks(param: PackageLoadedParam) {
        log("SystemUI Plugin initializing...")
    }

    private fun initSettingsHooks(param: PackageLoadedParam) {
        HookSettings(this, param).init()
    }

    internal fun log(message: String) {
        android.util.Log.i("Misland", message)
    }
}
