package com.hrslauncher

import android.content.Context

/** App version without enabling BuildConfig generation. */
object BuildConfigCompat {
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"
}
