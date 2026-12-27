package de.mm20.launcher2.ui.launcher

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Emits once, then whenever what is at [uri] changes. Without access only once: collect it again when it is given. */
internal fun Context.changesOf(uri: Uri): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    try {
        contentResolver.registerContentObserver(uri, true, observer)
    } catch (e: SecurityException) {
        // No such app, or no access to it
    }
    trySend(Unit)
    awaitClose { contentResolver.unregisterContentObserver(observer) }
}.conflate()
