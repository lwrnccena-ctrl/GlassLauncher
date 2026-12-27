package com.vclwrnz.tongitstv.game

import android.app.Activity

/** TV build: no Google sign-in or cloud save (keeps the app light). Progress saves on the box only. Same names as the phone build. */
object CloudSave {
    val available = false
    val signedIn = false
    val account: String? = null
    val message: String? = null
    fun attach(a: Activity, canApply: () -> Boolean, onApplied: () -> Unit) {}
    fun refresh() {}
    fun signIn() {}
    fun sync() {}
}
