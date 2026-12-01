package com.unh.fitnesstracker.ui.watch

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.WearableListenerService
import com.unh.fitnesstracker.FitnessApp

/** Updates phone-side watch connection whenever a Wear OS node appears, leaves, or sends data. */
class WatchListenerService : WearableListenerService() {

    private fun repo() = (application as? FitnessApp)?.container?.watchRepository

    override fun onCreate() {
        super.onCreate()
        repo()?.refresh()
    }

    override fun onPeerConnected(peer: Node) {
        repo()?.onPeerConnected(peer)
    }

    override fun onPeerDisconnected(peer: Node) {
        repo()?.refresh()
    }

    override fun onConnectedNodes(connectedNodes: MutableList<Node>) {
        repo()?.refresh()
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        repo()?.onCapabilityChanged(capabilityInfo)
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        repo()?.onDataChanged(dataEvents)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        repo()?.onMessage(messageEvent)
    }
}
