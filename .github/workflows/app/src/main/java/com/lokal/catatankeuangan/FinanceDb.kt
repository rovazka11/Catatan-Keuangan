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

data class SavingsGoal(
    val id: Long,
    val name: String,
    val targetAmount: Long,
    val savedAmount: Long
) {
    val progress: Float
        get() = if (targetAmount > 0L) (savedAmount.toFloat() / targetAmount.toFloat()).coerceIn(0f, 1f) else 0f
}

class FinanceDb(context: Context) : SQLiteOpenHelper(context, "finance.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS transactions (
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
        createBudgetAndSavingsTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createBudgetAndSavingsTables(db)
        }
    }

    private fun createBudgetAndSavingsTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS budgets (
                category TEXT PRIMARY KEY,
                limit_amount INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS savings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                target_amount INTEGER NOT NULL,
                saved_amount INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    // --- TRANSAKSI ---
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

    // --- ANGGARAN (BUDGET) ---
    fun setMonthlyBudget(limitAmount: Long) {
        setCategoryBudget("__TOTAL__", limitAmount)
    }

    fun getMonthlyBudget(): Long {
        return getAllBudgets()["__TOTAL__"] ?: 0L
    }

    fun setCategoryBudget(category: String, limitAmount: Long) {
        val cv = ContentValues().apply {
            put("category", category)
            put("limit_amount", limitAmount)
        }
        writableDatabase.insertWithOnConflict(
            "budgets",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllBudgets(): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        val cursor = readableDatabase.rawQuery("SELECT category, limit_amount FROM budgets", null)
        cursor.use {
            while (it.moveToNext()) {
                map[it.getString(0)] = it.getLong(1)
            }
        }
        return map
    }

    // --- TABUNGAN (SAVINGS) ---
    fun addSavingsGoal(name: String, targetAmount: Long, initialAmount: Long = 0L): Long {
        val cv = ContentValues().apply {
            put("name", name)
            put("target_amount", targetAmount)
            put("saved_amount", initialAmount)
        }
        return writableDatabase.insert("savings", null, cv)
    }

    fun addToSavings(id: Long, amountToAdd: Long) {
        writableDatabase.execSQL(
            "UPDATE savings SET saved_amount = MAX(0, saved_amount + ?) WHERE id = ?",
            arrayOf(amountToAdd, id)
        )
    }

    fun deleteSavingsGoal(id: Long) {
        writableDatabase.delete("savings", "id = ?", arrayOf(id.toString()))
    }

    fun getAllSavingsGoals(): List<SavingsGoal> {
        val list = mutableListOf<SavingsGoal>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM savings ORDER BY id DESC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    SavingsGoal(
                        id = it.getLong(it.getColumnIndexOrThrow("id")),
                        name = it.getString(it.getColumnIndexOrThrow("name")),
                        targetAmount = it.getLong(it.getColumnIndexOrThrow("target_amount")),
                        savedAmount = it.getLong(it.getColumnIndexOrThrow("saved_amount"))
                    )
                )
            }
        }
        return list
    }
}