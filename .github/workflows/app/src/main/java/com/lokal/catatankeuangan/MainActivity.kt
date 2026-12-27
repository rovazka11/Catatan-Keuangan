package com.lokal.catatankeuangan

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

private val AppBlue = Color(0xFF2495D3)
private val AppBg = Color(0xFFF7F6F2)
private val UserBubble = Color(0xFFD8ECFC)
private val GreenSurplus = Color(0xFF2E7D32)
private val RedDeficit = Color(0xFFD32F2F)
private val YellowCam = Color(0xFFF6B93B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = FinanceDb(this)
        val initialMode = intent?.getStringExtra("mode") ?: "chat"

        setContent {
            MaterialTheme {
                FinanceApp(db = db, initialMode = initialMode)
            }
        }
    }
}

@Composable
fun FinanceApp(db: FinanceDb, initialMode: String = "chat") {
    var showSummary by remember { mutableStateOf(initialMode == "summary") }
    var autoOpenCamera by remember { mutableStateOf(initialMode == "camera") }
    var transactions by remember { mutableStateOf(db.getAllTransactions()) }
    var summary by remember { mutableStateOf(db.getMonthlySummary()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun refreshData() {
        transactions = db.getAllTransactions()
        summary = db.getMonthlySummary()
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            FinanceWidget().updateAll(appContext)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showSummary) {
        SummaryScreen(
            summary = summary,
            onBack = { showSummary = false }
        )
    } else {
        ChatScreen(
            transactions = transactions,
            summary = summary,
            autoOpenCamera = autoOpenCamera,
            onCameraOpened = { autoOpenCamera = false },
            onOpenSummary = { showSummary = true },
            onSend = { text ->
                when (text.trim().lowercase()) {
                    "/bulanini" -> showSummary = true
                    "/hapus" -> {
                        transactions.lastOrNull()?.let {
                            db.deleteTransaction(it.id)
                            refreshData()
                        }
                    }
                    else -> {
                        val items = FinanceParser.parseMultiple(text)
                        if (items.isNotEmpty()) {
                            items.forEach { parsed ->
                                db.insertTransaction(
                                    title = parsed.title,
                                    amount = parsed.amount,
                                    isIncome = parsed.isIncome,
                                    category = parsed.category
                                )
                            }
                            refreshData()
                        }
                    }
                }
            },
            onDelete = { id ->
                db.deleteTransaction(id)
                refreshData()
            }
        )
    }
}

@Composable
fun ChatScreen(
    transactions: List<TransactionItem>,
    summary: MonthlySummary,
    autoOpenCamera: Boolean,
    onCameraOpened: () -> Unit,
    onOpenSummary: () -> Unit,
    onSend: (String) -> Unit,
    onDelete: (Long) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val context = LocalContext.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
            pendingPhotoBitmap = null
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            pendingPhotoBitmap = bitmap
            pendingPhotoUri = null
        }
    }

    LaunchedEffect(autoOpenCamera) {
        if (autoOpenCamera) {
            onCameraOpened()
            showPhotoSourceDialog = true
        }
    }

    LaunchedEffect(transactions.size) {
        if (transactions.isNotEmpty()) {
            listState.animateScrollToItem(transactions.size - 1)
        }
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = { Text("Upload Foto Bon") },
            text = { Text("Pilih sumber foto bon yang ingin dilampirkan:") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = false
                        cameraLauncher.launch(null)
                    }
                ) {
                    Text("📷 Kamera")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = false
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Text("🖼️ Galeri / File")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // Header + Ringkasan Saldo
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppBlue)
                .padding(16.dp)
        ) {
            Text(
                text = "Catatan Keuangan",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Ketuk saldo di bawah untuk lihat Rekap & Grafik",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable { onOpenSummary() }
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Saldo", fontSize = 11.sp, color = Color.Gray)
                    Text(
                        FinanceParser.formatRupiah(summary.balance),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isSurplus) GreenSurplus else RedDeficit
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Masuk", fontSize = 11.sp, color = Color.Gray)
                    Text(
                        FinanceParser.formatRupiah(summary.totalIncome),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Keluar", fontSize = 11.sp, color = Color.Gray)
                    Text(
                        FinanceParser.formatRupiah(summary.totalExpense),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
        }

        // Daftar Chat Transaksi
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (transactions.isEmpty()) {
                 item {
                     Box(
                         modifier = Modifier
                             .fillMaxWidth()
                             .padding(top = 40.dp),
                         contentAlignment = Alignment.Center
                     ) {
                         Text(
                             text = "Belum ada catatan.\nCoba ketik: makan 15rb, parkir 2rb",
                             color = Color.Gray,
                             fontSize = 14.sp
                         )
                     }
                 }
             } else {