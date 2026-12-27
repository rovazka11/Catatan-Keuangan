package com.lokal.catatankeuangan

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TransactionItem(
    val id: Long,
    val title: String,
    val amount: Long,
    val isIncome: Boolean,
    val category: String,
    val imagePath: String?,
    val timestamp: Long
)

data class MonthlySummary(
    val totalIncome: Long,
    val totalExpense: Long,
    val todayExpense: Long,
    val categoryBreakdown: Map<String, Long>
) {
    val balance: Long get() = totalIncome - totalExpense
    val isSurplus: Boolean get() = balance >= 0
}

class FinanceDb(context: Context) : SQLiteOpenHelper(context, "finance.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                amount INTEGER NOT NULL,
                is_income INTEGER NOT NULL,
                category TEXT NOT NULL,
                image_path TEXT,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun insertTransaction(
        title: String,
        amount: Long,
        isIncome: Boolean,
        category: String,
        imagePath: String? = null
    ): Long {
        val cv = ContentValues().apply {
            put("title", title)
            put("amount", amount)
            put("is_income", if (isIncome) 1 else 0)
            put("category", category)
            put("image_path", imagePath)
            put("timestamp", System.currentTimeMillis())
        }
        return writableDatabase.insert("transactions", null, cv)
    }

    fun deleteTransaction(id: Long) {
        writableDatabase.delete("transactions", "id = ?", arrayOf(id.toString()))
    }

    fun getAllTransactions(): List<TransactionItem> {
        val list = mutableListOf<TransactionItem>()
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM transactions ORDER BY timestamp ASC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    TransactionItem(
                        id = it.getLong(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        amount = it.getLong(it.getColumnIndexOrThrow("amount")),
                        isIncome = it.getInt(it.getColumnIndexOrThrow("is_income")) == 1,
                        category = it.getString(it.getColumnIndexOrThrow("category")),
                        imagePath = it.getString(it.getColumnIndexOrThrow("image_path")),
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }
        return list
    }

    fun getMonthlySummary(monthPrefix: String? = null): MonthlySummary {
        val targetMonth = monthPrefix ?: SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        var income = 0L
        var expense = 0L
        var todayExp = 0L
        val catMap = mutableMapOf<String, Long>()

        getAllTransactions().forEach { tx ->
            val d = Date(tx.timestamp)
            if (monthFmt.format(d) == targetMonth) {
                if (tx.isIncome) {
                    income += tx.amount
                } else {
                    expense += tx.amount
                    catMap[tx.category] = (catMap[tx.category] ?: 0L) + tx.amount
                    if (dayFmt.format(d) == todayStr) {
                        todayExp += tx.amount
                    }
                }
            }
        }
        return MonthlySummary(income, expense, todayExp, catMap)
    }
}