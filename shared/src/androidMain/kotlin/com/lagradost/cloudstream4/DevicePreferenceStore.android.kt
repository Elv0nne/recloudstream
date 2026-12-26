package com.lagradost.cloudstream4

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.mihon.common.preference.AndroidPreferenceStore


private val appSettingsLock = Any()

@Volatile
private var cachedAppSettings: AppSettings? = null

@Composable
actual fun rememberAppSettings(): AppSettings {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    return remember(appContext) { AppSettings(appContext) }
}

fun AppSettings(context: Context): AppSettings {
    val appContext = context.applicationContext ?: context
    return cachedAppSettings ?: synchronized(appSettingsLock) {
        cachedAppSettings ?: AppSettings(
            preferences = AndroidPreferenceStore(appContext)
        ).also { cachedAppSettings = it }
    }
}
