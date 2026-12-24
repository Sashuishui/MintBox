package com.mintbox.app.data

import android.content.ContentValues
import android.database.Cursor
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

object Repo {

    private fun rdb() = Store.db.readableDatabase
    private fun wdb() = Store.db.writableDatabase

    private fun Cursor.s(c: String): String = getString(getColumnIndexOrThrow(c)) ?: ""
    private fun Cursor.l(c: String): Long = getLong(getColumnIndexOrThrow(c))
    private fun Cursor.ol(c: String): Long? {
        val i = getColumnIndexOrThrow(c)
        return if (isNull(i)) null else getLong(i)
    }

    // ---------------- 账户 ----------------

    suspend fun accounts(includeArchived: Boolean = false): List<AccountRow> = withContext(Dispatchers.IO) {
        val where = if (includeArchived) "" else "WHERE a.archived=0"
        val sql = """
            SELECT a.id, a.name, a.type, a.init_balance, a.note, a.archived,
                   a.init_balance
                   + IFNULL((SELECT SUM(t.amount) FROM txn t WHERE t.kind='income'   AND t.account_id=a.id),0)
                   - IFNULL((SELECT SUM(t.amount) FROM txn t WHERE t.kind='expense'  AND t.account_id=a.id),0)
                   + IFNULL((SELECT SUM(t.amount) FROM txn t WHERE t.kind='transfer' AND t.to_account_id=a.id),0)
                   - IFNULL((SELECT SUM(t.amount) FROM txn t WHERE t.kind='transfer' AND t.account_id=a.id),0)
                   AS balance
            FROM account a $where
            ORDER BY a.sort, a.id
        """.trimIndent()
        val out = mutableListOf<AccountRow>()
        rdb().rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(
                    AccountRow(
                        Account(
                            c.l("id"), c.s("name"), c.s("type"), c.l("init_balance"),
                            c.getString(c.getColumnIndexOrThrow("note")), c.l("archived") == 1L
                        ),
                        c.l("balance")
                    )
                )
            }
        }
        out
    }

    suspend fun saveAccount(id: Long, name: String, type: String, initBalance: Long, note: String) =
        withContext(Dispatchers.IO) {
            val v = ContentValues().apply {
                put("name", name)
                put("type", type)
                put("init_balance", initBalance)
                put("note", note)
            }
            if (id == 0L) wdb().insert("account", null, v)
            else wdb().update("account", v, "id=?", arrayOf(id.toString()))
        }

    /** 有流水的账户归档，没有流水直接删 */
    suspend fun removeAccount(id: Long) = withContext(Dispatchers.IO) {
        val has = rdb().rawQuery(
            "SELECT COUNT(*) FROM txn WHERE account_id=? OR to_account_id=?",
            arrayOf(id.toString(), id.toString())
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
        if (has > 0L) {
            wdb().execSQL("UPDATE account SET archived=1 WHERE id=?", arrayOf<Any>(id))
        } else {
            wdb().delete("account", "id=?", arrayOf(id.toString()))
        }
    }

    // ---------------- 分类 ----------------

    suspend fun categories(kind: String): List<Category> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Category>()
        rdb().rawQuery(
            "SELECT id,name,kind,emoji FROM category WHERE kind=? ORDER BY sort,id",
            arrayOf(kind)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Category(c.l("id"), c.s("name"), c.s("kind"), c.s("emoji")))
            }
        }
        out
    }

    // ---------------- 流水 ----------------

    suspend fun saveTxn(
        id: Long,
        date: Long,
        kind: String,
        amount: Long,
        accountId: Long,
        toAccountId: Long?,
        categoryId: Long?,
        note: String
    ) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply {
            put("date", date)
            put("kind", kind)
            put("amount", amount)
            put("account_id", accountId)
            if (toAccountId == null) putNull("to_account_id") else put("to_account_id", toAccountId)
            if (categoryId == null) putNull("category_id") else put("category_id", categoryId)
            put("note", note)
        }
        if (id == 0L) wdb().insert("txn", null, v)
        else wdb().update("txn", v, "id=?", arrayOf(id.toString()))
    }

    suspend fun deleteTxn(id: Long) = withContext(Dispatchers.IO) {
        wdb().delete("txn", "id=?", arrayOf(id.toString()))
    }

    suspend fun txn(id: Long): TxnRow? = withContext(Dispatchers.IO) {
        one("WHERE t.id=?", arrayOf(id.toString()))
    }

    private fun one(whereSql: String, args: Array<String>): TxnRow? {
        val sql = baseTxnSql() + " " + whereSql
        rdb().rawQuery(sql, args).use { c ->
            return if (c.moveToNext()) mapTxn(c) else null
        }
    }

    private fun baseTxnSql(): String = """
        SELECT t.id, t.date, t.kind, t.amount, t.account_id, t.to_account_id, t.category_id, t.note,
               IFNULL(c.name,'') cname, IFNULL(c.emoji,'') cemoji,
               IFNULL(a.name,'') aname, IFNULL(b.name,'') bname
        FROM txn t
        LEFT JOIN category c ON c.id=t.category_id
        LEFT JOIN account a ON a.id=t.account_id
        LEFT JOIN account b ON b.id=t.to_account_id
    """.trimIndent()

    private fun mapTxn(c: Cursor) = TxnRow(
        id = c.l("id"),
        date = c.l("date"),
        kind = c.s("kind"),
        amount = c.l("amount"),
        accountId = c.l("account_id"),
        toAccountId = c.ol("to_account_id"),
        categoryId = c.ol("category_id"),
        note = c.getString(c.getColumnIndexOrThrow("note")),
        categoryName = c.s("cname"),
        categoryEmoji = c.s("cemoji"),
        accountName = c.s("aname"),
        toAccountName = c.s("bname")
    )

    suspend fun txns(
        start: Long,
        end: Long,
        accountId: Long = 0L,
        limit: Int = 0
    ): List<TxnRow> = withContext(Dispatchers.IO) {
        var sql = baseTxnSql() + " WHERE t.date>=? AND t.date<?"
        val args = mutableListOf(start.toString(), end.toString())
        if (accountId > 0L) {
            sql += " AND (t.account_id=? OR t.to_account_id=?)"
            args.add(accountId.toString())
            args.add(accountId.toString())
        }
        sql += " ORDER BY t.date DESC, t.id DESC"
        if (limit > 0) sql += " LIMIT $limit"
        val out = mutableListOf<TxnRow>()
        rdb().rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(mapTxn(c))
        }
        out
    }

    /** 指定时间范围内搜索：备注 / 分类 / 账户 / 金额 */
    suspend fun searchTxns(
        keyword: String,
        start: Long = 0L,
        end: Long = Long.MAX_VALUE
    ): List<TxnRow> = withContext(Dispatchers.IO) {
        val k = "%" + keyword.trim() + "%"
        val sql = baseTxnSql() + " WHERE t.date>=? AND t.date<? AND (" +
            "IFNULL(t.note,'') LIKE ? OR " +
            "IFNULL(c.name,'') LIKE ? OR " +
            "IFNULL(a.name,'') LIKE ? OR " +
            "IFNULL(b.name,'') LIKE ? OR " +
            "printf('%.2f', t.amount/100.0) LIKE ?" +
            ") ORDER BY t.date DESC, t.id DESC LIMIT 500"
        val out = mutableListOf<TxnRow>()
        rdb().rawQuery(
            sql,
            arrayOf(start.toString(), end.toString(), k, k, k, k, k)
        ).use { c ->
            while (c.moveToNext()) out.add(mapTxn(c))
        }
        out
    }

    // ---------------- 统计 ----------------

    suspend fun monthStat(key: String): MonthStat = withContext(Dispatchers.IO) {
        val s = Dates.monthStart(key)
        val e = Dates.monthEnd(key)
        var expense = 0L
        var income = 0L
        rdb().rawQuery(
            "SELECT kind, SUM(amount) FROM txn WHERE date>=? AND date<? GROUP BY kind",
            arrayOf(s.toString(), e.toString())
        ).use { c ->
            while (c.moveToNext()) {
                when (c.getString(0)) {
                    KIND_EXPENSE -> expense = c.getLong(1)
                    KIND_INCOME -> income = c.getLong(1)
                }
            }
        }
        MonthStat(expense, income)
    }

    suspend fun catSum(key: String, kind: String): List<CatSum> = withContext(Dispatchers.IO) {
        val s = Dates.monthStart(key)
        val e = Dates.monthEnd(key)
        val out = mutableListOf<CatSum>()
        rdb().rawQuery(
            "SELECT IFNULL(c.name,'未分类') n, IFNULL(c.emoji,'⋯') em, SUM(t.amount) amt " +
                "FROM txn t LEFT JOIN category c ON c.id=t.category_id " +
                "WHERE t.kind=? AND t.date>=? AND t.date<? GROUP BY t.category_id ORDER BY amt DESC",
            arrayOf(kind, s.toString(), e.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(CatSum(c.getString(0), c.getString(1), c.getLong(2)))
        }
        out
    }

    /** 本月每日支出，key = 日 */
    suspend fun dailyExpense(key: String): Map<Int, Long> = withContext(Dispatchers.IO) {
        val s = Dates.monthStart(key)
        val e = Dates.monthEnd(key)
        val map = mutableMapOf<Int, Long>()
        rdb().rawQuery(
            "SELECT date, amount FROM txn WHERE kind=? AND date>=? AND date<?",
            arrayOf(KIND_EXPENSE, s.toString(), e.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val d = c.getLong(0)
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = d }
                val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
                map[day] = (map[day] ?: 0L) + c.getLong(1)
            }
        }
        map
    }

    // ---------------- 预算 ----------------

    suspend fun budget(key: String): Long = withContext(Dispatchers.IO) {
        rdb().rawQuery("SELECT amount FROM budget WHERE month=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun setBudget(key: String, amount: Long) = withContext(Dispatchers.IO) {
        wdb().execSQL(
            "INSERT OR REPLACE INTO budget(month,amount) VALUES(?,?)",
            arrayOf<Any>(key, amount)
        )
    }

    // ---------------- 导出 ----------------

    suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.append("日期,类型,分类,金额(元),账户,目标账户,备注\n")
        rdb().rawQuery(
            baseTxnSql() + " ORDER BY t.date ASC, t.id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val row = mapTxn(c)
                sb.append(Dates.full(row.date)).append(',')
                sb.append(kindLabel(row.kind)).append(',')
                sb.append(row.categoryName.ifEmpty { "-" }).append(',')
                sb.append(String.format(Locale.CHINA, "%.2f", row.amount / 100.0)).append(',')
                sb.append(row.accountName.ifEmpty { "-" }).append(',')
                sb.append(row.toAccountName.ifEmpty { "-" }).append(',')
                sb.append((row.note ?: "").replace(",", "，").replace("\n", " "))
                sb.append('\n')
            }
        }
        sb.toString()
    }
}
