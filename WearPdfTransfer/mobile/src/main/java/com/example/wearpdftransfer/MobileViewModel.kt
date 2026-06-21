package com.example.wearpdftransfer

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.net.Uri
import android.util.Log
import com.example.shared.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel principal para la pantalla de envío de PDFs al wearable.
 * Maneja la selección de archivos, verificación de conexión y transferencia.
 */
class MobileViewModel(application: Application) : ViewModel() {
    
    private val connectionManager = WearableConnectionManager(application)
    private var fileTransferManager: FileTransferManager? = null
    
    // Estado de la UI
    private val _uiState = MutableStateFlow(MobileUiState())
    val uiState: StateFlow<MobileUiState> = _uiState.asStateFlow()
    
    // Lista de PDFs enviados recientemente
    private val _recentPdfs = MutableStateFlow<List<PdfFile>>(emptyList())
    val recentPdfs: StateFlow<List<PdfFile>> = _recentPdfs.asStateFlow()
    
    init {
        // Observar cambios de conexión
        viewModelScope.launch {
            connectionManager.connectionStatus.collect { status ->
                _uiState.value = _uiState.value.copy(connectionStatus = status)
                
                // Inicializar FileTransferManager cuando esté conectado
                if (status == ConnectionStatus.CONNECTED) {
                    fileTransferManager = FileTransferManager(application)
                }
            }
        }
    }
    
    /**
     * Selecciona un archivo PDF usando Storage Access Framework
     */
    fun selectPdf(uri: Uri, fileName: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            
            try {
                // Obtener tamaño del archivo
                val fileSize = application.contentResolver.openInputStream(uri)?.available()?.toLong() ?: 0
                
                // Verificar si el archivo es demasiado grande (>10MB como límite práctico)
                if (fileSize > 10 * 1024 * 1024) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "Archivo demasiado grande (máx 10MB)"
                    )
                    return@launch
                }
                
                // Verificar conexión
                val nodeId = connectionManager.getConnectedNode()
                if (nodeId.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "No hay dispositivo wearable conectado"
                    )
                    return@launch
                }
                
                // Enviar archivo
                val transferManager = fileTransferManager ?: run {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = "Servicio de transferencia no disponible"
                    )
                    return@launch
                }
                
                val result = transferManager.sendPdfFile(
                    nodeId = nodeId.getOrNull()!!,
                    pdfUri = uri,
                    pdfName = fileName
                )
                
                if (result.isSuccess) {
                    val pdfFile = result.getOrNull()!!
                    // Agregar a lista de recientes
                    _recentPdfs.value = listOf(pdfFile) + _recentPdfs.value.take(9)
                    
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        successMessage = "PDF enviado exitosamente"
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Error en el envío"
                    )
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error seleccionando PDF", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Error desconocido"
                )
            }
        }
    }
    
    /**
     * Limpia el mensaje de éxito/error
     */
    fun clearMessage() {
        _uiState.value = _uiState.value.copy(
            successMessage = null,
            errorMessage = null
        )
    }
    
    companion object {
        private const val TAG = "MobileViewModel"
    }
}

/**
 * Estado de la UI para la app móvil
 */
data class MobileUiState(
    val isLoading: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    val currentProgress: Int = 0,
    val currentFileName: String? = null
)

/**
 * Factory para el ViewModel
 */
class MobileViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MobileViewModel::class.java)) {
            return MobileViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
