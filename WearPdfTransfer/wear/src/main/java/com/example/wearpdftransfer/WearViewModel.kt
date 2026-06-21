package com.example.wearpdftransfer

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * ViewModel para la pantalla principal de Wear OS.
 * Maneja la lista de PDFs recibidos y navegación al visor.
 */
class WearViewModel(application: Application) : ViewModel() {
    
    private val pdfRepository = PdfRepository(application)
    
    // Lista de PDFs recibidos
    private val _pdfList = MutableStateFlow<List<PdfFile>>(emptyList())
    val pdfList: StateFlow<List<PdfFile>> = _pdfList.asStateFlow()
    
    // Estado de carga
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    // Navegación
    private val _navigationTarget = MutableStateFlow<String?>(null)
    val navigationTarget: StateFlow<String?> = _navigationTarget.asStateFlow()
    
    init {
        loadPdfs()
    }
    
    /**
     * Carga la lista de PDFs desde el almacenamiento interno.
     */
    fun loadPdfs() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val pdfs = pdfRepository.loadReceivedPdfs()
                _pdfList.value = pdfs.sortedByDescending { it.dateReceived }
            } catch (e: Exception) {
                // Manejar error silenciosamente
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    /**
     * Navega al visor de PDF con el ID especificado.
     */
    fun openPdf(pdfId: String) {
        _navigationTarget.value = pdfId
    }
    
    /**
     * Limpia el estado de navegación después de que se completó la navegación.
     */
    fun onNavigationComplete() {
        _navigationTarget.value = null
    }
    
    /**
     * Elimina un PDF del almacenamiento.
     */
    fun deletePdf(pdfId: String) {
        viewModelScope.launch {
            pdfRepository.deletePdf(pdfId)
            loadPdfs() // Recargar lista
        }
    }
}

/**
 * Repositorio para manejar el almacenamiento de PDFs en Wear OS.
 */
class PdfRepository(private val application: Application) {
    
    companion object {
        private const val PDFS_DIR = "received_pdfs"
    }
    
    /**
     * Carga todos los PDFs recibidos desde el almacenamiento interno.
     */
    suspend fun loadReceivedPdfs(): List<PdfFile> {
        return try {
            val filesDir = application.filesDir.resolve(PDFS_DIR)
            
            if (!filesDir.exists()) {
                return emptyList()
            }
            
            filesDir.listFiles { file -> file.extension == "pdf" }
                ?.map { file ->
                    PdfFile(
                        id = file.nameWithoutExtension.substringAfter('_'),
                        name = file.name.substringAfter('_'),
                        size = file.length(),
                        dateReceived = file.lastModified(),
                        localPath = file.absolutePath,
                        pageCount = getPdfPageCount(file)
                    )
                } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    /**
     * Obtiene el número de páginas de un PDF usando PdfRenderer.
     */
    private fun getPdfPageCount(file: File): Int {
        return try {
            val fd = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = android.graphics.pdf.PdfRenderer(fd)
            val pageCount = renderer.pageCount
            renderer.close()
            fd.close()
            pageCount
        } catch (e: Exception) {
            0
        }
    }
    
    /**
     * Elimina un PDF del almacenamiento.
     */
    suspend fun deletePdf(pdfId: String) {
        try {
            val filesDir = application.filesDir.resolve(PDFS_DIR)
            val fileToDelete = filesDir.listFiles { file -> 
                file.nameWithoutExtension.endsWith(pdfId) 
            }?.firstOrNull()
            
            fileToDelete?.delete()
        } catch (e: Exception) {
            // Ignorar errores de eliminación
        }
    }
    
    /**
     * Guarda un PDF recibido en el almacenamiento interno.
     */
    suspend fun savePdf(fileName: String, data: ByteArray): Result<String> {
        return try {
            val filesDir = application.filesDir.resolve(PDFS_DIR)
            filesDir.mkdirs()
            
            val file = filesDir.resolve("${System.currentTimeMillis()}_$fileName")
            file.writeBytes(data)
            
            Result.success(file.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Factory para el ViewModel
 */
class WearViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WearViewModel::class.java)) {
            return WearViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
