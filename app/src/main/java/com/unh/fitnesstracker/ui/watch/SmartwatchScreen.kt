package com.unh.fitnesstracker.ui.watch

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.unh.fitnesstracker.data.repository.WatchRepository
import com.unh.fitnesstracker.data.repository.WatchStatus
import com.unh.fitnesstracker.ui.main.MainScreenScaffold
import com.unh.fitnesstracker.ui.main.TopBarNav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SmartwatchViewModel(private val watchRepository: WatchRepository) : ViewModel() {
    val status = watchRepository.status
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    init {
        watchRepository.refresh()
    }

    fun startOnWatch() = viewModelScope.launch {
        _message.value = if (watchRepository.startWorkoutOnWatch("STRENGTH")) "Start sent to watch"
        else "No watch connected"
    }

    fun vibrate() = viewModelScope.launch {
        _message.value = if (watchRepository.vibrateWatch()) "Watch buzzed" else "No watch connected"
    }

    fun refresh() = watchRepository.refresh()

    fun onMessageShown() {
        _message.value = null
    }
}

@Composable
fun SmartwatchScreen(viewModel: SmartwatchViewModel, onBack: () -> Unit) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.onMessageShown()
        }
    }

    MainScreenScaffold(
        title = "Smartwatch",
        nav = TopBarNav.Back(onBack),
        snackbarHostState = snackbar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(status)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Remote control", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Start a workout or ping a paired Wear OS watch. Heart rate and steps stream to Home when the watch app is open.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = viewModel::startOnWatch,
                            enabled = status.connected,
                            modifier = Modifier.weight(1f),
                        ) { Text("Start on watch") }
                        OutlinedButton(
                            onClick = viewModel::vibrate,
                            enabled = status.connected,
                            modifier = Modifier.weight(1f),
                        ) { Text("Buzz watch") }
                    }
                    FilledTonalButton(onClick = viewModel::refresh, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Refresh pairing")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pair a Wear OS watch", style = MaterialTheme.typography.titleMedium)
                    Text("1. Wear the watch and keep Bluetooth on. Use the same Google account as this phone.")
                    Text("2. Confirm the watch is connected in Bluetooth or Wear OS settings — any connected Wear OS device is enough.")
                    Text("3. Optional: install Fitness Tracker on the watch for live heart rate and steps.")
                    Text("4. Open the watch app once, then tap Refresh pairing on this screen.")
                    OutlinedButton(
                        onClick = {
                            scope.launch { }
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }.onFailure {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wearos.google.com/")))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Open Bluetooth settings") }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(status: WatchStatus) {
    val formatter = DateTimeFormatter.ofPattern("h:mm a")
    val connectedColor = if (status.connected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = connectedColor),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    Icons.Filled.Watch,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        if (status.connected) "Watch connected" else "No watch connected",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        status.nodeName.ifBlank { if (status.connected) "Wear OS device" else "Pair a watch to see live stats" },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Metric(Icons.Filled.Favorite, status.heartRateBpm?.let { "$it bpm" } ?: "--", "Heart rate")
                Metric(Icons.AutoMirrored.Outlined.DirectionsWalk, status.steps?.toString() ?: "--", "Steps")
                Metric(null, status.batteryPct?.let { "$it%" } ?: "--", "Battery")
            }
            if (status.lastSyncAt > 0) {
                val time = Instant.ofEpochMilli(status.lastSyncAt).atZone(ZoneId.systemDefault()).format(formatter)
                Text("Last sync $time", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Metric(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    value: String,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
