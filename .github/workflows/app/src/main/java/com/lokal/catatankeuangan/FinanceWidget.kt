package com.lokal.catatankeuangan

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = FinanceDb(context)
        val summary = db.getMonthlySummary()
        val modeKey = ActionParameters.Key<String>("mode")

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFFFAF9F5)))
                    .cornerRadius(24.dp)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Tombol 1: Catat Baru (+)
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionStartActivity<QuickInputActivity>()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(40.dp)
                                .background(ColorProvider(Color(0xFFF6B93B)))
                                .cornerRadius(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+",
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Catat",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF1F1F1F)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }

                    // Tombol 2: Rekap Bulan Ini
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(modeKey to "summary")
                                )
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(40.dp)
                                .background(ColorProvider(Color(0xFF2495D3)))
                                .cornerRadius(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📊",
                                style = TextStyle(fontSize = 16.sp)
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Rekap",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF1F1F1F)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }

                    // Tombol 3: Kamera / Foto Bon
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(modeKey to "camera")
                                )
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .size(40.dp)
                                .background(ColorProvider(Color(0xFFE8EEF2)))
                                .cornerRadius(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📷",
                                style = TextStyle(fontSize = 16.sp)
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = "Foto Bon",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF1F1F1F)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                Text(
                    text = "Saldo: ${FinanceParser.formatRupiah(summary.balance)} • Hari ini: -${FinanceParser.formatRupiah(summary.todayExpense)}",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF666666)),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}

class FinanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinanceWidget()
}