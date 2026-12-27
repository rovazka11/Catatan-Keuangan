package com.lokal.catatankeuangan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
            onSend = { text, imagePath ->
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
                            items.forEachIndexed { index, parsed ->
                                db.insertTransaction(
                                    title = parsed.title,
                                    amount = parsed.amount,
                                    isIncome = parsed.isIncome,
                                    category = parsed.category,
                                    imagePath = if (index == 0) imagePath else null
                                )
                            }
                            refreshData()
                        } else {
                            Toast.makeText(
                                context,
                                "Format tidak dikenali. Contoh: makan 15rb, parkir 2rb",
                                Toast.LENGTH_SHORT
                            ).show()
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
    onSend: (String, String?) -> Unit,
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
                    items(transactions, key = { it.id }) { tx ->
                        TransactionBubble(
                            tx = tx,
                            timeText = timeFmt.format(Date(tx.timestamp)),
                            onDelete = { onDelete(tx.id) }
                        )
                    }
                }
            }
        }

        // Pratinjau foto bon yang akan dilampirkan
        if (pendingPhotoUri != null || pendingPhotoBitmap != null) {
            val preview = remember(pendingPhotoUri, pendingPhotoBitmap) {
                pendingPhotoBitmap ?: pendingPhotoUri?.let { decodeUri(context, it, 4) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Foto bon",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Foto bon terlampir. Tulis nominalnya lalu kirim.",
                    fontSize = 12.sp,
                    color = Color.DarkGray,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    pendingPhotoUri = null
                    pendingPhotoBitmap = null
                }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Buang foto", tint = Color.Gray)
                }
            }
        }

        // Kolom input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { showPhotoSourceDialog = true },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(YellowCam)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Foto bon", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("makan 15rb, parkir 2rb") },
                maxLines = 3,
                shape = RoundedCornerShape(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val text = inputText.trim()
                    val hasPhoto = pendingPhotoUri != null || pendingPhotoBitmap != null
                    if (text.isEmpty()) {
                        if (hasPhoto) {
                            Toast.makeText(
                                context,
                                "Tulis nominalnya juga, contoh: belanja 50rb",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        val path = if (text.startsWith("/")) null
                        else savePhoto(context, pendingPhotoUri, pendingPhotoBitmap)
                        onSend(text, path)
                        inputText = ""
                        pendingPhotoUri = null
                        pendingPhotoBitmap = null
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AppBlue)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim", tint = Color.White)
            }
        }
    }
}

@Composable
private fun TransactionBubble(tx: TransactionItem, timeText: String, onDelete: () -> Unit) {
    val amountColor = if (tx.isIncome) GreenSurplus else RedDeficit
    val sign = if (tx.isIncome) "+" else "-"
    val photo = remember(tx.imagePath) {
        tx.imagePath?.let { path ->
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(UserBubble)
                .padding(12.dp)
        ) {
            Text(tx.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                text = sign + FinanceParser.formatRupiah(tx.amount),
                color = amountColor,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(tx.category, fontSize = 12.sp, color = Color.DarkGray)
            if (photo != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Image(
                    bitmap = photo.asImageBitmap(),
                    contentDescription = "Foto bon",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(timeText, fontSize = 11.sp, color = Color.Gray)
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Hapus",
                        tint = Color.Gray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SummaryScreen(summary: MonthlySummary, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val monthName = remember { SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date()) }
    val sorted = remember(summary) { summary.categoryBreakdown.entries.sortedByDescending { it.value } }
    val maxValue = sorted.firstOrNull()?.value ?: 1L

    Column(modifier = Modifier.fillMaxSize().background(AppBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppBlue)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Column {
                Text("Rekap Bulan Ini", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(monthName, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryRow("Saldo", FinanceParser.formatRupiah(summary.balance),
                        if (summary.isSurplus) GreenSurplus else RedDeficit, bold = true)
                    SummaryRow("Pemasukan", FinanceParser.formatRupiah(summary.totalIncome), Color.Black)
                    SummaryRow("Pengeluaran", FinanceParser.formatRupiah(summary.totalExpense), Color.Black)
                    SummaryRow("Pengeluaran hari ini", FinanceParser.formatRupiah(summary.todayExpense), Color.Black)
                }
            }
            item {
                Text("Pengeluaran per Kategori", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            if (sorted.isEmpty()) {
                item {
                    Text("Belum ada pengeluaran bulan ini.", color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                items(sorted, key = { it.key }) { entry ->
                    val fraction = (entry.value.toFloat() / maxValue.toFloat()).coerceIn(0.02f, 1f)
                    val percent = if (summary.totalExpense > 0) entry.value * 100 / summary.totalExpense else 0L
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(entry.key, fontSize = 14.sp)
                            Text(
                                FinanceParser.formatRupiah(entry.value) + "  (" + percent + "%)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFFE0E0E0))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .background(AppBlue)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 14.sp, color = Color.Gray)
        Text(
            value,
            fontSize = 14.sp,
            color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun decodeUri(context: Context, uri: Uri, sample: Int): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) {
        null
    }
}

private fun savePhoto(context: Context, uri: Uri?, bitmap: Bitmap?): String? {
    return try {
        val bmp = bitmap ?: (uri?.let { decodeUri(context, it, 2) } ?: return null)
        val dir = File(context.filesDir, "bon").apply { mkdirs() }
        val file = File(dir, "bon_" + System.currentTimeMillis() + ".jpg")
        FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 80, out) }
        file.absolutePath
    } catch (e: Exception) {
        null
    }
}
