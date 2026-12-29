package io.github.nikarmo.automessages.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.car.app.connection.CarConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object Car {
    @VisibleForTesting
    internal val _connected = MutableStateFlow(false)

    /** Whether Android Auto is on a car screen now. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun init(context: Context) {
        CarConnection(context).type.observeForever { _connected.value = it != CarConnection.CONNECTION_TYPE_NOT_CONNECTED }
    }
}
