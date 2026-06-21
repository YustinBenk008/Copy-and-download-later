package com.example.wearpdftransfer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.wear.compose.material.*
import androidx.wear.compose.material.icons.Icons
import androidx.wear.compose.material.icons.filled.Delete
import androidx.wear.compose.material.icons.filled.Description
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import java.io.File

class MainActivity : ComponentActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            WearAppTheme {
                val viewModel: WearViewModel = viewModel(
                    factory = WearViewModelFactory(application)
                )
                
                val navController = rememberNavController()
                
                // Verificar si hay un PDF para abrir directamente desde la notificación
                val pdfIdToOpen = intent.getStringExtra("open_pdf_id")
                var openedFromNotification by remember { mutableStateOf(false) }
                
                LaunchedEffect(pdfIdToOpen) {
                    if (pdfIdToOpen != null && !openedFromNotification) {
                        openedFromNotification = true
                        viewModel.openPdf(pdfIdToOpen)
                    }
                }
                
                // Observar navegación
                val navigationTarget by viewModel.navigationTarget.collectAsState()
                LaunchedEffect(navigationTarget) {
                    navigationTarget?.let { pdfId ->
                        navController.navigate("viewer/$pdfId")
                        viewModel.onNavigationComplete()
                    }
                }
                
                WearNavHost(
                    navController = navController,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
fun WearNavHost(
    navController: NavHostController,
    viewModel: WearViewModel
) {
    NavHost(
        navController = navController,
        startDestination = "list"
    ) {
        composable("list") {
            PdfListScreen(
                viewModel = viewModel,
                onPdfClick = { pdfId -> viewModel.openPdf(pdfId) },
                onRefresh = { viewModel.loadPdfs() }
            )
        }
        composable("viewer/{pdfId}") { backStackEntry ->
            val pdfId = backStackEntry.arguments?.getString("pdfId") ?: return@composable
            PdfViewerScreen(
                pdfId = pdfId,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

@OptIn(ExperimentalWearMaterialApi::class)
@Composable
fun PdfListScreen(
    viewModel: WearViewModel,
    onPdfClick: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val pdfList by viewModel.pdfList.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    
    val swipeRefreshState = rememberSwipeRefreshState(isRefreshing = isLoading)
    
    SwipeRefresh(
        state = swipeRefreshState,
        onRefresh = onRefresh
    ) {
        if (pdfList.isEmpty() && !isLoading) {
            // Estado vacío
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No hay PDFs recibidos",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.body1,
                    color = MaterialTheme.colors.onBackground.copy(alpha = 0.6f)
                )
            }
        } else {
            // Lista de PDFs
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    Text(
                        text = "PDFs Recibidos",
                        style = MaterialTheme.typography.title2,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                items(pdfList.size) { index ->
                    val pdf = pdfList[index]
                    PdfListItem(
                        pdf = pdf,
                        onClick = { onPdfClick(pdf.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalWearMaterialApi::class)
@Composable
fun PdfListItem(
    pdf: PdfFile,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = pdf.name,
                    style = MaterialTheme.typography.body2,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2
                )
            }
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = pdf.formatSize(),
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    text = "${pdf.pageCount} págs",
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
            }
            
            Text(
                text = pdf.formatDate(),
                style = MaterialTheme.typography.caption3,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun WearAppTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    androidx.wear.compose.material.MaterialTheme(
        colors = androidx.wear.compose.material.darkColors(
            primary = Color(0xFF81C995),
            background = Color(0xFF1A1A1A),
            surface = Color(0xFF2D2D2D),
            error = Color(0xFFCF6679),
            onPrimary = Color.Black,
            onSecondary = Color.Black,
            onBackground = Color.White,
            onSurface = Color.White,
            onError = Color.Black
        ),
        content = content
    )
}
