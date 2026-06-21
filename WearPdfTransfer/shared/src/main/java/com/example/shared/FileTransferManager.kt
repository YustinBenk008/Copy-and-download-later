package com.example.shared

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

/**
 * Manager para transferencia de archivos usando Wearable Channel API.
 * La Channel API es ideal para transferir archivos grandes (>100KB)
 * ya que no tiene las limitaciones de tamaño de DataMap.
 */
class FileTransferManager(private val context: Context) {
    
    private val channelClient = Wearable.getChannelClient(context)
    
    private val _transferState = MutableStateFlow<TransferState>(TransferState.Idle)
    val transferState: StateFlow<TransferState> = _transferState.asStateFlow()
    
    /**
     * Envía un archivo PDF al wearable usando Channel API.
     * 
     * @param nodeId ID del nodo destino (wearable)
     * @param pdfUri URI del archivo PDF a enviar
     * @param pdfName Nombre del archivo
     */
    suspend fun sendPdfFile(nodeId: String, pdfUri: Uri, pdfName: String): Result<PdfFile> {
        return withContext(Dispatchers.IO) {
            try {
                _transferState.value = TransferState.Connecting
                
                // Obtener InputStream del PDF
                val inputStream: InputStream? = context.contentResolver.openInputStream(pdfUri)
                if (inputStream == null) {
                    _transferState.value = TransferState.Error("No se pudo abrir el archivo PDF")
                    return@withContext Result.failure(Exception("No se pudo abrir el archivo"))
                }
                
                val fileSize = inputStream.available().toLong()
                
                // Crear canal para la transferencia
                val channel = channelClient.openConnection(nodeId, "${WearConstants.CHANNEL_FILE_PREFIX}$pdfName")
                    .await()
                
                _transferState.value = TransferState.Transferring(0, pdfName)
                
                // Obtener OutputStream del canal
                val outputStream: OutputStream = channelClient.getOutputStream(channel)
                    .await()
                
                // Transferir datos con seguimiento de progreso
                val buffer = ByteArray(8192)
                var bytesTransferred = 0L
                var bytesRead: Int
                
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    bytesTransferred += bytesRead
                    
                    // Actualizar progreso
                    val progress = ((bytesTransferred.toFloat() / fileSize) * 100).toInt().coerceIn(0, 100)
                    _transferState.value = TransferState.Transferring(progress, pdfName)
                }
                
                inputStream.close()
                outputStream.close()
                channelClient.closeChannel(channel).await()
                
                Log.d(TAG, "PDF transferido exitosamente: $pdfName ($bytesTransferred bytes)")
                
                val pdfFile = PdfFile(
                    id = PdfFile.generateId(),
                    name = pdfName,
                    size = bytesTransferred,
                    dateReceived = System.currentTimeMillis()
                )
                
                _transferState.value = TransferState.Success(pdfFile)
                Result.success(pdfFile)
                
            } catch (e: Exception) {
                Log.e(TAG, "Error en transferencia de PDF", e)
                _transferState.value = TransferState.Error(e.message ?: "Error desconocido")
                Result.failure(e)
            }
        }
    }
    
    /**
     * Recibe un archivo PDF desde un canal abierto.
     * Este método debe ser llamado desde el WearableListenerService cuando se abre un canal.
     * 
     * @param channelId ID del canal
     * @param filePath Ruta donde guardar el archivo en el wearable
     * @return Result con el PdfFile creado o error
     */
    suspend fun receivePdfFile(channelId: String, filePath: String): Result<PdfFile> {
        return withContext(Dispatchers.IO) {
            try {
                val channel = channelClient.getChannel(channelId).await()
                    ?: return@withContext Result.failure(Exception("Canal no encontrado"))
                
                val inputStream: InputStream = channelClient.getInputStream(channel).await()
                val outputStream = context.openFileOutput(filePath, Context.MODE_PRIVATE)
                
                val buffer = ByteArray(8192)
                var bytesRead: Int
                var totalBytes = 0L
                
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    totalBytes += bytesRead
                }
                
                inputStream.close()
                outputStream.close()
                
                // Extraer nombre del archivo del path
                val fileName = filePath.substringAfterLast('/')
                
                val pdfFile = PdfFile(
                    id = PdfFile.generateId(),
                    name = fileName,
                    size = totalBytes,
                    dateReceived = System.currentTimeMillis(),
                    localPath = filePath
                )
                
                Log.d(TAG, "PDF recibido exitosamente: $fileName ($totalBytes bytes)")
                Result.success(pdfFile)
                
            } catch (e: Exception) {
                Log.e(TAG, "Error recibiendo PDF", e)
                Result.failure(e)
            }
        }
    }
    
    companion object {
        private const val TAG = "FileTransferManager"
    }
}

// Función de extensión para await en ChannelClient operations
suspend fun com.google.android.gms.wearable.ChannelClient.OpenChannelResult.await(): com.google.android.gms.wearable.Channel {
    return com.google.android.gms.tasks.Tasks.await(this).channel
}

suspend fun com.google.android.gms.wearable.ChannelClient.GetChannelResult.await(): com.google.android.gms.wearable.Channel? {
    return com.google.android.gms.tasks.Tasks.await(this).channel
}

suspend fun com.google.android.gms.wearable.ChannelClient.getOutputStreamResult.await(): java.io.OutputStream {
    return com.google.android.gms.tasks.Tasks.await(this).outputStream
}

suspend fun com.google.android.gms.wearable.ChannelClient.getInputStreamResult.await(): java.io.InputStream {
    return com.google.android.gms.tasks.Tasks.await(this).inputStream
}
