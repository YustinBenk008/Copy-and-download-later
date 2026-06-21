package com.example.wearpdftransfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.shared.*
import com.google.android.gms.wearable.ChannelEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Servicio que escucha eventos del Wearable Data Layer.
 * Se activa cuando un canal se abre para recibir un archivo PDF.
 */
class PdfReceiverService : WearableListenerService() {
    
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var fileTransferManager: FileTransferManager? = null
    
    companion object {
        private const val TAG = "PdfReceiverService"
        private const val NOTIFICATION_CHANNEL_ID = "pdf_received_channel"
        private const val NOTIFICATION_ID = 1001
    }
    
    override fun onCreate() {
        super.onCreate()
        fileTransferManager = FileTransferManager(this)
        createNotificationChannel()
    }
    
    /**
     * Se llama cuando se abre un canal desde el dispositivo móvil.
     * Aquí recibimos el archivo PDF y lo guardamos en almacenamiento interno.
     */
    override fun onChannelOpened(channelEvent: ChannelEvent) {
        super.onChannelOpened(channelEvent)
        
        Log.d(TAG, "Canal abierto: ${channelEvent.channelId}")
        
        // Verificar que el canal es para transferencia de PDF
        val path = channelEvent.channelUri?.path ?: return
        
        if (!path.startsWith(WearConstants.CHANNEL_FILE_PREFIX)) {
            Log.w(TAG, "Canal no reconocido: $path")
            return
        }
        
        // Extraer nombre del archivo del path del canal
        val fileName = path.removePrefix(WearConstants.CHANNEL_FILE_PREFIX)
        
        serviceScope.launch {
            try {
                // Guardar archivo con nombre único
                val internalFileName = "${System.currentTimeMillis()}_$fileName"
                
                val result = fileTransferManager?.receivePdfFile(
                    channelId = channelEvent.channelId,
                    filePath = internalFileName
                )
                
                if (result != null && result.isSuccess) {
                    val pdfFile = result.getOrNull()!!
                    Log.d(TAG, "PDF recibido y guardado: ${pdfFile.name}")
                    
                    // Mostrar notificación
                    showPdfReceivedNotification(pdfFile)
                    
                    // Actualizar UI (la actividad observará los cambios en el almacenamiento)
                } else {
                    Log.e(TAG, "Error al recibir PDF: ${result?.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Excepción al recibir PDF", e)
            }
        }
    }
    
    /**
     * Muestra una notificación cuando llega un nuevo PDF.
     */
    private fun showPdfReceivedNotification(pdfFile: PdfFile) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_pdf_id", pdfFile.id)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this,
            pdfFile.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle(getString(R.string.new_pdf_received))
            .setContentText("${pdfFile.name} (${pdfFile.formatSize()})")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
    
    /**
     * Crea el canal de notificación para Android O+.
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "PDFs Recibidos",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones cuando llega un nuevo PDF"
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
