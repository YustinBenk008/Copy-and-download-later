package com.example.shared

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Utilidad para verificar la conexión con dispositivos Wear OS.
 * Usa la Capability API para detectar si la app del reloj está instalada y conectada.
 */
class WearableConnectionManager(private val context: Context) {
    
    private val capabilityClient = Wearable.getCapabilityClient(context)
    
    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()
    
    private var lastKnownNodeId: String? = null
    
    init {
        checkCapability()
        setupCapabilityListener()
    }
    
    /**
     * Verifica si hay un dispositivo wearable conectado con la app instalada.
     */
    fun checkCapability(): ConnectionStatus {
        try {
            // Ejecutar en coroutine cuando se use realmente
            // Aquí hacemos una versión simplificada síncrona para el init
            // En producción, usar coroutines correctamente
            return _connectionStatus.value
        } catch (e: Exception) {
            Log.e(TAG, "Error checking capability", e)
            _connectionStatus.value = ConnectionStatus.ERROR_NO_DEVICE
            return ConnectionStatus.ERROR_NO_DEVICE
        }
    }
    
    /**
     * Obtiene el ID del nodo conectado de forma asíncrona.
     * Debe llamarse desde una coroutine.
     */
    suspend fun getConnectedNode(): Result<String> {
        return try {
            val capabilityInfo: CapabilityInfo = capabilityClient
                .getCapability(WearConstants.CAPABILITY_PDF_RECEIVER, CapabilityClient.FILTER_REACHABLE)
                .await()
            
            val nodeId = capabilityInfo.nodes.firstOrNull()?.id
            if (nodeId != null) {
                lastKnownNodeId = nodeId
                _connectionStatus.value = ConnectionStatus.CONNECTED
                Result.success(nodeId)
            } else {
                _connectionStatus.value = ConnectionStatus.ERROR_NO_DEVICE
                Result.failure(Exception("No wearable device connected"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting connected node", e)
            _connectionStatus.value = ConnectionStatus.ERROR_NO_DEVICE
            Result.failure(e)
        }
    }
    
    /**
     * Configura el listener para cambios en la capacidad/disponibilidad del wearable.
     */
    private fun setupCapabilityListener() {
        capabilityClient.addListener { capabilityInfo ->
            if (capabilityInfo.nodes.isNotEmpty()) {
                lastKnownNodeId = capabilityInfo.nodes.first().id
                _connectionStatus.value = ConnectionStatus.CONNECTED
                Log.d(TAG, "Wearable connected: ${lastKnownNodeId}")
            } else {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                lastKnownNodeId = null
                Log.d(TAG, "Wearable disconnected")
            }
        }
    }
    
    /**
     * Obtiene el último ID de nodo conocido (si existe).
     */
    fun getLastKnownNodeId(): String? = lastKnownNodeId
    
    companion object {
        private const val TAG = "WearableConnManager"
    }
}
