package com.lokal.catatankeuangan

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

class FinanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = FinanceDb(context)
        val summary = db.getMonthlySummary()

        val openChatIntent = Intent(context, QuickInputActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("mode", "chat")
        }

        val openCameraIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("mode", "camera")
        }

        provideContent {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(ColorProvider(Color(0xFFFAF9F5)))
                    .cornerRadius(32.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable(actionStartActivity(openChatIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Ikon Kiri (Biru Catatan)
                Box(
                    modifier = GlanceModifier
                        .size(40.dp)
                        .background(ColorProvider(Color(0xFF2495D3)))
                        .cornerRadius(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "📝",
                        style = TextStyle(fontSize = 18.sp)
                    )
                }

                Spacer(modifier = GlanceModifier.width(10.dp))

                // Area Teks Tengah (Prompt + Ringkasan)
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "Ketik: makan 15rb, +500rb gaji...",
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF1F1F1F)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Saldo: ${FinanceParser.formatRupiah(summary.balance)} • Hari ini: -${FinanceParser.formatRupiah(summary.todayExpense)}",
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF666666)),
                            fontSize = 11.sp
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                // Tombol Kamera (Kuning) untuk Foto Bon
                Box(
                    modifier = GlanceModifier
                        .size(36.dp)
                        .background(ColorProvider(Color(0xFFF6B93B)))
                        .cornerRadius(18.dp)
                        .clickable(actionStartActivity(openCameraIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "📷",
                        style = TextStyle(fontSize = 15.sp)
                    )
                }
            }
        }
    }
}

class FinanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinanceWidget()
}
