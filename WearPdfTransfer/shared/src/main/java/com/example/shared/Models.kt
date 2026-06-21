package com.example.shared

import java.io.Serializable

/**
 * Modelo de datos compartido para representar un archivo PDF.
 * Se usa tanto en la app móvil como en Wear OS.
 */
data class PdfFile(
    val id: String,
    val name: String,
    val size: Long,
    val dateReceived: Long,
    val localPath: String? = null, // Path en el dispositivo receptor
    val pageCount: Int = 0
) : Serializable {
    
    companion object {
        fun generateId(): String = System.currentTimeMillis().toString()
    }
    
    fun formatDate(): String {
        val sdf = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault())
        return sdf.format(java.util.Date(dateReceived))
    }
    
    fun formatSize(): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            else -> "${size / (1024 * 1024)} MB"
        }
    }
}

/**
 * Constantes para la comunicación vía Wearable Data Layer API.
 * Estas constantes deben ser idénticas en ambas aplicaciones.
 */
object WearConstants {
    // Capability para verificar que la app del reloj está instalada
    const val CAPABILITY_PDF_RECEIVER = "pdf_receiver_capability"
    
    // Path para mensajes de estado (handshake, confirmaciones)
    const val PATH_STATUS = "/status"
    const val PATH_TRANSFER_START = "/transfer_start"
    const val PATH_TRANSFER_COMPLETE = "/transfer_complete"
    const val PATH_TRANSFER_ERROR = "/transfer_error"
    
    // Prefijo para canales de archivos (Channel API)
    const val CHANNEL_FILE_PREFIX = "/pdf_file/"
    
    // Keys para DataMap
    const val KEY_PDF_ID = "pdf_id"
    const val KEY_PDF_NAME = "pdf_name"
    const val KEY_PDF_SIZE = "pdf_size"
    const val KEY_PDF_DATE = "pdf_date"
    const val KEY_PDF_PAGES = "pdf_pages"
    
    // Límite aproximado para DataMap (en bytes). 
    // Para archivos mayores, usar Channel API.
    const val DATAMAP_SIZE_LIMIT = 100 * 1024 // 100 KB
}

/**
 * Estados de conexión con el wearable
 */
enum class ConnectionStatus {
    CONNECTED,
    DISCONNECTED,
    CONNECTING,
    ERROR_NO_DEVICE,
    ERROR_APP_NOT_INSTALLED
}

/**
 * Estados de transferencia de archivos
 */
sealed class TransferState {
    object Idle : TransferState()
    object Connecting : TransferState()
    data class Transferring(val progress: Int, val fileName: String) : TransferState()
    data class Success(val pdfFile: PdfFile) : TransferState()
    data class Error(val message: String) : TransferState()
}
