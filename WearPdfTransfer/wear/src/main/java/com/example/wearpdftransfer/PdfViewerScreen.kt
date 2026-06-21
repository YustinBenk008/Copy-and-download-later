package com.example.wearpdftransfer

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Pantalla visor de PDF para Wear OS.
 * Renderiza páginas del PDF como Bitmap y permite navegación entre páginas.
 */
@OptIn(ExperimentalWearMaterialApi::class)
@Composable
fun PdfViewerScreen(
    pdfId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    
    // Estado del visor
    var pdfRenderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var currentPage by remember { mutableStateOf(0) }
    var totalPages by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    
    // Zoom y pan
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    
    // Cargar PDF al iniciar
    LaunchedEffect(pdfId) {
        try {
            withContext(Dispatchers.IO) {
                // Buscar el archivo PDF en el almacenamiento interno
                val filesDir = context.filesDir.resolve("received_pdfs")
                val pdfFile = filesDir.listFiles { file ->
                    file.nameWithoutExtension.endsWith(pdfId)
                }?.firstOrNull()
                
                if (pdfFile == null || !pdfFile.exists()) {
                    errorMessage = "Archivo no encontrado"
                    isLoading = false
                    return@withContext
                }
                
                // Abrir PDF con PdfRenderer
                val fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(fd)
                
                pdfRenderer = renderer
                totalPages = renderer.pageCount
                currentPage = 0
                
                // Renderizar primera página
                renderPage(renderer, 0)?.let { bitmap ->
                    currentBitmap = bitmap
                }
                
                isLoading = false
            }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Error al cargar PDF"
            isLoading = false
        }
    }
    
    // Liberar recursos al salir
    DisposableEffect(Unit) {
        onDispose {
            pdfRenderer?.close()
            currentBitmap?.recycle()
        }
    }
    
    // UI principal
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp)
                )
            }
            
            errorMessage != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Error",
                        style = MaterialTheme.typography.title3
                    )
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.body2,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colors.error
                    )
                    Button(
                        onClick = onBack,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text("Volver")
                    }
                }
            }
            
            currentBitmap != null && pdfRenderer != null -> {
                // Visor de PDF con gestos
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                // Actualizar escala (limitada entre 1x y 4x)
                                scale = (scale * zoom).coerceIn(1f, 4f)
                                
                                // Actualizar offset para pan
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(
                                        -currentBitmap!!.width * (scale - 1) / 2,
                                        currentBitmap!!.width * (scale - 1) / 2
                                    ),
                                    y = (offset.y + pan.y).coerceIn(
                                        -currentBitmap!!.height * (scale - 1) / 2,
                                        currentBitmap!!.height * (scale - 1) / 2
                                    )
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = currentBitmap!!.asImageBitmap(),
                        contentDescription = "Página ${currentPage + 1} de $totalPages",
                        modifier = Modifier
                            .size(200.dp) // Tamaño base para pantalla de reloj
                    )
                }
                
                // Controles de navegación
                NavigationControls(
                    currentPage = currentPage,
                    totalPages = totalPages,
                    onPreviousPage = {
                        if (currentPage > 0) {
                            currentPage--
                            pdfRenderer?.let { renderer ->
                                renderPage(renderer, currentPage)?.let { newBitmap ->
                                    currentBitmap?.recycle()
                                    currentBitmap = newBitmap
                                }
                            }
                        }
                    },
                    onNextPage = {
                        if (currentPage < totalPages - 1) {
                            currentPage++
                            pdfRenderer?.let { renderer ->
                                renderPage(renderer, currentPage)?.let { newBitmap ->
                                    currentBitmap?.recycle()
                                    currentBitmap = newBitmap
                                }
                            }
                        }
                    },
                    onClose = onBack
                )
            }
        }
    }
}

/**
 * Renderiza una página del PDF como Bitmap.
 */
private fun renderPage(renderer: PdfRenderer, pageIndex: Int): Bitmap? {
    return try {
        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return null
        
        val page = renderer.openPage(pageIndex)
        
        // Calcular tamaño del bitmap basado en la página
        val width = page.width
        val height = page.height
        
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        
        // Renderizar página en el bitmap
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()
        
        bitmap
    } catch (e: Exception) {
        null
    }
}

/**
 * Controles de navegación para el visor de PDF.
 */
@OptIn(ExperimentalWearMaterialApi::class)
@Composable
fun NavigationControls(
    currentPage: Int,
    totalPages: Int,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onClose: () -> Unit
) {
    // Barra inferior con controles
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .padding(bottom = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Indicador de página
            Text(
                text = "${currentPage + 1} / $totalPages",
                style = MaterialTheme.typography.caption2,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f)
            )
            
            // Botones de navegación
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Botón anterior
                Chip(
                    onClick = onPreviousPage,
                    enabled = currentPage > 0,
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.size(40.dp)
                ) {
                    Text("◀", style = MaterialTheme.typography.caption1)
                }
                
                // Botón cerrar
                Chip(
                    onClick = onClose,
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.size(40.dp)
                ) {
                    Text("✕", style = MaterialTheme.typography.caption1)
                }
                
                // Botón siguiente
                Chip(
                    onClick = onNextPage,
                    enabled = currentPage < totalPages - 1,
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.size(40.dp)
                ) {
                    Text("▶", style = MaterialTheme.typography.caption1)
                }
            }
        }
    }
}
