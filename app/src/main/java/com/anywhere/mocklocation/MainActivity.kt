package com.anywhere.mocklocation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AnywhereTheme { AnywhereApp() } }
    }
}

private fun hasLocationPermission(ctx: Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun startMock(ctx: Context, loc: SavedLocation) {
    val i = Intent(ctx, MockLocationService::class.java)
        .setAction(MockLocationService.ACTION_START)
        .putExtra(MockLocationService.EXTRA_ID, loc.id)
        .putExtra(MockLocationService.EXTRA_NAME, loc.name)
        .putExtra(MockLocationService.EXTRA_LAT, loc.lat)
        .putExtra(MockLocationService.EXTRA_LNG, loc.lng)
    ContextCompat.startForegroundService(ctx, i)
}

private fun stopMock(ctx: Context) {
    ctx.stopService(Intent(ctx, MockLocationService::class.java))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnywhereApp() {
    val ctx = LocalContext.current
    val store = remember { LocationStore(ctx) }
    var items by remember { mutableStateOf(store.load()) }
    val activeId by MockState.activeId.collectAsState()

    var formOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedLocation?>(null) }
    var deleting by remember { mutableStateOf<SavedLocation?>(null) }
    var showSetup by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<SavedLocation?>(null) }

    fun persist(list: List<SavedLocation>) {
        items = list
        store.save(list)
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val loc = pending
        pending = null
        if (loc != null && hasLocationPermission(ctx)) startMock(ctx, loc)
    }

    fun run(loc: SavedLocation) {
        if (!MockLocationService.isMockAppSelected(ctx)) {
            showSetup = true
            return
        }
        val need = mutableListOf<String>()
        if (!hasLocationPermission(ctx)) {
            need += Manifest.permission.ACCESS_FINE_LOCATION
            need += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need += Manifest.permission.POST_NOTIFICATIONS
        }
        if (need.isEmpty()) {
            startMock(ctx, loc)
        } else {
            pending = loc
            permLauncher.launch(need.toTypedArray())
        }
    }

    fun toggle(loc: SavedLocation) {
        if (activeId == loc.id) stopMock(ctx) else run(loc)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Anywhere") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; formOpen = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add location") }
            )
        }
    ) { pad ->
        if (items.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.LocationOn, contentDescription = null,
                        modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No locations yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap Add location to save a place with a name, latitude and longitude.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { loc ->
                    LocationCard(
                        loc = loc,
                        active = activeId == loc.id,
                        onToggle = { toggle(loc) },
                        onEdit = { editing = loc; formOpen = true },
                        onDelete = { deleting = loc }
                    )
                }
            }
        }
    }

    if (formOpen) {
        LocationDialog(
            initial = editing,
            onDismiss = { formOpen = false },
            onSave = { name, lat, lng ->
                val old = editing
                if (old == null) {
                    persist(items + SavedLocation(UUID.randomUUID().toString(), name, lat, lng))
                } else {
                    val updated = old.copy(name = name, lat = lat, lng = lng)
                    persist(items.map { if (it.id == old.id) updated else it })
                    if (activeId == old.id) startMock(ctx, updated) // live-update the running location
                }
                formOpen = false
            }
        )
    }

    deleting?.let { loc ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete location?") },
            text = { Text("\"${loc.name}\" will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    if (activeId == loc.id) stopMock(ctx)
                    persist(items.filter { it.id != loc.id })
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    if (showSetup) {
        AlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("Choose Anywhere as mock location app") },
            text = {
                Text(
                    "1. Turn on Developer options (Settings > About phone > tap Build number 7 times).\n\n" +
                        "2. Open Developer options > Select mock location app > Anywhere.\n\n" +
                        "Then come back and tap your location again."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSetup = false
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                    } catch (e: ActivityNotFoundException) {
                        ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }) { Text("Open Developer options") }
            },
            dismissButton = { TextButton(onClick = { showSetup = false }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationCard(
    loc: SavedLocation,
    active: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        colors = if (active) CardDefaults.cardColors(containerColor = scheme.primaryContainer)
        else CardDefaults.cardColors()
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (active) scheme.primary else scheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (active) Icons.Default.Close else Icons.Default.PlayArrow,
                    contentDescription = if (active) "Stop" else "Run",
                    tint = if (active) scheme.onPrimary else scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    loc.name, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    String.format(Locale.US, "%.6f, %.6f", loc.lat, loc.lng),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    if (active) "Running - tap to stop" else "Tap to run",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) scheme.primary else scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Edit") }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
    }
}

@Composable
fun LocationDialog(
    initial: SavedLocation?,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var lat by remember { mutableStateOf(initial?.lat?.toString() ?: "") }
    var lng by remember { mutableStateOf(initial?.lng?.toString() ?: "") }
    var submitted by remember { mutableStateOf(false) }

    val latV = lat.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lngV = lng.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val nameOk = name.isNotBlank()
    val keys = KeyboardOptions(keyboardType = KeyboardType.Text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add location" else "Edit location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name") }, singleLine = true,
                    isError = submitted && !nameOk, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lat,
                    onValueChange = { v ->
                        val parts = v.split(",")
                        if (parts.size == 2) { // pasted "lat, long"
                            lat = parts[0].trim()
                            lng = parts[1].trim()
                        } else {
                            lat = v
                        }
                    },
                    label = { Text("Latitude (-90 to 90)") }, singleLine = true,
                    isError = submitted && latV == null, keyboardOptions = keys,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lng, onValueChange = { lng = it },
                    label = { Text("Longitude (-180 to 180)") }, singleLine = true,
                    isError = submitted && lngV == null, keyboardOptions = keys,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Tip: paste \"lat, long\" into the Latitude box to fill both.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                submitted = true
                if (nameOk && latV != null && lngV != null) onSave(name.trim(), latV, lngV)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
