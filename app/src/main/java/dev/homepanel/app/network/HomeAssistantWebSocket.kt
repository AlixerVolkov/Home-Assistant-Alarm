package dev.homepanel.app.network

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

class HomeAssistantWebSocket(
    private val client: OkHttpClient
) {
    private val nextId = AtomicInteger(1)
    private val actionRequestIds = ConcurrentHashMap<Int, AlarmAction>()
    private val entityFriendlyNames = ConcurrentHashMap<String, String>()
    private val guestVoucherRequestIds = ConcurrentHashMap.newKeySet<Int>()
    private val guestVoucherDeleteRequestIds = ConcurrentHashMap.newKeySet<Int>()
    private val lightStates = ConcurrentHashMap<String, LightEntityState>()
    private val entityAreaIds = ConcurrentHashMap<String, String>()
    private val entityDeviceIds = ConcurrentHashMap<String, String>()
    private val deviceAreaIds = ConcurrentHashMap<String, String>()
    private val areaNames = ConcurrentHashMap<String, String>()

    private val _state = MutableStateFlow(HomeAssistantConnectionState())
    val state: StateFlow<HomeAssistantConnectionState> = _state.asStateFlow()

    private val _wakeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val wakeEvents: SharedFlow<Unit> = _wakeEvents.asSharedFlow()

    private val _entityEvents = MutableSharedFlow<HomeEntityEvent>(extraBufferCapacity = 64)
    val entityEvents: SharedFlow<HomeEntityEvent> = _entityEvents.asSharedFlow()

    private val _lightAreas = MutableStateFlow<List<LightAreaState>>(emptyList())
    val lightAreas: StateFlow<List<LightAreaState>> = _lightAreas.asStateFlow()

    private var webSocket: WebSocket? = null
    private var accessToken: String = ""
    private var alarmEntityId: String = ""
    private var wakeEntityIds: Set<String> = emptySet()
    private var monitoredEntityIds: Set<String> = emptySet()
    private var guestVoucherSensorEntityId: String? = null
    private var guestCreateButtonEntityId: String? = null
    private var guestDeleteButtonEntityId: String? = null
    private var getStatesRequestId: Int? = null
    private var areaRegistryRequestId: Int? = null
    private var deviceRegistryRequestId: Int? = null
    private var entityRegistryRequestId: Int? = null
    private var lastAlarmoArmAction: AlarmAction? = null
    private var lastAlarmoArmCode: String? = null

    fun connect(
        baseUrl: String,
        token: String,
        entityId: String,
        wakeEntityIds: Collection<String> = emptyList(),
        monitoredEntityIds: Collection<String> = emptyList(),
        guestVoucherSensorEntityId: String? = null,
        guestCreateButtonEntityId: String? = null,
        guestDeleteButtonEntityId: String? = null
    ) {
        disconnect()
        accessToken = token.trim()
        alarmEntityId = entityId.trim()
        this.wakeEntityIds = wakeEntityIds.map(String::trim).filter(String::isNotBlank).toSet()
        this.monitoredEntityIds = monitoredEntityIds.map(String::trim).filter(String::isNotBlank).toSet()
        this.guestVoucherSensorEntityId = guestVoucherSensorEntityId?.trim()?.takeIf { it.isNotBlank() }
        this.guestCreateButtonEntityId = guestCreateButtonEntityId?.trim()?.takeIf { it.isNotBlank() }
        this.guestDeleteButtonEntityId = guestDeleteButtonEntityId?.trim()?.takeIf { it.isNotBlank() }
        _state.value = HomeAssistantConnectionState(status = ConnectionStatus.CONNECTING)

        val request = Request.Builder()
            .url(HomeAssistantUrl.webSocketUrl(baseUrl))
            .build()

        webSocket = client.newWebSocket(request, listener)
    }

    fun disconnect() {
        val current = webSocket
        webSocket = null
        current?.close(1000, "Client disconnect")
        getStatesRequestId = null
        areaRegistryRequestId = null
        deviceRegistryRequestId = null
        entityRegistryRequestId = null
        actionRequestIds.clear()
        entityFriendlyNames.clear()
        lightStates.clear()
        entityAreaIds.clear()
        entityDeviceIds.clear()
        deviceAreaIds.clear()
        areaNames.clear()
        _lightAreas.value = emptyList()
        lastAlarmoArmAction = null
        lastAlarmoArmCode = null
        guestVoucherRequestIds.clear()
        guestVoucherDeleteRequestIds.clear()
        _state.value = HomeAssistantConnectionState(status = ConnectionStatus.DISCONNECTED)
    }

    fun performAction(action: AlarmAction, code: String?) {
        performActionInternal(action, code, forceBypass = false)
    }

    fun retryFailedAlarmoArm(forceBypass: Boolean) {
        val action = lastAlarmoArmAction ?: return
        performActionInternal(action, lastAlarmoArmCode, forceBypass = forceBypass, skipPreflight = true)
    }

    fun dismissAlarmBypassRequest() {
        _state.value = _state.value.copy(bypassRequest = null)
    }

    private fun performActionInternal(
        action: AlarmAction,
        code: String?,
        forceBypass: Boolean,
        skipPreflight: Boolean = false
    ) {
        val socket = authenticatedSocket() ?: return

        val alarm = _state.value.alarm
        if (alarm != null && !alarm.canPerform(action)) {
            _state.value = _state.value.copy(
                actionErrorMessage = "This action is not available from the current alarm state",
                bypassRequest = null
            )
            return
        }

        if (alarm?.requiresCode(action) == true && code.isNullOrBlank()) {
            _state.value = _state.value.copy(
                actionErrorMessage = "A PIN/code is required for this action",
                bypassRequest = null
            )
            return
        }

        val isAlarmoArm = alarm?.isAlarmo == true && action != AlarmAction.DISARM
        if (isAlarmoArm) {
            lastAlarmoArmAction = action
            lastAlarmoArmCode = code

            val readiness = _state.value.readyToArmModes[action.targetState]
            if (!forceBypass && !skipPreflight && readiness == false) {
                val knownSensors = alarm.openSensors.map { entityId ->
                    AlarmBypassSensor(
                        entityId = entityId,
                        friendlyName = entityFriendlyNames[entityId] ?: entityId
                    )
                }
                _state.value = _state.value.copy(
                    actionErrorMessage = null,
                    pendingAction = null,
                    bypassRequest = AlarmBypassRequest(
                        action = action,
                        sensors = knownSensors,
                        preflight = true
                    )
                )
                return
            }
        } else if (action == AlarmAction.DISARM) {
            lastAlarmoArmAction = null
            lastAlarmoArmCode = null
        }

        val requestId = nextId.getAndIncrement()
        actionRequestIds[requestId] = action

        val payload = if (isAlarmoArm) {
            buildAlarmoActionPayload(requestId, action, code, forceBypass)
        } else {
            JSONObject()
                .put("id", requestId)
                .put("type", "call_service")
                .put("domain", "alarm_control_panel")
                .put("service", action.service)
                .put("target", JSONObject().put("entity_id", alarmEntityId))
                .apply {
                    if (!code.isNullOrBlank()) {
                        put("service_data", JSONObject().put("code", code.trim()))
                    }
                }
        }

        _state.value = _state.value.copy(
            actionErrorMessage = null,
            pendingAction = action,
            bypassRequest = null
        )

        if (!socket.send(payload.toString())) {
            actionRequestIds.remove(requestId)
            _state.value = _state.value.copy(
                actionErrorMessage = "Could not send command",
                pendingAction = null
            )
        }
    }

    fun setLights(entityIds: Collection<String>, turnOn: Boolean) {
        val socket = authenticatedSocket() ?: return
        val ids = entityIds.map(String::trim).filter(String::isNotBlank).distinct()
        if (ids.isEmpty()) return
        val payload = JSONObject()
            .put("id", nextId.getAndIncrement())
            .put("type", "call_service")
            .put("domain", "light")
            .put("service", if (turnOn) "turn_on" else "turn_off")
            .put("target", JSONObject().put("entity_id", JSONArray(ids)))
        socket.send(payload.toString())
    }

    fun createGuestVoucher() {
        val socket = authenticatedSocket(guestAction = true) ?: return
        val createButton = guestCreateButtonEntityId
        if (createButton.isNullOrBlank()) {
            _state.value = _state.value.copy(guestErrorMessage = "No UniFi voucher create button is configured")
            return
        }

        val requestId = nextId.getAndIncrement()
        guestVoucherRequestIds += requestId
        val payload = JSONObject()
            .put("id", requestId)
            .put("type", "call_service")
            .put("domain", "button")
            .put("service", "press")
            .put("target", JSONObject().put("entity_id", createButton))

        _state.value = _state.value.copy(
            pendingGuestVoucher = true,
            guestErrorMessage = null
        )

        if (!socket.send(payload.toString())) {
            guestVoucherRequestIds.remove(requestId)
            _state.value = _state.value.copy(
                pendingGuestVoucher = false,
                guestErrorMessage = "Could not request a new guest voucher"
            )
        }
    }


    fun deleteGuestVoucher() {
        val socket = authenticatedSocket(guestAction = true) ?: return
        val deleteButton = guestDeleteButtonEntityId
        if (deleteButton.isNullOrBlank()) {
            _state.value = _state.value.copy(guestErrorMessage = "No UniFi voucher delete button is configured")
            return
        }

        val requestId = nextId.getAndIncrement()
        guestVoucherDeleteRequestIds += requestId
        val payload = JSONObject()
            .put("id", requestId)
            .put("type", "call_service")
            .put("domain", "button")
            .put("service", "press")
            .put("target", JSONObject().put("entity_id", deleteButton))

        _state.value = _state.value.copy(
            pendingGuestVoucherDelete = true,
            guestErrorMessage = null
        )

        if (!socket.send(payload.toString())) {
            guestVoucherDeleteRequestIds.remove(requestId)
            _state.value = _state.value.copy(
                pendingGuestVoucherDelete = false,
                guestErrorMessage = "Could not delete the guest voucher"
            )
        }
    }

    private fun authenticatedSocket(guestAction: Boolean = false): WebSocket? {
        val socket = webSocket
        if (socket == null) {
            if (guestAction) {
                _state.value = _state.value.copy(guestErrorMessage = "Not connected to Home Assistant")
            } else {
                _state.value = _state.value.copy(actionErrorMessage = "Not connected to Home Assistant")
            }
            return null
        }
        if (_state.value.status != ConnectionStatus.CONNECTED) {
            if (guestAction) {
                _state.value = _state.value.copy(guestErrorMessage = "Home Assistant is not authenticated")
            } else {
                _state.value = _state.value.copy(actionErrorMessage = "Home Assistant is not authenticated")
            }
            return null
        }
        return socket
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (this@HomeAssistantWebSocket.webSocket !== webSocket) return
            _state.value = _state.value.copy(status = ConnectionStatus.CONNECTING, errorMessage = null)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (this@HomeAssistantWebSocket.webSocket !== webSocket) return
            runCatching { handleMessage(webSocket, JSONObject(text)) }
                .onFailure { error ->
                    _state.value = _state.value.copy(
                        errorMessage = error.message ?: "Invalid message from Home Assistant",
                        pendingAction = null,
                        pendingGuestVoucher = false,
                        pendingGuestVoucherDelete = false
                    )
                }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            if (this@HomeAssistantWebSocket.webSocket !== webSocket) return
            webSocket.close(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (this@HomeAssistantWebSocket.webSocket !== webSocket) return
            this@HomeAssistantWebSocket.webSocket = null
            _state.value = _state.value.copy(
                status = ConnectionStatus.DISCONNECTED,
                pendingAction = null,
                pendingGuestVoucher = false,
                pendingGuestVoucherDelete = false
            )
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (this@HomeAssistantWebSocket.webSocket !== webSocket) return
            this@HomeAssistantWebSocket.webSocket = null
            _state.value = _state.value.copy(
                status = ConnectionStatus.ERROR,
                errorMessage = t.message ?: "WebSocket connection failed",
                pendingAction = null,
                pendingGuestVoucher = false,
                pendingGuestVoucherDelete = false
            )
        }
    }

    private fun handleMessage(socket: WebSocket, message: JSONObject) {
        when (message.optString("type")) {
            "auth_required" -> authenticate(socket)
            "auth_ok" -> onAuthenticated(socket)
            "auth_invalid" -> {
                _state.value = _state.value.copy(
                    status = ConnectionStatus.ERROR,
                    errorMessage = message.optString("message", "Invalid Home Assistant token"),
                    pendingAction = null,
                    pendingGuestVoucher = false,
                    pendingGuestVoucherDelete = false
                )
                this@HomeAssistantWebSocket.webSocket = null
                socket.close(1008, "Authentication failed")
            }
            "result" -> handleResult(message)
            "event" -> handleEvent(message)
        }
    }

    private fun authenticate(socket: WebSocket) {
        socket.send(
            JSONObject()
                .put("type", "auth")
                .put("access_token", accessToken)
                .toString()
        )
    }

    private fun onAuthenticated(socket: WebSocket) {
        _state.value = _state.value.copy(
            status = ConnectionStatus.CONNECTED,
            errorMessage = null,
            actionErrorMessage = _state.value.actionErrorMessage
                ?.takeUnless { it.equals("Not connected to Home Assistant", ignoreCase = true) ||
                    it.equals("Home Assistant is not authenticated", ignoreCase = true) },
            guestErrorMessage = _state.value.guestErrorMessage
                ?.takeUnless { it.equals("Not connected to Home Assistant", ignoreCase = true) ||
                    it.equals("Home Assistant is not authenticated", ignoreCase = true) }
        )

        val statesId = nextId.getAndIncrement()
        getStatesRequestId = statesId
        socket.send(JSONObject().put("id", statesId).put("type", "get_states").toString())

        val areasId = nextId.getAndIncrement()
        areaRegistryRequestId = areasId
        socket.send(JSONObject().put("id", areasId).put("type", "config/area_registry/list").toString())

        val devicesId = nextId.getAndIncrement()
        deviceRegistryRequestId = devicesId
        socket.send(JSONObject().put("id", devicesId).put("type", "config/device_registry/list").toString())

        val entitiesId = nextId.getAndIncrement()
        entityRegistryRequestId = entitiesId
        socket.send(JSONObject().put("id", entitiesId).put("type", "config/entity_registry/list").toString())

        socket.send(
            JSONObject()
                .put("id", nextId.getAndIncrement())
                .put("type", "subscribe_events")
                .put("event_type", "state_changed")
                .toString()
        )

        // Alarmo reports validation failures as events rather than WebSocket call_service errors.
        // Subscribing is harmless on systems where Alarmo is not installed.
        socket.send(
            JSONObject()
                .put("id", nextId.getAndIncrement())
                .put("type", "subscribe_events")
                .put("event_type", "alarmo_failed_to_arm")
                .toString()
        )

        // Alarmo publishes a per-mode readiness prediction before arming.
        socket.send(
            JSONObject()
                .put("id", nextId.getAndIncrement())
                .put("type", "subscribe_events")
                .put("event_type", "alarmo_ready_to_arm_modes_updated")
                .toString()
        )
    }

    private fun handleResult(message: JSONObject) {
        val requestId = message.optInt("id", -1)

        if (requestId == getStatesRequestId) {
            getStatesRequestId = null
            if (!message.optBoolean("success", false)) {
                _state.value = _state.value.copy(
                    errorMessage = extractError(message, "Could not read Home Assistant states")
                )
                return
            }

            val result = message.optJSONArray("result") ?: JSONArray()
            var alarmFound = false
            var guestState: GuestVoucherState? = null
            for (index in 0 until result.length()) {
                val item = result.optJSONObject(index) ?: continue
                val itemEntityId = item.optString("entity_id")
                val itemFriendlyName = item.optJSONObject("attributes")
                    ?.optString("friendly_name")
                    ?.takeIf { it.isNotBlank() }
                if (itemEntityId.isNotBlank() && !itemFriendlyName.isNullOrBlank()) {
                    entityFriendlyNames[itemEntityId] = itemFriendlyName
                }
                if (itemEntityId.startsWith("light.")) {
                    lightStates[itemEntityId] = LightEntityState(
                        entityId = itemEntityId,
                        friendlyName = itemFriendlyName ?: itemEntityId.substringAfter('.').replace('_', ' '),
                        isOn = item.optString("state").equals("on", ignoreCase = true)
                    )
                }
                when (itemEntityId) {
                    alarmEntityId -> {
                        alarmFound = true
                        _state.value = _state.value.copy(alarm = parseAlarmState(item))
                    }
                    guestVoucherSensorEntityId -> guestState = parseGuestVoucherState(item)
                }
            }
            _state.value = _state.value.copy(guestVoucher = guestState)
            rebuildLightAreas()
            if (!alarmFound) {
                _state.value = _state.value.copy(errorMessage = "Selected alarm entity was not found")
            }
            return
        }

        if (requestId == areaRegistryRequestId) {
            areaRegistryRequestId = null
            if (message.optBoolean("success", false)) {
                areaNames.clear()
                val result = message.optJSONArray("result") ?: JSONArray()
                for (index in 0 until result.length()) {
                    val item = result.optJSONObject(index) ?: continue
                    val areaId = item.optString("area_id")
                    val name = item.optString("name")
                    if (areaId.isNotBlank() && name.isNotBlank()) areaNames[areaId] = name
                }
                rebuildLightAreas()
            }
            return
        }

        if (requestId == deviceRegistryRequestId) {
            deviceRegistryRequestId = null
            if (message.optBoolean("success", false)) {
                deviceAreaIds.clear()
                val result = message.optJSONArray("result") ?: JSONArray()
                for (index in 0 until result.length()) {
                    val item = result.optJSONObject(index) ?: continue
                    val deviceId = item.optString("id")
                    val areaId = item.optString("area_id")
                    if (deviceId.isNotBlank() && areaId.isNotBlank() && areaId != "null") {
                        deviceAreaIds[deviceId] = areaId
                    }
                }
                rebuildLightAreas()
            }
            return
        }

        if (requestId == entityRegistryRequestId) {
            entityRegistryRequestId = null
            if (message.optBoolean("success", false)) {
                entityAreaIds.clear()
                entityDeviceIds.clear()
                val result = message.optJSONArray("result") ?: JSONArray()
                for (index in 0 until result.length()) {
                    val item = result.optJSONObject(index) ?: continue
                    val entityId = item.optString("entity_id")
                    if (!entityId.startsWith("light.")) continue
                    val areaId = item.optString("area_id")
                    val deviceId = item.optString("device_id")
                    if (areaId.isNotBlank() && areaId != "null") entityAreaIds[entityId] = areaId
                    if (deviceId.isNotBlank() && deviceId != "null") entityDeviceIds[entityId] = deviceId
                }
                rebuildLightAreas()
            }
            return
        }

        val action = actionRequestIds.remove(requestId)
        if (action != null) {
            if (message.optBoolean("success", false)) {
                _state.value = _state.value.copy(actionErrorMessage = null, pendingAction = null)
            } else {
                _state.value = _state.value.copy(
                    actionErrorMessage = extractError(message, "Alarm command failed"),
                    pendingAction = null
                )
            }
            return
        }

        if (guestVoucherRequestIds.remove(requestId)) {
            if (message.optBoolean("success", false)) {
                _state.value = _state.value.copy(
                    pendingGuestVoucher = false,
                    guestErrorMessage = null
                )
            } else {
                _state.value = _state.value.copy(
                    pendingGuestVoucher = false,
                    guestErrorMessage = extractError(message, "Guest voucher creation failed")
                )
            }
            return
        }

        if (guestVoucherDeleteRequestIds.remove(requestId)) {
            if (message.optBoolean("success", false)) {
                _state.value = _state.value.copy(
                    pendingGuestVoucherDelete = false,
                    guestErrorMessage = null
                )
            } else {
                _state.value = _state.value.copy(
                    pendingGuestVoucherDelete = false,
                    guestErrorMessage = extractError(message, "Guest voucher deletion failed")
                )
            }
        }
    }

    private fun handleEvent(message: JSONObject) {
        val event = message.optJSONObject("event") ?: return
        val eventType = event.optString("event_type")
        val data = event.optJSONObject("data") ?: return

        if (eventType == "alarmo_failed_to_arm") {
            handleAlarmoFailedToArm(data)
            return
        }

        if (eventType == "alarmo_ready_to_arm_modes_updated") {
            handleAlarmoReadyToArmModes(data)
            return
        }

        if (eventType != "state_changed") return

        val entityId = data.optString("entity_id")
        val newState = data.optJSONObject("new_state") ?: return
        val oldState = data.optJSONObject("old_state")
        val newValue = newState.optString("state")
        val oldValue = oldState?.optString("state")
        val attributes = newState.optJSONObject("attributes")
        val friendlyName = attributes?.optString("friendly_name")
            ?.takeIf { it.isNotBlank() }
            ?: entityId.substringAfter('.').replace('_', ' ')
        if (entityId.isNotBlank()) entityFriendlyNames[entityId] = friendlyName
        val deviceClass = attributes?.optString("device_class")
            ?.takeIf { it.isNotBlank() && it != "null" }
        if (entityId in monitoredEntityIds || shouldPublishEntityEvent(entityId, deviceClass)) {
            _entityEvents.tryEmit(HomeEntityEvent(entityId, friendlyName, newValue, deviceClass))
        }

        if (entityId in wakeEntityIds && isDetectionState(newValue)) {
            _wakeEvents.tryEmit(Unit)
        }

        if (entityId.startsWith("light.")) {
            lightStates[entityId] = LightEntityState(
                entityId = entityId,
                friendlyName = friendlyName,
                isOn = newValue.equals("on", ignoreCase = true)
            )
            rebuildLightAreas()
        }

        if (entityId == guestVoucherSensorEntityId) {
            _state.value = _state.value.copy(
                guestVoucher = parseGuestVoucherState(newState),
                pendingGuestVoucher = false,
                pendingGuestVoucherDelete = false,
                guestErrorMessage = null
            )
        }

        if (entityId != alarmEntityId) return

        val parsed = parseAlarmState(newState)
        val current = _state.value
        val actualStateChange = oldValue != null && oldValue != newValue
        val failedWithOpenSensors =
            parsed.isAlarmo &&
                parsed.openSensors.isNotEmpty() &&
                !actualStateChange &&
                current.pendingAction != null

        if (actualStateChange) {
            lastAlarmoArmAction = null
            lastAlarmoArmCode = null
        }

        _state.value = current.copy(
            alarm = parsed,
            actionErrorMessage = when {
                failedWithOpenSensors -> "Alarmo could not arm. Open sensors: ${parsed.openSensors.joinToString(", ")}"
                actualStateChange -> null
                else -> current.actionErrorMessage
            },
            pendingAction = when {
                failedWithOpenSensors -> null
                actualStateChange -> null
                else -> current.pendingAction
            }
        )

        if (parsed.state in WAKE_ALARM_STATES) {
            _wakeEvents.tryEmit(Unit)
        }
    }

    private fun rebuildLightAreas() {
        _lightAreas.value = lightStates.values
            .groupBy { light ->
                entityAreaIds[light.entityId]
                    ?: entityDeviceIds[light.entityId]?.let { deviceAreaIds[it] }
                    ?: ""
            }
            .map { (areaId, lights) ->
                LightAreaState(
                    areaId = areaId.ifBlank { "unassigned" },
                    friendlyName = if (areaId.isBlank()) "Other" else areaNames[areaId] ?: areaId,
                    lights = lights.sortedBy { it.friendlyName.lowercase() }
                )
            }
            .sortedWith(
                compareBy<LightAreaState> { it.areaId == "unassigned" }
                    .thenBy { it.friendlyName.lowercase() }
            )
    }

    private fun handleAlarmoReadyToArmModes(data: JSONObject) {
        val eventEntityId = data.optString("entity_id")
        if (eventEntityId.isNotBlank() && eventEntityId != alarmEntityId) return

        val updated = _state.value.readyToArmModes.toMutableMap()
        AlarmAction.values().filter { it != AlarmAction.DISARM }.forEach { action ->
            if (data.has(action.targetState)) {
                updated[action.targetState] = data.optBoolean(action.targetState)
            }
        }
        _state.value = _state.value.copy(readyToArmModes = updated)
    }

    private fun handleAlarmoFailedToArm(data: JSONObject) {
        val eventEntityId = data.optString("entity_id")
        if (eventEntityId.isNotBlank() && eventEntityId != alarmEntityId) return

        val reason = data.optString("reason")
        val sensors = data.optJSONArray("sensors")
            ?.let { array ->
                buildList {
                    for (i in 0 until array.length()) {
                        array.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            .orEmpty()

        val failedAction = lastAlarmoArmAction ?: alarmActionFromAlarmoCommand(data.optString("command"))
        val bypassSensors = sensors.map { entityId ->
            AlarmBypassSensor(
                entityId = entityId,
                friendlyName = entityFriendlyNames[entityId]
                    ?: entityId.substringAfter('.').replace('_', ' ')
            )
        }

        val message = when (reason) {
            "open_sensors" -> if (sensors.isNotEmpty()) {
                "Alarmo could not arm. Open sensors: ${sensors.joinToString(", ")}"
            } else {
                "Alarmo could not arm because one or more sensors are open"
            }
            "invalid_code" -> "Alarmo rejected the code"
            "not_allowed" -> "Alarmo does not allow this arming operation from the current state"
            else -> "Alarmo could not arm${reason.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"
        }

        _state.value = _state.value.copy(
            actionErrorMessage = message,
            pendingAction = null,
            bypassRequest = if (reason == "open_sensors" && failedAction != null && bypassSensors.isNotEmpty()) {
                AlarmBypassRequest(failedAction, bypassSensors)
            } else {
                null
            }
        )
    }

    private fun alarmActionFromAlarmoCommand(command: String): AlarmAction? = when (command) {
        "arm_home" -> AlarmAction.ARM_HOME
        "arm_away" -> AlarmAction.ARM_AWAY
        "arm_night" -> AlarmAction.ARM_NIGHT
        "arm_vacation" -> AlarmAction.ARM_VACATION
        "arm_custom_bypass", "arm_custom" -> AlarmAction.ARM_CUSTOM_BYPASS
        else -> null
    }

    private fun buildAlarmoActionPayload(
        requestId: Int,
        action: AlarmAction,
        code: String?,
        forceBypass: Boolean
    ): JSONObject {
        val serviceData = JSONObject()
            .put("entity_id", alarmEntityId)
            .put("context_id", requestId)

        serviceData.put("mode", action.alarmoMode ?: error("Missing Alarmo arm mode"))
        val service = "arm"

        if (!code.isNullOrBlank()) {
            serviceData.put("code", code.trim())
        }
        if (forceBypass) {
            serviceData.put("force", true)
        }

        return JSONObject()
            .put("id", requestId)
            .put("type", "call_service")
            .put("domain", "alarmo")
            .put("service", service)
            .put("service_data", serviceData)
    }

    private fun parseAlarmState(item: JSONObject): AlarmEntityState {
        val attributes = item.optJSONObject("attributes")
        val entityId = item.optString("entity_id", alarmEntityId)
        val friendlyName = attributes?.optString("friendly_name")
            ?.takeIf { it.isNotBlank() }
            ?: entityId.substringAfter('.').replace('_', ' ')

        val openSensors = attributes?.optJSONObject("open_sensors")
            ?.let { obj ->
                buildList {
                    val keys = obj.keys()
                    while (keys.hasNext()) add(keys.next())
                }
            }
            .orEmpty()

        val isAlarmo =
            entityId.substringAfter('.').contains("alarmo", ignoreCase = true) ||
                attributes?.has("arm_mode") == true ||
                attributes?.has("next_state") == true ||
                attributes?.has("bypassed_sensors") == true ||
                attributes?.has("last_triggered") == true

        return AlarmEntityState(
            entityId = entityId,
            friendlyName = friendlyName,
            state = item.optString("state", "unknown"),
            supportedFeatures = attributes?.optInt("supported_features", 0) ?: 0,
            codeArmRequired = attributes?.optBoolean("code_arm_required", true) ?: true,
            codeFormat = attributes?.optString("code_format")
                ?.takeIf { it.isNotBlank() && it != "null" },
            changedBy = attributes?.optString("changed_by")
                ?.takeIf { it.isNotBlank() && it != "null" },
            isAlarmo = isAlarmo,
            openSensors = openSensors
        )
    }

    private fun parseGuestVoucherState(item: JSONObject): GuestVoucherState {
        val attributes = item.optJSONObject("attributes")
        val value = item.optString("state", "")
        return GuestVoucherState(
            entityId = item.optString("entity_id", guestVoucherSensorEntityId.orEmpty()),
            code = value.takeUnless { it in INVALID_GUEST_STATES }.orEmpty(),
            wlanName = attributes?.optString("wlan_name")?.takeUseful(),
            duration = attributes?.opt("duration")?.toString()?.takeUseful(),
            status = attributes?.optString("status")?.takeUseful(),
            note = attributes?.optString("note")?.takeUseful()
        )
    }

    private fun String.takeUseful(): String? = takeIf { isNotBlank() && this != "null" && this != "unknown" }

    private fun extractError(message: JSONObject, fallback: String): String {
        return message.optJSONObject("error")
            ?.optString("message")
            ?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private fun isDetectionState(state: String): Boolean {
        return state.lowercase() in DETECTION_STATES
    }

    private fun shouldPublishEntityEvent(entityId: String, deviceClass: String?): Boolean {
        val domain = entityId.substringBefore('.')
        return when (domain) {
            "light", "person" -> true
            "binary_sensor" -> deviceClass in setOf("door", "window", "opening", "garage_door", "motion", "occupancy")
            else -> false
        }
    }

    companion object {
        private val DETECTION_STATES = setOf("on", "home", "detected", "occupied", "open", "true")
        private val WAKE_ALARM_STATES = setOf("triggered", "pending", "arming", "disarming")
        private val INVALID_GUEST_STATES = setOf("unknown", "unavailable", "none", "null")
    }
}
