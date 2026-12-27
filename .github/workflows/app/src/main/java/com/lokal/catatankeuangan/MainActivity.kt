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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import kotlinx.coroutines.delay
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
            onRefresh = { refreshData() },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    transactions: List<TransactionItem>,
    summary: MonthlySummary,
    autoOpenCamera: Boolean,
    onCameraOpened: () -> Unit,
    onOpenSummary: () -> Unit,
    onRefresh: () -> Unit,
    onSend: (String) -> Unit,
    onDelete: (Long) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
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

        // Daftar Chat Transaksi dengan Pull-to-Refresh
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                onRefresh()
                refreshScope.launch {
                    delay(300)
                    isRefreshing = false
                }
            },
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                color = UserBubble,
                                shape = RoundedCornerShape(14.dp, 14.dp, 2.dp, 14.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${if (tx.isIncome) "+" else ""}${tx.title} ${FinanceParser.formatRupiah(tx.amount)}",
                                        fontSize = 14.sp,
                                        color = Color.Black
                                    )
                                    Text(
                                        text = timeFmt.format(Date(tx.timestamp)),
                                        fontSize = 10.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp),
                                shadowElevation = 1.dp
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "✅ ${if (tx.isIncome) "Pemasukan" else "Tercatat"}: ${FinanceParser.formatRupiah(tx.amount)} (${tx.category})",
                                        fontSize = 13.sp,
                                        color = Color.Black
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { onDelete(tx.id) }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus",
                                            tint = RedDeficit,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Hapus", fontSize = 12.sp, color = RedDeficit)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Chips
        val chips = listOf("/bulanini", "/hapus")
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chips) { chip ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.clickable { onSend(chip) }
                ) {
                    Text(
                        text = chip,
                        fontSize = 12.sp,
                        color = AppBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Preview lampiran foto sebelum dikirim
        if (pendingPhotoUri != null || pendingPhotoBitmap != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (pendingPhotoBitmap != null)
                        "📷 Foto kamera siap dikirim bareng pesan"
                    else
                        "📎 Foto galeri siap dikirim bareng pesan",
                    fontSize = 12.sp,
                    color = AppBlue,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Batal",
                    fontSize = 12.sp,
                    color = RedDeficit,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        pendingPhotoUri = null
                        pendingPhotoBitmap = null
                    }
                )
            }
        }

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("makan 15rb, parkir 2rb...", fontSize = 13.sp) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(YellowCam)
                    .clickable { showPhotoSourceDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Foto Bon",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = {
                    val hasText = inputText.isNotBlank()
                    val photoUri = pendingPhotoUri
                    val photoBitmap = pendingPhotoBitmap

                    if (hasText || photoUri != null || photoBitmap != null) {
                        var savedFileName: String? = null
                        try {
                            val receiptsDir = File(context.filesDir, "receipts")
                            if (!receiptsDir.exists()) receiptsDir.mkdirs()

                            if (photoUri != null) {
                                val fileName = "bon_${System.currentTimeMillis()}.jpg"
                                val destFile = File(receiptsDir, fileName)
                                context.contentResolver.openInputStream(photoUri)?.use { input ->
                                    FileOutputStream(destFile).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                                savedFileName = fileName
                            } else if (photoBitmap != null) {
                                val fileName = "bon_cam_${System.currentTimeMillis()}.jpg"
                                val destFile = File(receiptsDir, fileName)
                                FileOutputStream(destFile).use { output ->
                                    photoBitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                                }
                                savedFileName = fileName
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Gagal menyimpan foto bon", Toast.LENGTH_SHORT).show()
                        }

                        if (hasText) {
                            val messageToSend = if (savedFileName != null) {
                                "$inputText [Foto: $savedFileName]"
                            } else {
                                inputText
                            }
                            onSend(messageToSend)
                        } else if (savedFileName != null) {
                            onSend("Bon [Foto: $savedFileName]")
                        }

                        inputText = ""
                        pendingPhotoUri = null
                        pendingPhotoBitmap = null
                    }
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = "Kirim", tint = AppBlue)
            }
        }
    }
}

@Composable
fun SummaryScreen(
    summary: MonthlySummary,
    onBack: () -> Unit
) {
    val maxBar = maxOf(summary.totalIncome, summary.totalExpense, 1L).toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppBlue)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Text(
                text = "Rekap Bulan Ini",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Status Keuangan", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Surface(
                            color = if (summary.isSurplus) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (summary.isSurplus) "Surplus (Aman)" else "Defisit (Boros)",
                                color = if (summary.isSurplus) GreenSurplus else RedDeficit,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${if (summary.isSurplus) "+" else ""}${FinanceParser.formatRupiah(summary.balance)}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isSurplus) GreenSurplus else RedDeficit
                    )
                    Text(
                        text = if (summary.isSurplus)
                            "Pemasukan lebih besar dari pengeluaran bulan ini."
                        else
                            "Pengeluaran lebih besar dari pemasukan bulan ini.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Pemasukan vs Pengeluaran", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(FinanceParser.formatRupiah(summary.totalIncome), fontSize = 11.sp, color = GreenSurplus)
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(((summary.totalIncome / maxBar) * 100).dp.coerceAtLeast(8.dp))
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(GreenSurplus)
                            )
                            Text("Masuk", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(FinanceParser.formatRupiah(summary.totalExpense), fontSize = 11.sp, color = RedDeficit)
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(((summary.totalExpense / maxBar) * 100).dp.coerceAtLeast(8.dp))
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(RedDeficit)
                            )
                            Text("Keluar", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Kategori Pengeluaran", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (summary.categoryBreakdown.isEmpty()) {
                        Text("Belum ada pengeluaran bulan ini.", fontSize = 13.sp, color = Color.Gray)
                    } else {
                        summary.categoryBreakdown.entries.sortedByDescending { it.value }.forEach { (cat, amt) ->
                            val pct = if (summary.totalExpense > 0) (amt.toFloat() / summary.totalExpense) else 0f
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(cat, fontSize = 13.sp)
                                Text("${(pct * 100).toInt()}% • ${FinanceParser.formatRupiah(amt)}", fontSize = 13.sp, color = Color.Gray)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AppBlue,
                                trackColor = Color(0xFFEEEEEE)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }
    }
}