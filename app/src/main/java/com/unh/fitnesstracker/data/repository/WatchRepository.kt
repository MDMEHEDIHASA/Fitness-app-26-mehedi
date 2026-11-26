package com.unh.fitnesstracker.data.repository

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class WatchStatus(
    val connected: Boolean = false,
    val nodeName: String = "",
    val heartRateBpm: Int? = null,
    val batteryPct: Int? = null,
    val lastSyncAt: Long = 0,
)

class WatchRepository(context: Context) : DataClient.OnDataChangedListener, CapabilityClient.OnCapabilityChangedListener {

    private val app = context.applicationContext
    private val _status = MutableStateFlow(WatchStatus())
    val status: StateFlow<WatchStatus> = _status.asStateFlow()

    fun start() {
        runCatching {
            Wearable.getDataClient(app).addListener(this)
            Wearable.getCapabilityClient(app).addListener(this, CAPABILITY)
        }.onFailure { Log.w(TAG, "Wearable listeners failed", it) }
        refresh()
    }

    fun stop() {
        runCatching {
            Wearable.getDataClient(app).removeListener(this)
            Wearable.getCapabilityClient(app).removeListener(this)
        }
    }

    fun refresh() {
        runCatching {
            Wearable.getCapabilityClient(app)
                .getCapability(CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .addOnSuccessListener { info ->
                    val node = info.nodes.firstOrNull { it.isNearby } ?: info.nodes.firstOrNull()
                    _status.value = _status.value.copy(
                        connected = node != null,
                        nodeName = node?.displayName.orEmpty(),
                        lastSyncAt = if (node != null) System.currentTimeMillis() else _status.value.lastSyncAt,
                    )
                }
        }.onFailure { Log.w(TAG, "Watch capability lookup failed", it) }
    }

    suspend fun startWorkoutOnWatch(type: String): Boolean = send("/workout/start", type.toByteArray())

    suspend fun pauseOnWatch(): Boolean = send("/workout/pause", ByteArray(0))

    suspend fun stopOnWatch(): Boolean = send("/workout/stop", ByteArray(0))

    suspend fun vibrateWatch(): Boolean = send("/watch/vibrate", ByteArray(0))

    private suspend fun send(path: String, payload: ByteArray): Boolean {
        val nodes = runCatching {
            Wearable.getNodeClient(app).connectedNodes.await()
        }.getOrElse {
            Log.w(TAG, "No Wear nodes", it)
            return false
        }
        if (nodes.isEmpty()) return false
        nodes.forEach { node ->
            runCatching {
                Wearable.getMessageClient(app).sendMessage(node.id, path, payload).await()
            }.onFailure { Log.w(TAG, "Message $path failed", it) }
        }
        _status.value = _status.value.copy(lastSyncAt = System.currentTimeMillis())
        return true
    }

    override fun onDataChanged(buffer: DataEventBuffer) {
        buffer.forEach { event ->
            if (event.type != DataEvent.TYPE_CHANGED) return@forEach
            val path = event.dataItem.uri.path.orEmpty()
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            if (path.endsWith("/hr") || path.contains("heartrate")) {
                val bpm = map.getInt("bpm", 0).takeIf { it > 0 }
                _status.value = _status.value.copy(heartRateBpm = bpm, lastSyncAt = System.currentTimeMillis())
            }
            if (path.endsWith("/battery")) {
                _status.value = _status.value.copy(batteryPct = map.getInt("pct", 0).takeIf { it > 0 })
            }
        }
    }

    override fun onCapabilityChanged(capabilityInfo: com.google.android.gms.wearable.CapabilityInfo) {
        val node = capabilityInfo.nodes.firstOrNull { it.isNearby } ?: capabilityInfo.nodes.firstOrNull()
        _status.value = _status.value.copy(
            connected = node != null,
            nodeName = node?.displayName.orEmpty(),
            lastSyncAt = System.currentTimeMillis(),
        )
    }

    companion object {
        const val CAPABILITY = "fitness_tracker_watch"
        private const val TAG = "WatchRepository"
    }
}
