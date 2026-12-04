package com.example.andamdavao.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Finds the Activity behind a context, unwrapping themed wrappers and preview contexts. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
