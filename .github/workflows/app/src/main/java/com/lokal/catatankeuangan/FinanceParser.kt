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

    // Deteksi nominal format Indonesia:
    // - Opsional prefix "Rp" / "rp"
    // - Format ribuan bertitik: 15.000 atau 1.500.000
    // - Atau angka biasa/desimal (titik/koma): 1,5 / 2.5 / 15000
    // - Opsional satuan: rb, ribu, k, jt, juta
    private val AMOUNT_REGEX = Regex(
        """(?i)(?:rp\.?\s*)?(\d{1,3}(?:\.\d{3})+|\d+(?:[.,]\d+)?)\s*(rb|ribu|k|jt|juta)?\b"""
    )

    // Pemisah antar transaksi: koma yang TIDAK berada di antara dua angka (menjaga 1,5rb dan 2,5 juta),
    // titik koma, baris baru, atau kata "dan"
    private val MULTI_SPLIT_REGEX = Regex("""(?<!\d),|,(?!\d)|[;\n]+|\s+\bdan\b\s+""", RegexOption.IGNORE_CASE)

    private val INCOME_KEYWORDS = listOf(
        "gaji", "bonus", "transferan", "pemasukan", "pendapatan",
        "dapat", "terima", "dibayar", "refund", "cashback", "omset",
        "jual", "profit", "untung", "thr", "beasiswa", "uang saku"
    )

    // Kata utuh saja (word boundary) supaya "masuk akal" tidak dianggap pemasukan
    private val INCOME_WORD_REGEX = Regex(
        """\b(${INCOME_KEYWORDS.joinToString("|")})\b""",
        RegexOption.IGNORE_CASE
    )

    private val CATEGORY_RULES: List<Pair<String, List<String>>> = listOf(
        "Makan & Minum" to listOf(
            "makan", "minum", "kopi", "teh", "susu", "es", "nasi", "bakso",
            "mie", "ayam", "sate", "soto", "roti", "kue", "snack", "jajanan",
            "jajan", "sarapan", "siang", "malam", "gorengan", "warteg", "kantin",
            "cafe", "resto", "gofood", "grabfood", "shopeefood"
        ),
        "Transportasi" to listOf(
            "bensin", "pertalite", "pertamax", "solar", "parkir", "tol",
            "ojol", "gojek", "grab", "maxim", "angko", "angkot", "bus",
            "kereta", "krl", "mrt", "lrt", "pesawat", "tiket", "servis", "oli", "ban"
        ),
        "Belanja" to listOf(
            "belanja", "beli", "indomaret", "alfamart", "supermarket", "pasar",
            "shopee", "tokopedia", "lazada", "tiktok", "baju", "celana", "sepatu",
            "tas", "keset", "sabun", "shampoo", "odol", "tisu", "galon", "gas"
        ),
        "Tagihan & Utang" to listOf(
            "listrik", "pln", "air", "pdam", "wifi", "internet", "pulsa", "kuota",
            "paket data", "kos", "kontrakan", "sewa", "bpjs", "cicilan", "utang",
            "hutang", "bayar utang", "pinjaman", "kartu kredit", "pajak"
        ),
        "Hiburan" to listOf(
            "nonton", "bioskop", "netflix", "spotify", "game", "topup", "top up",
            "karaoke", "liburan", "wisata", "hotel", "nongkrong"
        ),
        "Kesehatan" to listOf(
            "obat", "apotek", "dokter", "klinik", "rs", "rumah sakit",
            "vitamin", "checkup", "terapi", "periksa"
        ),
        "Pendidikan" to listOf(
            "buku", "kursus", "les", "spp", "kuliah", "sekolah", "ujian",
            "fotokopi", "print", "alat tulis"
        )
    )

    fun parseMultiple(input: String): List<ParsedTransaction> {
        if (input.isBlank()) return emptyList()
        return input
            .split(MULTI_SPLIT_REGEX)
            .mapNotNull { part -> parseSingle(part.trim()) }
    }

    fun parseSingle(raw: String): ParsedTransaction? {
        if (raw.isBlank()) return null

        val matches = AMOUNT_REGEX.findAll(raw).toList()
        if (matches.isEmpty()) return null

        // Ambil angka yang paling layak jadi nominal:
        // 1. Prioritaskan match yang punya satuan (rb/jt/k) atau prefix "Rp" atau titik ribuan
        // 2. Jika tidak ada, ambil match dengan nilai terbesar / paling akhir (menghindari "beli 2 bakso 30rb" -> 2)
        val chosenMatch = matches.maxByOrNull { m ->
            val rawNum = m.groupValues[1]
            val unit = m.groupValues[2]
            val hasRp = m.value.trimStart().startsWith("rp", ignoreCase = true)
            val hasUnit = unit.isNotBlank()
            val hasThousandDot = rawNum.contains(Regex("""\.\d{3}"""))
            val score = (if (hasUnit) 100 else 0) +
                    (if (hasRp) 80 else 0) +
                    (if (hasThousandDot) 60 else 0) +
                    (if (rawNum.length >= 4) 40 else 0)
            score * 1000 + m.range.first // jika skor sama, pilih yang paling belakang
        } ?: return null

        val amount = parseNumberWithUnit(chosenMatch.groupValues[1], chosenMatch.groupValues[2])
        if (amount <= 0L) return null

        // Bersihkan nominal (beserta prefix Rp) dari judul
        var cleanTitle = raw.removeRange(chosenMatch.range)
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', ',')

        if (cleanTitle.isBlank()) {
            cleanTitle = "Transaksi"
        } else {
            cleanTitle = cleanTitle.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale("id", "ID")) else it.toString()
            }
        }

        val isIncome = detectIncome(raw)
        val category = if (isIncome) "Pemasukan" else detectCategory(cleanTitle)

        return ParsedTransaction(
            title = cleanTitle,
            amount = amount,
            isIncome = isIncome,
            category = category
        )
    }

    private fun parseNumberWithUnit(numStr: String, unitStr: String): Long {
        val unit = unitStr.lowercase(Locale.ROOT)
        val multiplier = when (unit) {
            "rb", "ribu", "k" -> 1_000.0
            "jt", "juta" -> 1_000_000.0
            else -> 1.0
        }

        // Jika ada titik ribuan tanpa satuan (contoh: 15.000 atau 1.250.000) -> hapus semua titik
        val normalized = if (unit.isEmpty() && numStr.matches(Regex("""^\d{1,3}(\.\d{3})+$"""))) {
            numStr.replace(".", "")
        } else {
            // Jika desimal pakai koma (1,5rb atau 2,5 juta) -> ubah koma jadi titik
            numStr.replace(",", ".")
        }

        val value = normalized.toDoubleOrNull() ?: return 0L
        return Math.round(value * multiplier)
    }

    private fun detectIncome(text: String): Boolean {
        return INCOME_WORD_REGEX.containsMatchIn(text)
    }

    private fun detectCategory(title: String): String {
        val lower = title.lowercase(Locale("id", "ID"))
        for ((category, keywords) in CATEGORY_RULES) {
            for (kw in keywords) {
                val wordRegex = Regex("""\b${Regex.escape(kw)}\b""", RegexOption.IGNORE_CASE)
                if (wordRegex.containsMatchIn(lower)) {
                    return category
                }
            }
        }
        return "Lainnya"
    }

    fun formatRupiah(amount: Long): String {
        val fmt = NumberFormat.getNumberInstance(Locale("id", "ID"))
        val prefix = if (amount < 0) "-Rp" else "Rp"
        return "$prefix${fmt.format(kotlin.math.abs(amount))}"
    }
}