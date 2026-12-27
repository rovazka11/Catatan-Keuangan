package com.lokal.catatankeuangan

import java.text.NumberFormat
import java.util.Locale

data class ParsedTransaction(
    val title: String,
    val amount: Long,
    val isIncome: Boolean,
    val category: String
)

object FinanceParser {
    private val incomeKeywords = listOf("gaji", "bonus", "masuk", "freelance", "terima", "transfer masuk", "thr", "untung")
    private val foodKeywords = listOf("makan", "minum", "kopi", "jajan", "bakso", "nasi", "mie", "es", "warung", "cafe", "roti", "snack")
    private val transportKeywords = listOf("bensin", "pertalite", "pertamax", "parkir", "ojol", "grab", "gojek", "servis", "service", "motor", "tol", "kereta", "bus")
    private val billsKeywords = listOf("listrik", "token", "pulsa", "kuota", "wifi", "kos", "sewa", "air", "pdam", "bpjs", "cicilan")

    fun parseMultiple(input: String): List<ParsedTransaction> {
        val text = input.trim()
        if (text.isEmpty() || text.startsWith("/")) return emptyList()

        return text.split(Regex("[,;\n]+"))
            .mapNotNull { part -> parse(part.trim()) }
    }

    fun parse(input: String): ParsedTransaction? {
        val text = input.trim()
        if (text.isEmpty() || text.startsWith("/")) return null

        val regex = Regex("""(\+?)(\d+(?:[.,]\d+)?)\s*(k|rb|ribu|jt|juta)?""", RegexOption.IGNORE_CASE)
        val match = regex.find(text) ?: return null

        val plusSign = match.groupValues[1]
        val rawNumber = match.groupValues[2].replace(",", ".").toDoubleOrNull() ?: return null
        val unit = match.groupValues[3].lowercase()

        val multiplier = when (unit) {
            "k", "rb", "ribu" -> 1_000L
            "jt", "juta" -> 1_000_000L
            else -> 1L
        }

        val amount = (rawNumber * multiplier).toLong()
        if (amount <= 0) return null

        val lower = text.lowercase()
        val isIncome = plusSign == "+" || incomeKeywords.any { lower.contains(it) }

        val cleanTitle = text.replace(match.value, "")
            .replace("+", "")
            .trim()
            .ifEmpty { if (isIncome) "Pemasukan" else "Pengeluaran" }
            .replaceFirstChar { it.uppercase() }

        val category = when {
            isIncome -> "Pemasukan"
            foodKeywords.any { lower.contains(it) } -> "Makan & Minum"
            transportKeywords.any { lower.contains(it) } -> "Transport"
            billsKeywords.any { lower.contains(it) } -> "Tagihan"
            else -> "Lainnya"
        }

        return ParsedTransaction(
            title = cleanTitle,
            amount = amount,
            isIncome = isIncome,
            category = category
        )
    }

    fun formatRupiah(amount: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID"))
        return "Rp${nf.format(amount)}"
    }
}