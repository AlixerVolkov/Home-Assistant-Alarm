package dev.homepanel.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.homepanel.app.DoorbellCameraUiState
import dev.homepanel.app.GuestWifiUiState
import dev.homepanel.app.HouseSummaryUiState
import dev.homepanel.app.R
import dev.homepanel.app.WeatherUiState
import dev.homepanel.app.data.PanelEvent
import dev.homepanel.app.data.PanelSettings
import dev.homepanel.app.network.AlarmAction
import dev.homepanel.app.network.AlarmBypassRequest
import dev.homepanel.app.network.AlarmEntityState
import dev.homepanel.app.network.AlarmFeatures
import dev.homepanel.app.network.ConnectionStatus
import dev.homepanel.app.network.DailyForecast
import dev.homepanel.app.network.HomeAssistantConnectionState
import dev.homepanel.app.network.GuestVoucherState
import dev.homepanel.app.network.HomeZoneLocation
import dev.homepanel.app.network.LightAreaState
import dev.homepanel.app.network.PersonLocation
import dev.homepanel.app.network.WeatherWarning
import dev.homepanel.app.network.groupPeopleByZone
import dev.homepanel.app.network.isHomeAssistantPerson
import dev.homepanel.app.network.personZoneName
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun AlarmScreen(
    settings: PanelSettings,
    connectionState: HomeAssistantConnectionState,
    weatherState: WeatherUiState,
    guestWifiState: GuestWifiUiState,
    houseSummaryState: HouseSummaryUiState,
    lightAreas: List<LightAreaState>,
    doorbellCameraState: DoorbellCameraUiState,
    history: List<PanelEvent>,
    onAction: (AlarmAction, String?) -> Unit,
    onRetryAlarmoArm: () -> Unit,
    onBypassOpenSensors: () -> Unit,
    onDismissBypass: () -> Unit,
    onCreateGuestVoucher: () -> Unit,
    onDeleteGuestVoucher: () -> Unit,
    onRefreshGuestQr: () -> Unit,
    onReconnect: () -> Unit,
    onRefreshWeather: () -> Unit,
    onRefreshHouse: () -> Unit,
    onSetLights: (Collection<String>, Boolean) -> Unit,
    onDismissDoorbellCamera: () -> Unit,
    onShowDoorbellCamera: () -> Unit,
    onClearHistory: () -> Unit,
    onSettings: () -> Unit
) {
    val alarm = connectionState.alarm
    var pinAction by remember { mutableStateOf<AlarmAction?>(null) }
    var showGuestWifi by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showPeopleMap by remember { mutableStateOf(false) }
    var showLights by remember { mutableStateOf(false) }
    var showWeatherAlert by remember { mutableStateOf(false) }

    val weatherWarnings = houseSummaryState.summary?.weatherWarnings.orEmpty()
    val activeWeatherWarnings = weatherWarnings.filter { it.active }
    val activeWeatherWarningKey = activeWeatherWarnings.joinToString("|") { warning ->
        "${warning.entityId}:${warning.level ?: warning.severity.orEmpty()}:${warning.startsAt.orEmpty()}:${warning.expiresAt.orEmpty()}"
    }

    LaunchedEffect(activeWeatherWarningKey) {
        if (activeWeatherWarningKey.isNotBlank()) showWeatherAlert = true
    }

    LaunchedEffect(showGuestWifi) {
        if (showGuestWifi) onRefreshGuestQr()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxWidth < 720.dp || maxHeight < 520.dp
        val outerPadding = if (maxWidth < 480.dp) 10.dp else 16.dp

        if (compact) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(outerPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardHeader(
                    alarm = alarm,
                    fallbackName = settings.alarmEntityId,
                    connectionState = connectionState,
                    weatherState = weatherState,
                    compact = true,
                    onReconnect = onReconnect,
                    onRefreshWeather = onRefreshWeather,
                    onHistory = { showHistory = true },
                    onSettings = onSettings
                )
                ErrorBlock(connectionState)
                ContextStatusBanner(alarm)
                WeatherWarningsBanner(houseSummaryState.summary?.weatherWarnings.orEmpty())
                AlarmStateCard(alarm = alarm, modifier = Modifier.fillMaxWidth())
                AlarmActionsPanel(
                    alarm = alarm,
                    connectionState = connectionState,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                    onActionRequested = { action ->
                        if (alarm?.requiresCode(action) == true) pinAction = action else onAction(action, null)
                    }
                )
                HouseSummaryCard(
                    state = houseSummaryState,
                    lightAreas = lightAreas,
                    onRefresh = onRefreshHouse,
                    showCamera = !settings.doorbellCameraEntityId.isNullOrBlank(),
                    onShowMap = { showPeopleMap = true },
                    onShowLights = { showLights = true },
                    onShowCamera = onShowDoorbellCamera
                )
                if (!settings.guestVoucherSensorEntityId.isNullOrBlank()) {
                    GuestWifiEntryCard(
                        voucher = connectionState.guestVoucher,
                        pending = connectionState.pendingGuestVoucher,
                        deleting = connectionState.pendingGuestVoucherDelete,
                        onClick = { showGuestWifi = true }
                    )
                }
                ForecastStrip(weatherState, onRefreshWeather)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = outerPadding, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DashboardHeader(
                    alarm = alarm,
                    fallbackName = settings.alarmEntityId,
                    connectionState = connectionState,
                    weatherState = weatherState,
                    compact = false,
                    onReconnect = onReconnect,
                    onRefreshWeather = onRefreshWeather,
                    onHistory = { showHistory = true },
                    onSettings = onSettings
                )
                ErrorBlock(connectionState)
                ContextStatusBanner(alarm)
                WeatherWarningsBanner(houseSummaryState.summary?.weatherWarnings.orEmpty())

                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1.5f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(0.8f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AlarmStateCard(alarm = alarm, modifier = Modifier.weight(0.9f).fillMaxHeight())
                            AlarmActionsPanel(
                                alarm = alarm,
                                connectionState = connectionState,
                                compact = false,
                                modifier = Modifier.weight(1.1f).fillMaxHeight(),
                                onActionRequested = { action ->
                                    if (alarm?.requiresCode(action) == true) pinAction = action else onAction(action, null)
                                }
                            )
                        }
                        Column(modifier = Modifier.weight(1.2f).verticalScroll(rememberScrollState())) {
                            HouseSummaryCard(
                                state = houseSummaryState,
                                lightAreas = lightAreas,
                                onRefresh = onRefreshHouse,
                                showCamera = !settings.doorbellCameraEntityId.isNullOrBlank(),
                                onShowMap = { showPeopleMap = true },
                                onShowLights = { showLights = true },
                                onShowCamera = onShowDoorbellCamera
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(0.85f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ForecastStrip(weatherState, onRefreshWeather)
                        if (!settings.guestVoucherSensorEntityId.isNullOrBlank()) {
                            GuestWifiEntryCard(
                                voucher = connectionState.guestVoucher,
                                pending = connectionState.pendingGuestVoucher,
                                deleting = connectionState.pendingGuestVoucherDelete,
                                onClick = { showGuestWifi = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGuestWifi) {
        GuestWifiDialog(
            voucher = connectionState.guestVoucher,
            guestWifiState = guestWifiState,
            pending = connectionState.pendingGuestVoucher,
            deleting = connectionState.pendingGuestVoucherDelete,
            errorMessage = connectionState.guestErrorMessage,
            qrEntityId = settings.guestQrImageEntityId,
            canDelete = !settings.guestDeleteButtonEntityId.isNullOrBlank(),
            onCreate = onCreateGuestVoucher,
            onDelete = onDeleteGuestVoucher,
            onRefreshQr = onRefreshGuestQr,
            onDismiss = { showGuestWifi = false }
        )
    }

    if (showHistory) {
        HistoryDialog(
            events = history,
            onClear = onClearHistory,
            onDismiss = { showHistory = false }
        )
    }

    if (showPeopleMap) {
        PersonsMapDialog(
            persons = houseSummaryState.summary?.persons.orEmpty(),
            zones = houseSummaryState.summary?.zones.orEmpty(),
            onDismiss = { showPeopleMap = false }
        )
    }

    if (showLights) {
        LightsDialog(
            areas = lightAreas,
            onSetLights = onSetLights,
            onDismiss = { showLights = false }
        )
    }

    if (showWeatherAlert && activeWeatherWarnings.isNotEmpty()) {
        WeatherWarningDialog(
            warnings = weatherWarnings,
            onDismiss = { showWeatherAlert = false }
        )
    }

    if (doorbellCameraState.visible) {
        DoorbellCameraDialog(
            state = doorbellCameraState,
            onDismiss = onDismissDoorbellCamera
        )
    }

    connectionState.bypassRequest?.let { request ->
        AlarmBypassDialog(
            request = request,
            onRetry = onRetryAlarmoArm,
            onBypass = onBypassOpenSensors,
            onDismiss = onDismissBypass
        )
    }

    pinAction?.let { action ->
        PinDialog(
            action = action,
            numeric = alarm?.codeFormat == "number",
            onDismiss = { pinAction = null },
            onConfirm = { code ->
                pinAction = null
                onAction(action, code)
            }
        )
    }
}

@Composable
private fun AlarmBypassDialog(
    request: AlarmBypassRequest,
    onRetry: () -> Unit,
    onBypass: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (request.preflight) R.string.alarm_preflight_title else R.string.alarm_bypass_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(
                        if (request.preflight) R.string.alarm_preflight_message else R.string.alarm_bypass_message,
                        alarmActionLabel(request.action)
                    )
                )
                if (request.preflight && request.sensors.isEmpty()) {
                    Text(
                        stringResource(R.string.alarm_preflight_no_sensor_names),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                request.sensors.forEach { sensor ->
                    Column {
                        Text(
                            text = "• ${sensor.friendlyName}",
                            fontWeight = FontWeight.SemiBold
                        )
                        if (sensor.friendlyName != sensor.entityId) {
                            Text(
                                text = sensor.entityId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.alarm_bypass_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onBypass) {
                Text(stringResource(R.string.alarm_bypass_confirm))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRetry) {
                    Text(
                        stringResource(
                            if (request.preflight) R.string.alarm_preflight_try_normal else R.string.alarm_bypass_retry
                        )
                    )
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

@Composable
private fun ErrorBlock(connectionState: HomeAssistantConnectionState) {
    val error = when (connectionState.status) {
        ConnectionStatus.CONNECTED -> connectionState.actionErrorMessage
        ConnectionStatus.CONNECTING -> null
        ConnectionStatus.DISCONNECTED, ConnectionStatus.ERROR ->
            connectionState.errorMessage ?: connectionState.actionErrorMessage
    }
    if (!error.isNullOrBlank()) ErrorBanner(error)
}

@Composable
private fun ContextStatusBanner(alarm: AlarmEntityState?) {
    val state = alarm?.state ?: return
    if (state !in setOf("triggered", "pending", "arming", "disarming")) return
    val critical = state == "triggered"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (critical) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (critical) "🚨" else "⏳", style = MaterialTheme.typography.headlineMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(alarmStateLabel(state), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (critical) stringResource(R.string.context_alarm_triggered) else stringResource(R.string.context_alarm_transition),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun WeatherWarningsBanner(warnings: List<WeatherWarning>) {
    val active = warnings.filter { it.active }
    val upcoming = warnings.filter { it.upcoming && !it.active }
    if (active.isEmpty() && upcoming.isEmpty()) return

    val hasActive = active.isNotEmpty()
    val containerColor = if (hasActive) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(if (hasActive) "🚨" else "⚠️", style = MaterialTheme.typography.titleMedium)
            Text(
                buildString {
                    append(if (hasActive) "Alertas meteorológicas" else "Próximas alertas")
                    append(" · ")
                    if (active.isNotEmpty()) {
                        append("${active.size} activa")
                        if (active.size != 1) append("s")
                    }
                    if (active.isNotEmpty() && upcoming.isNotEmpty()) append(" · ")
                    if (upcoming.isNotEmpty()) {
                        append("${upcoming.size} próxima")
                        if (upcoming.size != 1) append("s")
                    }
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WeatherWarningCompactRow(warning: WeatherWarning) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    warning.title ?: warning.friendlyName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                warning.level?.let { level ->
                    Text("Nivel $level", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                } ?: warning.severity?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            warningTimeRange(warning)?.let { range ->
                Text("🕒 $range", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WeatherWarningDialog(
    warnings: List<WeatherWarning>,
    onDismiss: () -> Unit
) {
    val active = warnings.filter { it.active }
    val upcoming = warnings.filter { it.upcoming && !it.active }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.82f),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚠️", style = MaterialTheme.typography.displaySmall)
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Alertas meteorológicas · Ekeren", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            buildString {
                                append("${active.size} activa${if (active.size == 1) "" else "s"}")
                                if (upcoming.isNotEmpty()) append(" · ${upcoming.size} próxima${if (upcoming.size == 1) "" else "s"}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (active.isNotEmpty()) {
                        WeatherWarningSectionTitle("🚨 Alertas activas")
                        active.forEach { WeatherWarningDetailCard(it, true) }
                    }
                    if (upcoming.isNotEmpty()) {
                        WeatherWarningSectionTitle("⚠️ Próximas alertas")
                        upcoming.forEach { WeatherWarningDetailCard(it, false) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherWarningSectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun WeatherWarningDetailCard(warning: WeatherWarning, active: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    warning.title ?: warning.friendlyName,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                warning.level?.let { Text("Nivel $it", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            }
            warningTimeRange(warning)?.let {
                Text("🕒 $it", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            warning.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun warningTimeRange(warning: WeatherWarning): String? {
    val start = warning.startsAt?.let(::formatWarningTime)
    val end = warning.expiresAt?.let(::formatWarningTime)
    return when {
        start != null && end != null -> "$start → $end"
        start != null -> "Desde $start"
        end != null -> "Hasta $end"
        else -> null
    }
}

private fun formatWarningTime(value: String): String {
    val trimmed = value.trim()
    if (trimmed.isBlank()) return value
    return runCatching {
        Instant.parse(trimmed).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
    }.getOrElse {
        runCatching {
            LocalDateTime.parse(trimmed).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
        }.getOrDefault(trimmed)
    }
}

@Composable
private fun HouseSummaryCard(
    state: HouseSummaryUiState,
    lightAreas: List<LightAreaState>,
    onRefresh: () -> Unit,
    showCamera: Boolean,
    onShowMap: () -> Unit,
    onShowLights: () -> Unit,
    onShowCamera: () -> Unit
) {
    val summary = state.summary
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.house_status), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("At-a-glance status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(onClick = onRefresh) { Text("↻", style = MaterialTheme.typography.titleLarge) }
            }

            if (summary == null) {
                Text(state.errorMessage ?: stringResource(R.string.house_status_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeMetricTile("🚪", summary.openDoors.toString(), "Doors open", summary.openDoors > 0, Modifier.weight(1f))
                    HomeMetricTile("🪟", summary.openWindows.toString(), "Windows", summary.openWindows > 0, Modifier.weight(1f))
                    HomeMetricTile("💡", summary.lightsOn.toString(), "Lights on", summary.lightsOn > 0, Modifier.weight(1f))
                }

                val peopleByZone = summary.groupPeopleByZone()
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (peopleByZone.isEmpty()) {
                            Text("No people available", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            peopleByZone.forEach { group ->
                                Text(
                                    group.displayText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        summary.temperatureC?.let { temperature ->
                            Text(
                                "${String.format(Locale.getDefault(), "%.1f", temperature)}°C",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (summary.openEntityNames.isNotEmpty()) {
                    Text(
                        stringResource(R.string.house_open_entities, summary.openEntityNames.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lightAreas.isNotEmpty()) {
                        FilledTonalButton(onClick = onShowLights, modifier = Modifier.weight(1f)) { Text("💡  Lights") }
                    }
                    if (summary.persons.any(::isHomeAssistantPerson)) {
                        FilledTonalButton(onClick = onShowMap, modifier = Modifier.weight(1f)) { Text("📍  Map") }
                    }
                    if (showCamera) {
                        FilledTonalButton(onClick = onShowCamera, modifier = Modifier.weight(1f)) { Text("📷  Camera") }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMetricTile(
    icon: String,
    value: String,
    label: String,
    attention: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = if (attention) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(icon, style = MaterialTheme.typography.titleLarge)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
private fun LightsDialog(
    areas: List<LightAreaState>,
    onSetLights: (Collection<String>, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var expandedArea by remember { mutableStateOf<String?>(areas.firstOrNull()?.areaId) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.88f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💡 Lights by area", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    areas.forEach { area ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        expandedArea = if (expandedArea == area.areaId) null else area.areaId
                                    }) {
                                        Text("${if (expandedArea == area.areaId) "▾" else "▸"} ${area.friendlyName} · ${area.lightsOn}/${area.lights.size}")
                                    }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = { onSetLights(area.lights.map { it.entityId }, true) }) { Text("On") }
                                    TextButton(onClick = { onSetLights(area.lights.map { it.entityId }, false) }) { Text("Off") }
                                }
                                if (expandedArea == area.areaId) {
                                    area.lights.forEach { light ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${if (light.isOn) "●" else "○"} ${light.friendlyName}",
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { onSetLights(listOf(light.entityId), !light.isOn) }) {
                                                Text(if (light.isOn) "Turn off" else "Turn on")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun PersonsMapDialog(
    persons: List<PersonLocation>,
    zones: List<HomeZoneLocation>,
    onDismiss: () -> Unit
) {
    val peopleOnly = persons.filter(::isHomeAssistantPerson)
    val located = peopleOnly.filter { it.latitude != null && it.longitude != null }
    var useOsmMap by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📍 ${stringResource(R.string.people_map_title)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (useOsmMap) {
                        FilledTonalButton(onClick = { useOsmMap = true }) {
                            Text(stringResource(R.string.people_map_osm))
                        }
                        OutlinedButton(onClick = { useOsmMap = false }) {
                            Text(stringResource(R.string.people_map_offline))
                        }
                    } else {
                        OutlinedButton(onClick = { useOsmMap = true }) {
                            Text(stringResource(R.string.people_map_osm))
                        }
                        FilledTonalButton(onClick = { useOsmMap = false }) {
                            Text(stringResource(R.string.people_map_offline))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    stringResource(if (useOsmMap) R.string.people_map_osm_hint else R.string.people_map_offline_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (located.isEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📍", style = MaterialTheme.typography.displayMedium)
                            Text(stringResource(R.string.people_map_no_coordinates), textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    if (useOsmMap) {
                        Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            OsmPeopleMap(
                                persons = located,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            OsmPeopleMap(
                                persons = located,
                                modifier = Modifier.fillMaxSize(),
                                allowNetwork = false
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    peopleOnly.forEach { person ->
                        val accuracy = person.gpsAccuracyMeters?.roundToInt()?.let { " · ±${it}m" }.orEmpty()
                        Text(
                            "● ${person.friendlyName} — ${personZoneName(person, zones)}$accuracy",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DoorbellCameraDialog(
    state: DoorbellCameraUiState,
    onDismiss: () -> Unit
) {
    val bitmap = remember(state.imageBytes) {
        state.imageBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.92f),
            color = MaterialTheme.colorScheme.background,
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔔", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.friendlyName ?: "Doorbell camera",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Someone is at the door",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        bitmap != null -> Image(
                            bitmap = bitmap,
                            contentDescription = state.friendlyName ?: "Doorbell camera",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        !state.errorMessage.isNullOrBlank() -> Text(
                            state.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                        else -> CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDialog(events: List<PanelEvent>, onClear: () -> Unit, onDismiss: () -> Unit) {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🕘 ${stringResource(R.string.history_title)}") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (events.isEmpty()) {
                    Text(stringResource(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    events.forEach { event ->
                        val time = Instant.ofEpochMilli(event.timestampEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .toLocalTime()
                            .format(formatter)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                            Text(historyIcon(event.kind), style = MaterialTheme.typography.titleMedium)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(event.message, style = MaterialTheme.typography.bodyMedium)
                                Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            if (events.isNotEmpty()) TextButton(onClick = onClear) { Text(stringResource(R.string.history_clear)) }
        }
    )
}

private fun historyIcon(kind: String): String = when (kind) {
    "alarm" -> "🛡️"
    "guest" -> "📶"
    "connection" -> "🔗"
    "update" -> "⬆️"
    "weather" -> "⚠️"
    else -> "•"
}

@Composable
private fun DashboardHeader(
    alarm: AlarmEntityState?,
    fallbackName: String,
    connectionState: HomeAssistantConnectionState,
    weatherState: WeatherUiState,
    compact: Boolean,
    onReconnect: () -> Unit,
    onRefreshWeather: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit
) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = alarm?.friendlyName ?: fallbackName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    ConnectionChip(connectionState.status, onReconnect)
                }
                ClockBlock(weatherState = weatherState)
                IconButton(onClick = onHistory) {
                    Text("🕘", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onSettings) {
                    Text("⚙️", style = MaterialTheme.typography.headlineSmall)
                }
            }
            CurrentWeatherBlock(
                weatherState = weatherState,
                modifier = Modifier.fillMaxWidth(),
                onRefresh = onRefreshWeather
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(modifier = Modifier.weight(1.1f)) {
                Text(
                    text = alarm?.friendlyName ?: fallbackName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                ConnectionChip(connectionState.status, onReconnect)
            }
            ClockBlock(weatherState = weatherState, modifier = Modifier.weight(0.85f))
            CurrentWeatherBlock(
                weatherState = weatherState,
                modifier = Modifier.weight(1.25f),
                onRefresh = onRefreshWeather
            )
            IconButton(onClick = onHistory) {
                Text("🕘", style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = onSettings) {
                Text("⚙️", style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

@Composable
private fun ConnectionChip(status: ConnectionStatus, onReconnect: () -> Unit) {
    val connected = status == ConnectionStatus.CONNECTED
    Surface(
        onClick = { if (!connected && status != ConnectionStatus.CONNECTING) onReconnect() },
        shape = MaterialTheme.shapes.extraLarge,
        color = if (connected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(if (connected) "●" else "○")
            Text(connectionStatusLabel(status), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun GuestWifiEntryCard(
    voucher: GuestVoucherState?,
    pending: Boolean,
    deleting: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("📶", style = MaterialTheme.typography.headlineMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.guest_wifi_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val detail = when {
                    deleting -> stringResource(R.string.guest_wifi_deleting)
                    pending -> stringResource(R.string.guest_wifi_creating)
                    !voucher?.wlanName.isNullOrBlank() -> voucher?.wlanName.orEmpty()
                    !voucher?.code.isNullOrBlank() -> stringResource(R.string.guest_wifi_voucher_ready)
                    else -> stringResource(R.string.guest_wifi_tap)
                }
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
private fun GuestWifiDialog(
    voucher: GuestVoucherState?,
    guestWifiState: GuestWifiUiState,
    pending: Boolean,
    deleting: Boolean,
    errorMessage: String?,
    qrEntityId: String?,
    canDelete: Boolean,
    onCreate: () -> Unit,
    onDelete: () -> Unit,
    onRefreshQr: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val qrBitmap = remember(guestWifiState.qrImageBytes) {
        guestWifiState.qrImageBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val busy = pending || deleting
    val voucherCode = voucher?.code.orEmpty()
    val shareText = buildString {
        append(voucher?.wlanName?.takeIf { it.isNotBlank() } ?: "Guest Wi-Fi")
        if (voucherCode.isNotBlank()) append("\nVoucher: $voucherCode")
        voucher?.duration?.takeIf { it.isNotBlank() }?.let { append("\nDuration: $it") }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !busy)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("📶", style = MaterialTheme.typography.headlineLarge)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.visitor_mode_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(voucher?.wlanName ?: stringResource(R.string.guest_wifi_title), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.close)) }
                }

                if (voucherCode.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(stringResource(R.string.guest_wifi_code), style = MaterialTheme.typography.titleMedium)
                            Text(voucherCode, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Guest Wi-Fi voucher", voucherCode))
                                }) { Text(stringResource(R.string.copy_code)) }
                                OutlinedButton(onClick = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_voucher)))
                                }) { Text(stringResource(R.string.share_voucher)) }
                            }
                        }
                    }
                } else {
                    Text(stringResource(R.string.guest_wifi_no_voucher), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }

                when {
                    guestWifiState.isLoadingQr -> CircularProgressIndicator(modifier = Modifier.size(52.dp))
                    qrBitmap != null -> Image(
                        bitmap = qrBitmap,
                        contentDescription = stringResource(R.string.guest_wifi_qr),
                        modifier = Modifier.sizeIn(minWidth = 220.dp, minHeight = 220.dp, maxWidth = 460.dp, maxHeight = 460.dp)
                    )
                    else -> {
                        Text(
                            guestWifiState.errorMessage ?: stringResource(R.string.guest_wifi_qr_unavailable),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!qrEntityId.isNullOrBlank()) {
                            Text(
                                stringResource(R.string.guest_wifi_enable_qr_entity, qrEntityId),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onRefreshQr) { Text(stringResource(R.string.retry)) }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    voucher?.duration?.let { Text(stringResource(R.string.guest_wifi_duration, it)) }
                    voucher?.status?.let { Text(stringResource(R.string.guest_wifi_status, it)) }
                }
                if (!errorMessage.isNullOrBlank()) Text(errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDelete && voucherCode.isNotBlank()) {
                        OutlinedButton(onClick = { confirmDelete = true }, enabled = !busy) {
                            Text(if (deleting) stringResource(R.string.guest_wifi_deleting) else stringResource(R.string.guest_wifi_delete))
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Button(onClick = onCreate, enabled = !busy) {
                        Text(if (pending) stringResource(R.string.guest_wifi_creating) else stringResource(R.string.guest_wifi_create))
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.guest_wifi_delete_confirm_title)) },
            text = { Text(stringResource(R.string.guest_wifi_delete_confirm_message, voucherCode)) },
            confirmButton = {
                Button(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.guest_wifi_delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun ClockBlock(weatherState: WeatherUiState, modifier: Modifier = Modifier) {
    val zoneId = remember(weatherState.forecast?.timezoneId) {
        runCatching { ZoneId.of(weatherState.forecast?.timezoneId ?: ZoneId.systemDefault().id) }
            .getOrDefault(ZoneId.systemDefault())
    }
    var now by remember(zoneId) { mutableStateOf(LocalDateTime.now(zoneId)) }

    LaunchedEffect(zoneId) {
        while (true) {
            now = LocalDateTime.now(zoneId)
            delay(1_000L)
        }
    }

    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFormatter = remember(Locale.getDefault()) {
        DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = now.format(timeFormatter),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = now.format(dateFormatter),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CurrentWeatherBlock(
    weatherState: WeatherUiState,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit
) {
    val forecast = weatherState.forecast
    val current = forecast?.current

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                current == null && weatherState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.weather_loading))
                }
                current != null -> {
                    Text(weatherEmoji(current.weatherCode), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = forecast?.locationLabel.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                        Text(
                            text = "${current.temperatureC.roundToInt()}°C · ${weatherDescription(current.weatherCode)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(
                                R.string.weather_feels_wind,
                                current.apparentTemperatureC.roundToInt(),
                                current.windSpeedKmh.roundToInt()
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = forecast?.sourceLabel.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onRefresh) { Text("↻") }
                }
                else -> {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.weather_unavailable), style = MaterialTheme.typography.labelLarge)
                        Text(
                            weatherState.errorMessage ?: stringResource(R.string.weather_unavailable),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = onRefresh) { Text("↻") }
                }
            }
        }
    }
}

@Composable
private fun AlarmStateCard(alarm: AlarmEntityState?, modifier: Modifier = Modifier) {
    val state = alarm?.state
    val triggered = state == "triggered"
    val armed = state?.startsWith("armed_") == true
    val container = when {
        triggered -> MaterialTheme.colorScheme.errorContainer
        armed -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }

    Card(modifier = modifier.heightIn(min = 170.dp), colors = CardDefaults.cardColors(containerColor = container)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)) {
                Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    Text(stateIcon(state), style = MaterialTheme.typography.displayMedium)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text("SECURITY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                Text(alarmStateLabel(state), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        triggered -> "Immediate attention required"
                        armed -> "Home protection is active"
                        state == "disarmed" -> "Alarm is currently disarmed"
                        else -> "Waiting for Home Assistant"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                alarm?.changedBy?.let { changedBy ->
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.changed_by, changedBy), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
@Composable
private fun AlarmActionsPanel(
    alarm: AlarmEntityState?,
    connectionState: HomeAssistantConnectionState,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onActionRequested: (AlarmAction) -> Unit
) {
    val armed = alarm?.state?.startsWith("armed_") == true
    val actions = if (armed) {
        listOf(AlarmAction.DISARM)
    } else {
        buildList {
            if (alarm?.supports(AlarmFeatures.ARM_AWAY) == true) add(AlarmAction.ARM_AWAY)
            if (alarm?.supports(AlarmFeatures.ARM_NIGHT) == true) add(AlarmAction.ARM_NIGHT)
        }
    }

    val globallyEnabled = connectionState.status == ConnectionStatus.CONNECTED &&
        alarm != null && connectionState.pendingAction == null

    BoxWithConstraints(modifier = modifier) {
        val columns = if (compact) 2 else 1
        val rows = actions.chunked(columns)

        Column(modifier = if (compact) Modifier else Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            connectionState.pendingAction?.let { pending ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.sending_action, alarmActionLabel(pending)))
                }
            }

            rows.forEach { rowActions ->
                Row(
                    modifier = if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowActions.forEach { action ->
                        val active = alarm?.state == action.targetState
                        val enabled = globallyEnabled && alarm?.canPerform(action) == true
                        AlarmActionButton(
                            action = action,
                            active = active,
                            enabled = enabled,
                            readiness = if (action == AlarmAction.DISARM) null else connectionState.readyToArmModes[action.targetState],
                            modifier = Modifier
                                .weight(1f)
                                .then(if (compact) Modifier.height(88.dp) else Modifier.fillMaxHeight()),
                            onClick = { onActionRequested(action) }
                        )
                    }
                    repeat(columns - rowActions.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun AlarmActionButton(
    action: AlarmAction,
    active: Boolean,
    enabled: Boolean,
    readiness: Boolean? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = if (active) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }

    Card(
        modifier = modifier,
        colors = colors,
        enabled = enabled || active,
        onClick = { if (enabled) onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(alarmActionIcon(action), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(5.dp))
            Text(
                text = alarmActionLabel(action),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (active) {
                Text(stringResource(R.string.current_mode), style = MaterialTheme.typography.labelSmall)
            } else if (readiness != null) {
                Text(
                    stringResource(if (readiness) R.string.alarm_ready else R.string.alarm_not_ready),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (readiness) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ForecastStrip(weatherState: WeatherUiState, onRefresh: () -> Unit) {
    val forecast = weatherState.forecast
    val daily = forecast?.daily.orEmpty()
    val current = forecast?.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.forecast_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    forecast?.sourceLabel?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onRefresh) { Text("↻", style = MaterialTheme.typography.titleMedium) }
            }

            if (current != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeatherMetricChip("🌡", "${current.temperatureC.roundToInt()}°C")
                    WeatherMetricChip("💨", "${current.windSpeedKmh.roundToInt()} km/h")
                    current.humidityPercent?.let { WeatherMetricChip("💧", "$it%") }
                    current.pressureHpa?.let { WeatherMetricChip("◉", "${it.roundToInt()} hPa") }
                    current.uvIndex?.let { WeatherMetricChip("☀", "UV ${String.format(Locale.getDefault(), "%.1f", it)}") }
                }
            }

            if (daily.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = weatherState.errorMessage ?: stringResource(R.string.weather_loading),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    daily.forEach { day ->
                        ForecastDay(day = day, modifier = Modifier.width(146.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherMetricChip(icon: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large
    ) {
        Text(
            "$icon $value",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun ForecastDay(day: DailyForecast, modifier: Modifier = Modifier) {
    val parsedDate = remember(day.date) { runCatching { LocalDate.parse(day.date) }.getOrNull() }
    val formatter = remember(Locale.getDefault()) { DateTimeFormatter.ofPattern("EEE", Locale.getDefault()) }
    val dayLabel = parsedDate?.format(formatter)?.replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase(Locale.getDefault()) else char.toString()
    } ?: day.date
    val isToday = parsedDate == LocalDate.now()

    Card(
        modifier = modifier.heightIn(min = 156.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                if (isToday) stringResource(R.string.today) else dayLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(weatherEmoji(day.weatherCode), style = MaterialTheme.typography.headlineSmall)
            Text(
                weatherDescription(day.weatherCode),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${day.maximumC.roundToInt()}° / ${day.minimumC.roundToInt()}°",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("💧 ${day.precipitationProbability}%", style = MaterialTheme.typography.labelSmall)
                day.precipitationMm?.let {
                    Text("${String.format(Locale.getDefault(), "%.1f", it)} mm", style = MaterialTheme.typography.labelSmall)
                }
            }
            LinearProgressIndicator(
                progress = { day.precipitationProbability.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            day.windSpeedKmh?.let {
                Text("💨 ${it.roundToInt()} km/h", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("⚠️", style = MaterialTheme.typography.titleLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PinDialog(
    action: AlarmAction,
    numeric: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var code by remember(action) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.enter_pin_for, alarmActionLabel(action))) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (numeric) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (code.isEmpty()) "••••" else "•".repeat(code.length),
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    NumericKeypad(code = code, onCodeChange = { code = it })
                } else {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.take(32) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.pin)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(code) }, enabled = code.isNotBlank()) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun NumericKeypad(code: String, onCodeChange: (String) -> Unit) {
    val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("C", "0", "⌫")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    FilledTonalButton(
                        onClick = {
                            when (key) {
                                "C" -> onCodeChange("")
                                "⌫" -> onCodeChange(code.dropLast(1))
                                else -> if (code.length < 12) onCodeChange(code + key)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(key, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

private fun stateIcon(state: String?): String = when (state) {
    "disarmed" -> "🔓"
    "triggered" -> "🚨"
    "arming", "disarming", "pending" -> "⏳"
    else -> "🔒"
}

private fun alarmActionIcon(action: AlarmAction): String = when (action) {
    AlarmAction.DISARM -> "🔓"
    AlarmAction.ARM_HOME -> "🏠"
    AlarmAction.ARM_AWAY -> "🚶"
    AlarmAction.ARM_NIGHT -> "🌙"
    AlarmAction.ARM_VACATION -> "✈️"
    AlarmAction.ARM_CUSTOM_BYPASS -> "🛠️"
}

@Composable
private fun alarmActionLabel(action: AlarmAction): String = when (action) {
    AlarmAction.DISARM -> stringResource(R.string.disarm)
    AlarmAction.ARM_HOME -> stringResource(R.string.arm_home)
    AlarmAction.ARM_AWAY -> stringResource(R.string.arm_away)
    AlarmAction.ARM_NIGHT -> stringResource(R.string.arm_night)
    AlarmAction.ARM_VACATION -> stringResource(R.string.arm_vacation)
    AlarmAction.ARM_CUSTOM_BYPASS -> stringResource(R.string.arm_custom)
}

@Composable
private fun connectionStatusLabel(status: ConnectionStatus): String = when (status) {
    ConnectionStatus.CONNECTING -> stringResource(R.string.status_connecting)
    ConnectionStatus.CONNECTED -> stringResource(R.string.status_connected)
    ConnectionStatus.DISCONNECTED -> stringResource(R.string.status_disconnected)
    ConnectionStatus.ERROR -> stringResource(R.string.status_error)
}

@Composable
private fun alarmStateLabel(state: String?): String = when (state) {
    "disarmed" -> stringResource(R.string.state_disarmed)
    "armed_home" -> stringResource(R.string.state_armed_home)
    "armed_away" -> stringResource(R.string.state_armed_away)
    "armed_night" -> stringResource(R.string.state_armed_night)
    "armed_vacation" -> stringResource(R.string.state_armed_vacation)
    "armed_custom_bypass" -> stringResource(R.string.state_armed_custom)
    "pending" -> stringResource(R.string.state_pending)
    "arming" -> stringResource(R.string.state_arming)
    "disarming" -> stringResource(R.string.state_disarming)
    "triggered" -> stringResource(R.string.state_triggered)
    else -> stringResource(R.string.state_unknown)
}

@Composable
private fun weatherDescription(code: Int): String = when (code) {
    0 -> stringResource(R.string.weather_clear)
    1, 2 -> stringResource(R.string.weather_partly_cloudy)
    3, 45, 48 -> stringResource(R.string.weather_cloudy)
    in 51..67, in 80..82 -> stringResource(R.string.weather_rain)
    in 71..77, in 85..86 -> stringResource(R.string.weather_snow)
    in 95..99 -> stringResource(R.string.weather_storm)
    else -> stringResource(R.string.weather_cloudy)
}

private fun weatherEmoji(code: Int): String = when (code) {
    0 -> "☀️"
    1, 2 -> "🌤️"
    3, 45, 48 -> "☁️"
    in 51..67, in 80..82 -> "🌧️"
    in 71..77, in 85..86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "🌥️"
}
