package com.lidesheng.misland.ui.utils

import android.content.Context
import com.lidesheng.misland.ui.Constants
import io.github.libxposed.service.XposedService

object ConfigSync {

    fun syncAll(context: Context, service: XposedService) {
        val prefs = context.getSharedPreferences(Constants.PREF_NAME, Context.MODE_PRIVATE)
        val remotePrefs = service.getRemotePreferences(Constants.PREF_NAME)
        
        val editor = remotePrefs.edit()
        prefs.all.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
            }
        }
        editor.apply()
    }

    fun syncPreference(service: XposedService, key: String, value: Any?) {
        val remotePrefs = service.getRemotePreferences(Constants.PREF_NAME)
        remotePrefs.edit().apply {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is Long -> putLong(key, value)
                is Float -> putFloat(key, value)
                is String -> putString(key, value)
            }
            apply()
        }
    }
}
