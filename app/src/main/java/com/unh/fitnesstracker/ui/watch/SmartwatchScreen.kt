package com.unh.fitnesstracker.ui.watch

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
                    Text("Start, pause, or stop a workout on a paired Wear OS watch. Heart rate streams to Home.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = viewModel::startOnWatch, enabled = status.connected) { Text("Start on watch") }
                        OutlinedButton(onClick = viewModel::vibrate, enabled = status.connected) { Text("Buzz watch") }
                    }
                    OutlinedButton(onClick = viewModel::refresh) { Text("Refresh pairing") }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pair a Wear OS watch", style = MaterialTheme.typography.titleMedium)
                    Text("1. Put the watch on the same Google account as this phone.")
                    Text("2. Open Wear OS settings and confirm the watch is connected.")
                    Text("3. Install Fitness Tracker on the watch (Play Store on the watch, or sideload the wear APK).")
                    Text("4. Open the watch app once so it advertises the fitness_tracker_watch capability.")
                    OutlinedButton(
                        onClick = {
                            scope.launch { }
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://wearos.google.com/")),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Open Wear OS help") }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(status: WatchStatus) {
    val formatter = DateTimeFormatter.ofPattern("h:mm a")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (status.connected) "Watch connected" else "No watch connected", style = MaterialTheme.typography.titleLarge)
            if (status.nodeName.isNotBlank()) Text(status.nodeName)
            Text("Heart rate: ${status.heartRateBpm?.let { "$it bpm" } ?: "--"}")
            Text("Battery: ${status.batteryPct?.let { "$it%" } ?: "--"}")
            if (status.lastSyncAt > 0) {
                val time = Instant.ofEpochMilli(status.lastSyncAt).atZone(ZoneId.systemDefault()).format(formatter)
                Text("Last sync $time", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
