package com.lokal.catatankeuangan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.launch

class QuickInputActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val focusRequester = remember { FocusRequester() }
            var text by remember { mutableStateOf("") }
            val db = remember { FinanceDb(context) }

            // Auto-fokus & munculkan keyboard otomatis saat popup terbuka
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }

            // Latar belakang transparan gelap (ketuk di luar kotak untuk batal/tutup)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { finish() }
                    .imePadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* cegah klik tembus ke belakang */ },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text("Contoh: makan 15rb / +500rb gaji") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                if (text.isNotBlank()) {
                                    val parsed = FinanceParser.parse(text)
                                    if (parsed != null) {
                                        db.insertTransaction(
                                            parsed.note,
                                            parsed.amount,
                                            parsed.isIncome,
                                            parsed.category
                                        )
                                        scope.launch {
                                            FinanceWidget().updateAll(context)
                                            finish()
                                        }
                                    }
                                }
                            }
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (text.isNotBlank()) {
                                val parsed = FinanceParser.parse(text)
                                if (parsed != null) {
                                    db.insertTransaction(
                                        parsed.note,
                                        parsed.amount,
                                        parsed.isIncome,
                                        parsed.category
                                    )
                                    scope.launch {
                                        FinanceWidget().updateAll(context)
                                        finish()
                                    }
                                }
                            }
                        }
                    )
                                        }
                                    }
                                }
                            }
                        ) {
                            Text("Simpan")
                        }
                    }
                }
            }
        }
    }
}
