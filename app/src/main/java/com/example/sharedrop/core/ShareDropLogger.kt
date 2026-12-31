package com.example.sharedrop.core

import android.util.Log

/**
 * Lightweight logger that avoids leaking pairing tokens or authentication material.
 */
object ShareDropLogger {
    private const val TAG = "RimiWireSend"

    fun d(component: String, message: String) {
        Log.d("$TAG/$component", message)
    }

    fun w(component: String, message: String, throwable: Throwable? = null) {
        Log.w("$TAG/$component", message, throwable)
    }

    fun e(component: String, message: String, throwable: Throwable? = null) {
        Log.e("$TAG/$component", message, throwable)
    }
}
