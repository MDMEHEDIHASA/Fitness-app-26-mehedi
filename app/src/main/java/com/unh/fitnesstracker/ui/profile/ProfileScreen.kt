package com.unh.fitnesstracker.ui.profile

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unh.fitnesstracker.data.model.UnitSystem
import com.unh.fitnesstracker.data.model.Units
import com.unh.fitnesstracker.ui.components.FetchError
import com.unh.fitnesstracker.ui.components.InitialsAvatar
import com.unh.fitnesstracker.ui.main.MainScreenScaffold
import com.unh.fitnesstracker.ui.main.TopBarNav
import com.unh.fitnesstracker.ui.navigation.Routes

private val restOptions = listOf(30, 45, 60, 90, 120, 150, 180, 240, 300)

private enum class ProfileDialog { EDIT, UNITS, REST, EXPORT, DELETE }

/** S28 Profile & Settings. */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onMenuClick: () -> Unit,
    onNavigate: (String) -> Unit,
    onLogOutClick: () -> Unit,
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val exportUri by viewModel.exportUri.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var openDialog by rememberSaveable { mutableStateOf<ProfileDialog?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onMessageShown()
        }
    }

    LaunchedEffect(exportUri) {
        val uri = exportUri ?: return@LaunchedEffect
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Export my data"))
        viewModel.onExportShared()
    }

    MainScreenScaffold(
        title = "Profile",
        nav = TopBarNav.Menu(onMenuClick),
        actions = {
            TextButton(onClick = { openDialog = ProfileDialog.EDIT }, enabled = profile != null) { Text("Edit") }
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        val p = profile
        val error = loadError
        if (p == null && error != null) {
            FetchError(error, onRetry = viewModel::retry, modifier = Modifier.padding(padding))
            return@MainScreenScaffold
        }
        if (p == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
            return@MainScreenScaffold
        }

        val system = p.unitSystem
        val bodyStats = listOfNotNull(
            Units.formatHeight(p.heightCm, system),
            Units.formatWeight(p.weightKg, system),
            p.age?.let { "$it yrs" },
        ).joinToString(" · ").ifEmpty { "Not set" }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                InitialsAvatar(name = p.fullName, size = 80.dp)
                Spacer(Modifier.height(12.dp))
                Text(p.fullName.ifEmpty { "Your name" }, style = MaterialTheme.typography.titleLarge)
                Text(p.email, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Card(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
            ) {
                Row(Modifier.padding(vertical = 16.dp)) {
                    StatColumn(stats.workouts.toString(), "Workouts", Modifier.weight(1f))
                    StatColumn("${stats.streakDays} ${if (stats.streakDays == 1) "day" else "days"}", "Streak", Modifier.weight(1f))
                    StatColumn(Units.formatDistance(stats.distanceM, system), "Total", Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(8.dp))

            // ② Settings rows
            SettingsRow("Body stats", bodyStats) { openDialog = ProfileDialog.EDIT }
            SettingsRow("Units", system.label) { openDialog = ProfileDialog.UNITS }
            SettingsRow("Default rest timer", "${p.defaultRestSec} s") { openDialog = ProfileDialog.REST }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SettingsRow("Goals") { onNavigate(Routes.GOALS) }
            SettingsRow("Reminders") { onNavigate(Routes.REMINDERS) }
            SettingsRow("Smartwatch") { onNavigate(Routes.SMARTWATCH) }
            SettingsRow("Permissions", "Location, health, notifications") {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }
            SettingsRow("Export / delete my data") { openDialog = ProfileDialog.EXPORT }

            // ③ Log out
            OutlinedButton(
                onClick = onLogOutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) { Text("Log Out") }
        }

        when (openDialog) {
            ProfileDialog.EDIT -> EditProfileDialog(
                profile = p,
                onSave = {
                    viewModel.saveProfile(it)
                    openDialog = null
                },
                onDismiss = { openDialog = null },
            )
            ProfileDialog.UNITS -> ChoiceDialog(
                title = "Units",
                options = UnitSystem.entries,
                selected = system,
                label = { it.label },
                onSelect = {
                    viewModel.setUnits(it)
                    openDialog = null
                },
                onDismiss = { openDialog = null },
            )
            ProfileDialog.REST -> ChoiceDialog(
                title = "Default rest timer",
                options = restOptions,
                selected = p.defaultRestSec,
                label = { "$it seconds" },
                onSelect = {
                    viewModel.setDefaultRest(it)
                    openDialog = null
                },
                onDismiss = { openDialog = null },
            )
            ProfileDialog.EXPORT -> AlertDialog(
                onDismissRequest = { openDialog = null },
                title = { Text("Your data") },
                text = {
                    Text("Export a JSON file of workouts, goals, reminders, and profile, or permanently delete everything including the account.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        openDialog = null
                        viewModel.exportData(context)
                    }) { Text("Export JSON") }
                },
                dismissButton = {
                    TextButton(onClick = { openDialog = ProfileDialog.DELETE }) { Text("Delete everything") }
                },
            )
            ProfileDialog.DELETE -> AlertDialog(
                onDismissRequest = { openDialog = null },
                title = { Text("Delete account?") },
                text = { Text("This removes every workout, goal, reminder, and the Firebase account. It cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        openDialog = null
                        viewModel.deleteAllData(onLogOutClick)
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { openDialog = null }) { Text("Cancel") } },
            )
            null -> Unit
        }
    }
}

@Composable
private fun StatColumn(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsRow(title: String, value: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = value?.let { { Text(it) } },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
