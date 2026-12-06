package com.vibe.photomemo.data

import android.content.Context

/** 촬영 방식. system: 폰 기본 카메라 앱, inapp: 앱 카메라(이전 사진을 겹쳐 보여줌). */
object CaptureMode {
    private const val PREFS = "capture"
    private const val KEY = "mode"
    const val SYSTEM = "system"
    const val INAPP = "inapp"

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, SYSTEM) ?: SYSTEM

    fun set(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, value).apply()
    }
}
