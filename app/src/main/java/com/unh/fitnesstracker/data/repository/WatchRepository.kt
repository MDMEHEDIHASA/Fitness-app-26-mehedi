package com.unh.fitnesstracker.data.repository

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class WatchStatus(
    val connected: Boolean = false,
    val nodeName: String = "",
    val heartRateBpm: Int? = null,
    val steps: Int? = null,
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
            Wearable.getNodeClient(app).connectedNodes
                .addOnSuccessListener { nodes -> applyNodes(nodes) }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Node lookup failed", e)
                    refreshCapability()
                }
        }.onFailure { Log.w(TAG, "Watch node lookup failed", it) }
        refreshCapability()
    }

    fun onPeerConnected(node: Node) {
        _status.value = _status.value.copy(
            connected = true,
            nodeName = node.displayName,
            lastSyncAt = System.currentTimeMillis(),
        )
    }

    fun onMessage(event: MessageEvent) {
        val path = event.path
        val text = event.data.toString(Charsets.UTF_8)
        when {
            path.endsWith("/hr") || path.contains("heartrate") -> {
                val bpm = text.toIntOrNull() ?: return
                if (bpm > 0) _status.value = _status.value.copy(heartRateBpm = bpm, lastSyncAt = System.currentTimeMillis())
            }
            path.endsWith("/steps") -> {
                val steps = text.toIntOrNull() ?: return
                if (steps >= 0) _status.value = _status.value.copy(steps = steps, lastSyncAt = System.currentTimeMillis())
            }
            path.endsWith("/battery") -> {
                val pct = text.toIntOrNull() ?: return
                if (pct > 0) _status.value = _status.value.copy(batteryPct = pct)
            }
        }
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
        applyNodes(nodes)
        nodes.forEach { node ->
            runCatching {
                Wearable.getMessageClient(app).sendMessage(node.id, path, payload).await()
            }.onFailure { Log.w(TAG, "Message $path failed", it) }
        }
        _status.value = _status.value.copy(lastSyncAt = System.currentTimeMillis())
        return true
    }

    private fun refreshCapability() {
        runCatching {
            Wearable.getCapabilityClient(app)
                .getCapability(CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .addOnSuccessListener { info ->
                    if (!_status.value.connected) applyNodes(info.nodes)
                }
        }
    }

    private fun applyNodes(nodes: Collection<Node>) {
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        _status.value = _status.value.copy(
            connected = node != null,
            nodeName = node?.displayName.orEmpty(),
            lastSyncAt = if (node != null) System.currentTimeMillis() else _status.value.lastSyncAt,
        )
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
            if (path.endsWith("/steps") || path.contains("steps")) {
                val steps = map.getInt("count", 0).takeIf { it > 0 }
                    ?: map.getInt("steps", 0).takeIf { it > 0 }
                if (steps != null) {
                    _status.value = _status.value.copy(steps = steps, lastSyncAt = System.currentTimeMillis())
                }
            }
            if (path.endsWith("/battery")) {
                _status.value = _status.value.copy(batteryPct = map.getInt("pct", 0).takeIf { it > 0 })
            }
        }
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        refresh()
    }

    companion object {
        const val CAPABILITY = "fitness_tracker_watch"
        private const val TAG = "WatchRepository"
    }
}
