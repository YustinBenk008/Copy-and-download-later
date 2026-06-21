package com.example.wearpdftransfer

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.shared.ConnectionStatus
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    
    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            MaterialTheme {
                val viewModel: MobileViewModel = viewModel(
                    factory = MobileViewModelFactory(application)
                )
                
                // Verificar permisos para Android 13+
                val readMediaDocumentsPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    rememberPermissionState(Manifest.permission.READ_MEDIA_DOCUMENTS)
                } else {
                    null
                }
                
                // Launcher para seleccionar PDF
                val pdfPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    uri?.let { selectedUri ->
                        // Obtener nombre del archivo
                        val fileName = getFileNameFromUri(selectedUri) ?: "documento.pdf"
                        viewModel.selectPdf(selectedUri, fileName)
                    }
                }
                
                MainScreen(
                    uiState = viewModel.uiState.collectAsState().value,
                    recentPdfs = viewModel.recentPdfs.collectAsState().value,
                    onSelectPdfClick = {
                        // Solicitar permiso si es necesario
                        if (readMediaDocumentsPermissionState != null && 
                            !readMediaDocumentsPermissionState.status.isGranted) {
                            readMediaDocumentsPermissionState.launchPermissionRequest()
                        }
                        // Abrir selector de documentos
                        pdfPickerLauncher.launch(arrayOf("application/pdf"))
                    },
                    onClearMessage = { viewModel.clearMessage() }
                )
            }
        }
    }
    
    private fun getFileNameFromUri(uri: Uri): String? {
        return try {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val displayNameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (displayNameIndex >= 0) {
                        it.getString(displayNameIndex)
                    } else null
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: MobileUiState,
    recentPdfs: List<PdfFile>,
    onSelectPdfClick: () -> Unit,
    onClearMessage: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wear PDF Transfer") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Indicador de conexión
            ConnectionStatusCard(status = uiState.connectionStatus)
            
            // Botón para seleccionar PDF
            SelectPdfButton(
                onClick = onSelectPdfClick,
                enabled = uiState.connectionStatus == ConnectionStatus.CONNECTED && !uiState.isLoading
            )
            
            // Barra de progreso si está enviando
            if (uiState.isLoading) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = uiState.currentFileName ?: "Enviando...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            progress = 0.7f, // Progreso simulado, se actualizará con el estado real
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            
            // Mensajes de éxito/error
            uiState.successMessage?.let { message ->
                AlertDialog(
                    onDismissRequest = onClearMessage,
                    title = { Text("Éxito") },
                    text = { Text(message) },
                    confirmButton = {
                        TextButton(onClick = onClearMessage) {
                            Text("OK")
                        }
                    }
                )
            }
            
            uiState.errorMessage?.let { message ->
                AlertDialog(
                    onDismissRequest = onClearMessage,
                    title = { Text("Error") },
                    text = { Text(message) },
                    confirmButton = {
                        TextButton(onClick = onClearMessage) {
                            Text("Entendido")
                        }
                    }
                )
            }
            
            // Lista de PDFs recientes
            Text(
                text = "PDFs Recientes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            if (recentPdfs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No hay PDFs enviados recientemente",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                }
            } else {
                RecentPdfsList(pdfs = recentPdfs)
            }
        }
    }
}

@Composable
fun ConnectionStatusCard(status: ConnectionStatus) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (status) {
                ConnectionStatus.CONNECTED -> Color(0xFF4CAF50).copy(alpha = 0.2f)
                else -> Color(0xFFF44336).copy(alpha = 0.2f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (status) {
                    ConnectionStatus.CONNECTED -> Icons.Default.CheckCircle
                    else -> Icons.Default.Error
                },
                contentDescription = null,
                tint = when (status) {
                    ConnectionStatus.CONNECTED -> Color(0xFF4CAF50)
                    else -> Color(0xFFF44336)
                }
            )
            Text(
                text = when (status) {
                    ConnectionStatus.CONNECTED -> "Conectado al reloj"
                    ConnectionStatus.DISCONNECTED -> "Sin conexión al reloj"
                    ConnectionStatus.CONNECTING -> "Conectando..."
                    ConnectionStatus.ERROR_NO_DEVICE -> "No hay dispositivo emparejado"
                    ConnectionStatus.ERROR_APP_NOT_INSTALLED -> "App no instalada en el reloj"
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun SelectPdfButton(onClick: () -> Unit, enabled: Boolean) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(
            imageVector = Icons.Default.Upload,
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = "Seleccionar PDF",
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
fun RecentPdfsList(pdfs: List<PdfFile>) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(pdfs) { pdf ->
            PdfItemCard(pdf = pdf)
        }
    }
}

@Composable
fun PdfItemCard(pdf: PdfFile) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = pdf.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = pdf.formatSize(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    Text(
                        text = pdf.formatDate(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}
