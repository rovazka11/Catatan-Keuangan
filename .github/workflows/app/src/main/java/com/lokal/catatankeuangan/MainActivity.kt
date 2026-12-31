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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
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

private val PieColors = listOf(
    Color(0xFF2495D3), // Biru
    Color(0xFFF6B93B), // Kuning
    Color(0xFFE55039), // Merah
    Color(0xFF2E7D32), // Hijau
    Color(0xFF8E44AD), // Ungu
    Color(0xFF16A085), // Tosca
    Color(0xFFEB2F06), // Oranye Tua
    Color(0xFF607D8B)  // Abu-abu
)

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
    var activeScreen by remember {
        mutableStateOf(
            when (initialMode) {
                "summary" -> "summary"
                "budget" -> "budget"
                else -> "chat"
            }
        )
    }
    var autoOpenCamera by remember { mutableStateOf(initialMode == "camera") }
    var transactions by remember { mutableStateOf(db.getAllTransactions()) }
    var summary by remember { mutableStateOf(db.getMonthlySummary()) }
    var monthlyBudget by remember { mutableStateOf(db.getMonthlyBudget()) }
    var savingsGoals by remember { mutableStateOf(db.getAllSavingsGoals()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun refreshData() {
        transactions = db.getAllTransactions()
        summary = db.getMonthlySummary()
        monthlyBudget = db.getMonthlyBudget()
        savingsGoals = db.getAllSavingsGoals()
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            try {
                FinanceWidget().updateAll(appContext)
            } catch (e: Exception) {
                e.printStackTrace()
            }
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

    when (activeScreen) {
        "summary" -> {
            SummaryScreen(
                summary = summary,
                monthlyBudget = monthlyBudget,
                onOpenBudget = { activeScreen = "budget" },
                onBack = { activeScreen = "chat" }
            )
        }
        "budget" -> {
            BudgetAndSavingsScreen(
                summary = summary,
                monthlyBudget = monthlyBudget,
                savingsGoals = savingsGoals,
                onSetBudget = { amount ->
                    db.setMonthlyBudget(amount)
                    refreshData()
                },
                onAddSavingsGoal = { name, target ->
                    db.addSavingsGoal(name, target)
                    refreshData()
                },
                onAddToSavings = { id, amount ->
                    db.addToSavings(id, amount)
                    refreshData()
                },
                onDeleteSavings = { id ->
                    db.deleteSavingsGoal(id)
                    refreshData()
                },
                onBack = { activeScreen = "chat" }
            )
        }
        else -> {
            ChatScreen(
                transactions = transactions,
                summary = summary,
                autoOpenCamera = autoOpenCamera,
                onCameraOpened = { autoOpenCamera = false },
                onOpenSummary = { activeScreen = "summary" },
                onOpenBudget = { activeScreen = "budget" },
                onRefresh = {
                    refreshData()
                    Toast.makeText(context, "Data diperbarui", Toast.LENGTH_SHORT).show()
                },
                onSend = { text, imagePath ->
                    when (text.trim().lowercase()) {
                        "/bulanini" -> activeScreen = "summary"
                        "/anggaran", "/tabungan" -> activeScreen = "budget"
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
}

@Composable
fun ChatScreen(
    transactions: List<TransactionItem>,
    summary: MonthlySummary,
    autoOpenCamera: Boolean,
    onCameraOpened: () -> Unit,
    onOpenSummary: () -> Unit,
    onOpenBudget: () -> Unit,
    onRefresh: () -> Unit,
    onSend: (String, String?) -> Unit,
    onDelete: (Long) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val context = LocalContext.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
            pendingCameraPath = null
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && tempCameraFile != null && tempCameraUri != null) {
            pendingPhotoUri = tempCameraUri
            pendingCameraPath = tempCameraFile!!.absolutePath
        } else {
            tempCameraFile?.delete()
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = exportCsvToUri(context, uri, transactions)
            Toast.makeText(
                context,
                if (ok) "CSV berhasil disimpan" else "Gagal export CSV",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val backupDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = backupDatabaseToUri(context, uri)
            Toast.makeText(
                context,
                if (ok) "Backup DB berhasil" else "Gagal backup DB",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val restoreDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = restoreDatabaseFromUri(context, uri)
            if (ok) {
                onRefresh()
                Toast.makeText(context, "Restore berhasil! Data dimuat ulang.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Gagal restore DB", Toast.LENGTH_SHORT).show()
            }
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
                        val dir = File(context.filesDir, "bon").apply { mkdirs() }
                        val file = File(dir, "bon_" + System.currentTimeMillis() + ".jpg")
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        tempCameraFile = file
                        tempCameraUri = uri
                        cameraLauncher.launch(uri)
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
        // Header + Ringkasan Saldo + Tombol Refresh
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppBlue)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White
                    )
                }
            }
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

        // Quick Chips
        val chips = listOf("/bulanini", "/anggaran", "/export", "/backup", "/restore", "/hapus")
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
                    modifier = Modifier.clickable {
                        when (chip) {
                            "/anggaran" -> onOpenBudget()
                            "/export" -> exportCsvLauncher.launch("keuangan_${System.currentTimeMillis()}.csv")
                            "/backup" -> backupDbLauncher.launch("backup_finance_${System.currentTimeMillis()}.db")
                            "/restore" -> restoreDbLauncher.launch(arrayOf("*/*"))
                            else -> onSend(chip, null)
                        }
                    }
                ) {
                    Text(
                        text = when (chip) {
                            "/anggaran" -> "💰 Anggaran & Tabungan"
                            "/export" -> "📊 Export CSV"
                            "/backup" -> "💾 Backup DB"
                            "/restore" -> "♻️ Restore DB"
                            else -> chip
                        },
                        fontSize = 12.sp,
                        color = AppBlue,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Pratinjau foto bon yang akan dilampirkan (Tajam)
        if (pendingPhotoUri != null) {
            val preview = remember(pendingPhotoUri) {
                pendingPhotoUri?.let { decodeUri(context, it, 2) }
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
                    pendingCameraPath?.let { File(it).delete() }
                    pendingCameraPath = null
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
                    val hasPhoto = pendingPhotoUri != null
                    if (text.isEmpty()) {
                        if (hasPhoto) {
                            Toast.makeText(
                                context,
                                "Tulis nominalnya juga, contoh: belanja 50rb",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        val path = if (text.startsWith("/")) {
                            null
                        } else {
                            pendingCameraPath ?: savePhoto(context, pendingPhotoUri)
                        }
                        onSend(text, path)
                        inputText = ""
                        pendingPhotoUri = null
                        pendingCameraPath = null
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
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 1 })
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
                        .heightIn(max = 180.dp)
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
fun SummaryScreen(
    summary: MonthlySummary,
    monthlyBudget: Long,
    onOpenBudget: () -> Unit,
    onBack: () -> Unit
) {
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
                    SummaryRow(
                        "Saldo",
                        FinanceParser.formatRupiah(summary.balance),
                        if (summary.isSurplus) GreenSurplus else RedDeficit,
                        bold = true
                    )
                    SummaryRow("Pemasukan", FinanceParser.formatRupiah(summary.totalIncome), Color.Black)
                    SummaryRow("Pengeluaran", FinanceParser.formatRupiah(summary.totalExpense), Color.Black)
                    SummaryRow("Pengeluaran hari ini", FinanceParser.formatRupiah(summary.todayExpense), Color.Black)
                }
            }

            // Ringkasan Anggaran Bulanan
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable { onOpenBudget() }
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Anggaran Bulanan", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Atur >", color = AppBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (monthlyBudget <= 0L) {
                        Text(
                            "Belum diatur. Ketuk untuk menentukan batas pengeluaran.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    } else {
                        val pct = (summary.totalExpense.toFloat() / monthlyBudget.toFloat()).coerceIn(0f, 1f)
                        val isOver = summary.totalExpense > monthlyBudget
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Terpakai: ${FinanceParser.formatRupiah(summary.totalExpense)}",
                                fontSize = 12.sp,
                                color = if (isOver) RedDeficit else Color.DarkGray
                            )
                            Text(
                                "Batas: ${FinanceParser.formatRupiah(monthlyBudget)}",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = if (isOver) RedDeficit else GreenSurplus,
                            trackColor = Color(0xFFE0E0E0)
                        )
                    }
                }
            }

            item {
                Text("Pengeluaran per Kategori", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            if (sorted.isNotEmpty()) {
                item {
                    CategoryPieChart(
                       data = summary.categoryBreakdown,
                        totalExpense = summary.totalExpense
                    )
                }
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
private fun CategoryPieChart(
    data: Map<String, Long>,
    totalExpense: Long
) {
    val entries = data.entries.sortedByDescending { it.value }
    val total = if (totalExpense > 0L) totalExpense.toFloat() else entries.sumOf { it.value }.toFloat().coerceAtLeast(1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(modifier = Modifier.size(180.dp)) {
            var startAngle = -90f
            entries.forEachIndexed { index, entry ->
                val sweepAngle = (entry.value.toFloat() / total) * 360f
                val color = PieColors[index % PieColors.size]
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    size = Size(size.width, size.height)
                )
                startAngle += sweepAngle
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            entries.forEachIndexed { index, entry ->
                val color = PieColors[index % PieColors.size]
                val percent = (entry.value * 100 / total.toLong()).coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(entry.key, fontSize = 13.sp, color = Color.DarkGray)
                    }
                    Text(
                        text = "$percent%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
        }
    }
}

@Composable
fun BudgetAndSavingsScreen(
    summary: MonthlySummary,
    monthlyBudget: Long,
    savingsGoals: List<SavingsGoal>,
    onSetBudget: (Long) -> Unit,
    onAddSavingsGoal: (String, Long) -> Unit,
    onAddToSavings: (Long, Long) -> Unit,
    onDeleteSavings: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showBudgetDialog by remember { mutableStateOf(false) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var selectedGoalForDeposit by remember { mutableStateOf<SavingsGoal?>(null) }

    if (showBudgetDialog) {
        var budgetInput by remember { mutableStateOf(if (monthlyBudget > 0L) monthlyBudget.toString() else "") }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Atur Anggaran Bulanan") },
            text = {
                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Batas pengeluaran (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetBudget(budgetInput.toLongOrNull() ?: 0L)
                        showBudgetDialog = false
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showAddGoalDialog) {
        var nameInput by remember { mutableStateOf("") }
        var targetInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddGoalDialog = false },
            title = { Text("Target Tabungan Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nama target (misal: Dana Darurat)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Target nominal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = targetInput.toLongOrNull() ?: 0L
                        if (nameInput.isNotBlank() && target > 0L) {
                            onAddSavingsGoal(nameInput.trim(), target)
                            showAddGoalDialog = false
                        }
                    }
                ) {
                    Text("Tambah")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddGoalDialog = false }) { Text("Batal") }
            }
        )
    }

    selectedGoalForDeposit?.let { goal ->
        var amountInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selectedGoalForDeposit = null },
            title = { Text("Setor ke ${goal.name}") },
            text = {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal setor (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val amount = amountInput.toLongOrNull() ?: 0L
                        if (amount > 0L) {
                            onAddToSavings(goal.id, amount)
                        }
                        selectedGoalForDeposit = null
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedGoalForDeposit = null }) { Text("Batal") }
            }
        )
    }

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
            Text(
                text = "Anggaran & Tabungan",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Anggaran Bulanan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        TextButton(onClick = { showBudgetDialog = true }) {
                            Text(if (monthlyBudget > 0L) "Ubah" else "Atur", color = AppBlue)
                        }
                    }

                    if (monthlyBudget <= 0L) {
                        Text(
                            text = "Belum ada batas pengeluaran bulanan. Tekan 'Atur' untuk mulai.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    } else {
                        val pct = (summary.totalExpense.toFloat() / monthlyBudget.toFloat()).coerceIn(0f, 1f)
                        val isOver = summary.totalExpense > monthlyBudget
                        val sisa = monthlyBudget - summary.totalExpense

                        Text(
                            text = "Terpakai ${FinanceParser.formatRupiah(summary.totalExpense)} dari ${FinanceParser.formatRupiah(monthlyBudget)}",
                            fontSize = 13.sp,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = if (isOver) RedDeficit else GreenSurplus,
                            trackColor = Color(0xFFE0E0E0)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isOver)
                                "Melebihi anggaran ${FinanceParser.formatRupiah(-sisa)}"
                            else
                                "Sisa anggaran: ${FinanceParser.formatRupiah(sisa)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOver) RedDeficit else GreenSurplus
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Target Tabungan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    TextButton(onClick = { showAddGoalDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Target Baru", color = AppBlue)
                    }
                }
            }

            if (savingsGoals.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Belum ada target tabungan.\nTekan '+ Target Baru' untuk membuat.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(savingsGoals, key = { it.id }) { goal ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(goal.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            IconButton(
                                onClick = { onDeleteSavings(goal.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Hapus",
                                    tint = Color.Gray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${FinanceParser.formatRupiah(goal.savedAmount)} / ${FinanceParser.formatRupiah(goal.targetAmount)} (${(goal.progress * 100).toInt()}%)",
                            fontSize = 13.sp,
                            color = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { goal.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = AppBlue,
                            trackColor = Color(0xFFE0E0E0)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = { selectedGoalForDeposit = goal }) {
                                Text("+ Setor Tabungan", fontSize = 12.sp)
                            }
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

private fun decodeUri(context: Context, uri: Uri, sample: Int = 1): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) {
        null
    }
}

private fun savePhoto(context: Context, uri: Uri?): String? {
    return try {
        val bmp = uri?.let { decodeUri(context, it, 1) } ?: return null
        val dir = File(context.filesDir, "bon").apply { mkdirs() }
        val file = File(dir, "bon_" + System.currentTimeMillis() + ".jpg")
        FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, out) }
        file.absolutePath
    } catch (e: Exception) {
        null
    }
}

private fun exportCsvToUri(context: Context, uri: Uri, transactions: List<TransactionItem>): Boolean {
    return try {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { out ->
            out.write("Tanggal,Judul,Kategori,Tipe,Nominal\n")
            transactions.forEach { tx ->
                val date = dateFmt.format(Date(tx.timestamp))
                val type = if (tx.isIncome) "Pemasukan" else "Pengeluaran"
                val safeTitle = tx.title.replace("\"", "\"\"")
                out.write("\"$date\",\"$safeTitle\",\"${tx.category}\",$type,${tx.amount}\n")
            }
        }
        true
    } catch (e: Exception) {
        false
    }
}

private fun backupDatabaseToUri(context: Context, uri: Uri): Boolean {
    return try {
        val dbFile = context.getDatabasePath("finance.db")
        if (!dbFile.exists()) return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            dbFile.inputStream().use { input -> input.copyTo(out) }
        }
        true
    } catch (e: Exception) {
        false
    }
}

private fun restoreDatabaseFromUri(context: Context, uri: Uri): Boolean {
    return try {
        val dbFile = context.getDatabasePath("finance.db")
        dbFile.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dbFile).use { out -> input.copyTo(out) }
        }
        true
    } catch (e: Exception) {
        false
    }
}