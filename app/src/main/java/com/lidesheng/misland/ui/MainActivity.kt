package com.lidesheng.misland.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.lidesheng.misland.ui.navigation.AppNavigation
import com.lidesheng.misland.ui.theme.MislandTheme
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

class MainActivity : ComponentActivity() {

    private var xposedService by mutableStateOf<XposedService?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                xposedService = service
                com.lidesheng.misland.ui.utils.ConfigSync.syncAll(this@MainActivity, service)
            }

            override fun onServiceDied(service: XposedService) {
                xposedService = null
            }
        })

        setContent {
            MislandTheme {
                AppNavigation(xposedService)
            }
        }
    }
}