package com.unh.fitnesstracker.ui.outdoor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unh.fitnesstracker.data.model.UnitSystem
import com.unh.fitnesstracker.data.model.Units
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.session.GpsMath
import com.unh.fitnesstracker.data.session.OutdoorState
import com.unh.fitnesstracker.ui.main.MainScreenScaffold
import com.unh.fitnesstracker.ui.main.TopBarNav
import com.unh.fitnesstracker.ui.workout.WorkoutFormat

@Composable
fun OutdoorWorkoutScreen(
    viewModel: OutdoorViewModel,
    units: UnitSystem,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val countdown by viewModel.countdown.collectAsStateWithLifecycle()
    val saved by viewModel.lastSaved.collectAsStateWithLifecycle()
    var showDiscard by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { }

    LaunchedEffect(Unit) {
        val needed = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (needed.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) {
            permissionLauncher.launch(needed)
        }
    }

    BackHandler {
        if (phase == OutdoorPhase.SUMMARY) {
            viewModel.clearSaved()
            onDone()
        } else {
            showDiscard = true
        }
    }

    if (phase == OutdoorPhase.SUMMARY) {
        val workout = saved
        if (workout == null) {
            LaunchedEffect(Unit) { onDone() }
            return
        }
        OutdoorSummary(
            workout = workout,
            units = units,
            records = viewModel.lastRecords.map { it.type.label },
            onDone = {
                viewModel.clearSaved()
                onDone()
            },
        )
        return
    }

    val current = state
    MainScreenScaffold(
        title = current?.name ?: "Outdoor workout",
        nav = TopBarNav.Close({ showDiscard = true }),
        actions = {
            if (current != null) {
                IconButton(onClick = viewModel::toggleLock, enabled = !current.locked || true) {
                    Icon(
                        if (current.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = if (current.locked) "Unlock" else "Lock screen",
                    )
                }
            }
        },
    ) { padding ->
        when {
            phase == OutdoorPhase.COUNTDOWN -> CountdownPane(countdown, Modifier.padding(padding).fillMaxSize())
            current == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Starting…")
            }
            else -> TrackingPane(
                state = current,
                units = units,
                locked = current.locked,
                padding = padding,
                onPause = viewModel::pauseOrResume,
                onFinish = viewModel::requestFinish,
            )
        }
    }

    if (phase == OutdoorPhase.FINISH && current != null) {
        FinishOutdoorDialog(
            state = current,
            units = units,
            onKeepGoing = viewModel::cancelFinish,
            onFinish = { rating, notes ->
                if (!viewModel.finish(rating, notes)) viewModel.cancelFinish()
            },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard workout?") },
            text = { Text("GPS distance already tracked will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    viewModel.discard()
                    onDone()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun CountdownPane(count: Int, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(if (count > 0) count.toString() else "Go", fontSize = 96.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TrackingPane(
    state: OutdoorState,
    units: UnitSystem,
    locked: Boolean,
    padding: PaddingValues,
    onPause: () -> Unit,
    onFinish: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RouteMap(state.route, Modifier.fillMaxWidth().height(220.dp).weight(1f, fill = false))
        if (!state.gpsReady) {
            Text("Waiting for GPS lock… accuracy ${state.lastAccuracyM.toInt()} m", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(Units.formatDistance(state.distanceM, units), "Distance")
            Stat(WorkoutFormat.clock(state.elapsedSec), "Time")
            Stat(GpsMath.formatPace(state.paceSecPerKm), "Pace / km")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("%.1f".format(state.speedKmh), "km/h")
            Stat(state.calories.toString(), "kcal")
            Stat(if (state.splits.isEmpty()) "--" else "${state.splits.size}", "Splits")
        }
        if (state.splits.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    state.splits.takeLast(4).forEach { split ->
                        Text("Km ${split.km} · ${WorkoutFormat.clock(split.sec)}")
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onPause, enabled = !locked, modifier = Modifier.weight(1f)) {
                Text(if (state.paused) "Resume" else "Pause")
            }
            Button(onClick = onFinish, enabled = !locked, modifier = Modifier.weight(1f)) { Text("Finish") }
        }
    }
}

@Composable
private fun FinishOutdoorDialog(
    state: OutdoorState,
    units: UnitSystem,
    onKeepGoing: () -> Unit,
    onFinish: (Int?, String) -> Unit,
) {
    var rating by rememberSaveable { mutableStateOf<Int?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onKeepGoing,
        title = { Text("Finish workout?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat(WorkoutFormat.clock(state.elapsedSec), "Time")
                    Stat(Units.formatDistance(state.distanceM, units), "Distance")
                    Stat("${state.calories}", "kcal")
                }
                Text("How did it feel?")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { value ->
                        FilterChip(
                            selected = rating == value,
                            onClick = { rating = if (rating == value) null else value },
                            label = { Text(value.toString()) },
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onFinish(rating, notes) }) { Text("Finish & Save") } },
        dismissButton = { TextButton(onClick = onKeepGoing) { Text("Keep going") } },
    )
}

@Composable
private fun OutdoorSummary(
    workout: Workout,
    units: UnitSystem,
    records: List<String>,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    MainScreenScaffold(
        title = "Workout saved",
        nav = TopBarNav.Close(onDone),
        actions = {
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, WorkoutFormat.shareText(workout, units))
                context.startActivity(Intent.createChooser(send, "Share workout"))
            }) { Icon(Icons.Filled.Share, contentDescription = "Share") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(workout.name, style = MaterialTheme.typography.headlineSmall)
                Text(WorkoutFormat.dateTime(workout.startedAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat(WorkoutFormat.clock(workout.durationSec), "Time")
                        Stat(Units.formatDistance(workout.distanceM, units), "Distance")
                        Stat(GpsMath.formatPace(workout.avgPaceSecPerKm), "Pace")
                    }
                }
            }
            item { RouteMap(workout.route, Modifier.fillMaxWidth().height(200.dp)) }
            if (records.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("New records", style = MaterialTheme.typography.titleMedium)
                            records.forEach { Text(it) }
                        }
                    }
                }
            }
            items(workout.splits) { split ->
                Text("Split ${split.km} km · ${WorkoutFormat.clock(split.sec)}")
            }
            item {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
