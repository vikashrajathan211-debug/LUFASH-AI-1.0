package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.backend.BackendHealthSnapshot
import com.example.data.backend.BackendModelAvailability
import com.example.data.backend.VideoGenerationApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NetworkTransportType(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Mobile Data"),
    ETHERNET("Ethernet"),
    OTHER("Online"),
    OFFLINE("Offline")
}

data class LiveConnectivityState(
    val deviceOnline: Boolean = false,
    val transport: NetworkTransportType = NetworkTransportType.OFFLINE,
    val backendConfigured: Boolean = false,
    val backendReachable: Boolean = false,
    val isChecking: Boolean = false,
    val availableModelIds: Set<String> = emptySet(),
    val providerStatuses: Map<String, Boolean> = emptyMap(),
    val modelDetails: Map<String, BackendModelAvailability> = emptyMap(),
    val statusMessage: String = "Checking connection...",
    val lastCheckedAtMillis: Long = 0L,
    val serverStatus: String = "SERVER OFFLINE"
) {
    val isServerOnline: Boolean
        get() = deviceOnline && backendConfigured && backendReachable &&
            (serverStatus.equals("ONLINE", ignoreCase = true) ||
                "lufash_1_0" in availableModelIds ||
                "lufash_server" in availableModelIds)

    fun isProviderReady(provider: String): Boolean =
        backendReachable && providerStatuses[provider] == true

    fun isModelAvailable(modelId: String): Boolean = when (modelId) {
        com.example.data.ai.VideoModelRegistry.ENGINE_MOBILE_ID -> false
        com.example.data.ai.VideoModelRegistry.ENGINE_SERVER_ID -> isServerOnline
        else -> deviceOnline && backendConfigured && backendReachable && modelId in availableModelIds
    }

    fun missingEnvKeysForModel(modelId: String): List<String> =
        modelDetails[modelId]?.missingEnvKeys.orEmpty()

    fun readinessBlockerForModel(modelId: String, modelDisplayName: String): String? {
        if (modelId == com.example.data.ai.VideoModelRegistry.ENGINE_MOBILE_ID) {
            return null // Handled honestly by local capability scanner in UI & engine
        }
        return when {
            !deviceOnline -> "SERVER OFFLINE — No internet connection. Connect via Wi-Fi or mobile data."
            !backendConfigured -> "SERVER OFFLINE — Configure your Lufash AI server URL in Settings."
            isChecking -> "Checking Lufash AI server connection..."
            !backendReachable -> "SERVER OFFLINE — Configured Lufash AI server is unreachable."
            !isServerOnline -> "SERVER OFFLINE — Lufash AI server is reachable, but its inference backend (GPU_SERVER_URL) is not connected."
            else -> null
        }
    }
}

/**
 * Real-time Android network monitor + live backend health & model verifier.
 * ConnectivityManager status alone is NEVER treated as proof that generation can run.
 */
class ConnectivityMonitor(
    context: Context,
    private val api: VideoGenerationApi = VideoGenerationApi()
) {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        LiveConnectivityState(
            backendConfigured = api.isBackendConfigured,
            statusMessage = if (api.isBackendConfigured) "Checking connection..." else "VIDEO_BACKEND_URL not set"
        )
    )
    val state: StateFlow<LiveConnectivityState> = _state.asStateFlow()

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateDeviceTransport()
            refreshBackendStatus()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            updateDeviceTransport()
        }

        override fun onLost(network: Network) {
            updateDeviceTransport()
            val stillOnline = _state.value.deviceOnline
            if (!stillOnline) {
                _state.update {
                    it.copy(
                        backendReachable = false,
                        statusMessage = "Internet disconnected. Prompt and references preserved."
                    )
                }
            }
        }
    }

    fun start() {
        updateDeviceTransport()
        if (!registered && cm != null) {
            runCatching {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm?.registerNetworkCallback(request, callback)
                registered = true
            }
        }
        refreshBackendStatus()
    }

    fun stop() {
        if (registered && cm != null) {
            runCatching { cm?.unregisterNetworkCallback(callback) }
            registered = false
        }
    }

    fun refreshBackendStatus() {
        updateDeviceTransport()
        val deviceOnline = _state.value.deviceOnline
        val configured = api.isBackendConfigured
        if (!deviceOnline) {
            _state.update {
                it.copy(
                    backendConfigured = configured,
                    backendReachable = false,
                    isChecking = false,
                    availableModelIds = emptySet(),
                    providerStatuses = emptyMap(),
                    statusMessage = "Device offline. Connect Wi-Fi or mobile data.",
                    lastCheckedAtMillis = System.currentTimeMillis()
                )
            }
            return
        }
        if (!configured) {
            _state.update {
                it.copy(
                    backendConfigured = false,
                    backendReachable = false,
                    isChecking = false,
                    availableModelIds = emptySet(),
                    providerStatuses = emptyMap(),
                    statusMessage = "Backend not configured (VIDEO_BACKEND_URL missing).",
                    lastCheckedAtMillis = System.currentTimeMillis()
                )
            }
            return
        }

        scope.launch {
            _state.update { it.copy(isChecking = true, backendConfigured = true) }
            val baseUrl = api.backendBaseUrl
            try {
                val health: BackendHealthSnapshot = api.fetchHealth(baseUrl)
                val models = runCatching { api.fetchModels(baseUrl) }.getOrDefault(emptyList())
                val modelMap = models.associateBy { it.id }
                val availableIds = if (models.isNotEmpty()) {
                    models.filter { it.available }.map { it.id }.toSet()
                } else {
                    health.availableModelIds.toSet()
                }
                val providerReady = health.providers.mapValues { it.value.configured }
                val online = health.ok && (
                    health.serverStatus.equals("ONLINE", ignoreCase = true) ||
                        availableIds.isNotEmpty()
                    )
                val msg = if (online) {
                    "ONLINE · LUFASH 1.0.0 — SERVER ready"
                } else {
                    "SERVER OFFLINE · Lufash inference server not connected"
                }
                _state.update {
                    it.copy(
                        deviceOnline = true,
                        backendConfigured = true,
                        backendReachable = health.ok,
                        isChecking = false,
                        availableModelIds = availableIds,
                        providerStatuses = providerReady,
                        modelDetails = modelMap,
                        statusMessage = msg,
                        serverStatus = if (online) "ONLINE" else "SERVER OFFLINE",
                        lastCheckedAtMillis = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        backendConfigured = true,
                        backendReachable = false,
                        isChecking = false,
                        availableModelIds = emptySet(),
                        providerStatuses = emptyMap(),
                        statusMessage = "SERVER OFFLINE · ${e.localizedMessage ?: "connection failed"}",
                        serverStatus = "SERVER OFFLINE",
                        lastCheckedAtMillis = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    private fun updateDeviceTransport() {
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val hasRawInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val online = hasInternet || hasRawInternet
        val transport = when {
            !online -> NetworkTransportType.OFFLINE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
            else -> NetworkTransportType.OTHER
        }
        _state.update { it.copy(deviceOnline = online, transport = transport) }
    }
}
