package org.swisseph.data

import android.database.SQLException
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.retryWhen

/** the storage of the phone failed (no space, a broken file or database), not the app */
fun Throwable.isStorage(): Boolean = this is SQLException || this is IOException

/** A flow of a database or a file outlives a failure of the storage: [onFirst] once, then it is read again every [pause] ms. */
fun <T> Flow<T>.retryStorage(pause: Long = 5_000, onFirst: suspend FlowCollector<T>.(Throwable) -> Unit): Flow<T> =
    retryWhen { e, attempt ->
        if (!e.isStorage()) return@retryWhen false
        if (attempt == 0L) onFirst(e)
        delay(pause)
        true
    }
