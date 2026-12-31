package com.lokal.catatankeuangan

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

class FinanceWidget : GlanceAppWidget() {

    companion object {
        private val SIZE_1X1 = DpSize(56.dp, 56.dp)
        private val SIZE_1X2 = DpSize(110.dp, 56.dp)
        private val SIZE_1X3 = DpSize(165.dp, 56.dp)
        private val SIZE_1X4 = DpSize(210.dp, 56.dp)
    }

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_1X1, SIZE_1X2, SIZE_1X3, SIZE_1X4)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = FinanceDb(context.applicationContext)
        val summary = db.getMonthlySummary()
        val modeKey = ActionParameters.Key<String>("mode")

        provideContent {
            val size = LocalSize.current
            val showCamera = size.width >= 110.dp
            val showSummary = size.width >= 165.dp
            val showBalance = size.width >= 210.dp

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFFFAF9F5)))
                    .cornerRadius(20.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Ikon Utama: Catat (Selalu tampil di semua ukuran)
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity<QuickInputActivity>()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "💸", style = TextStyle(fontSize = 20.sp))
                    Spacer(modifier = GlanceModifier.height(1.dp))
                    Text(
                        text = "Catat",
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF1F1F1F)),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    )
                }

                // 2. Foto Bon (Tampil di 1x2 ke atas)
                if (showCamera) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(modeKey to "camera")
                                )
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "📷", style = TextStyle(fontSize = 18.sp))
                        Spacer(modifier = GlanceModifier.height(1.dp))
                        Text(
                            text = "Bon",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF1F1F1F)),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }

                // 3. Rekap (Tampil di 1x3 ke atas)
                if (showSummary) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(modeKey to "summary")
                                )
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "📊", style = TextStyle(fontSize = 18.sp))
                        Spacer(modifier = GlanceModifier.height(1.dp))
                        Text(
                            text = "Rekap",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF1F1F1F)),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }

                // 4. Saldo (Tampil di 1x4 ke atas, lebar seimbang agar tidak terpotong)
                if (showBalance) {
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .padding(end = 4.dp)
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(modeKey to "summary")
                                )
                            ),
                        horizontalAlignment = Alignment.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saldo",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF666666)),
                                fontSize = 9.sp,
                                textAlign = TextAlign.End
                            )
                        )
                        Text(
                            text = FinanceParser.formatRupiah(summary.balance),
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(
                                    if (summary.isSurplus) Color(0xFF2E7D32) else Color(0xFFD32F2F)
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            )
                        )
                    }
                }
            }
        }
    }
}

class FinanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinanceWidget()
}