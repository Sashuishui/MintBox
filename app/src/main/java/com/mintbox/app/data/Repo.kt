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
            ORDER BY a.archived, a.sort, a.id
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
            if (id == 0L) {
                v.put("sort", nextSort("account", null))
                wdb().insert("account", null, v)
            } else {
                wdb().update("account", v, "id=?", arrayOf(id.toString()))
            }
        }

    /** 下一个排序值：新增项排到同类末尾 */
    private fun nextSort(table: String, kind: String?): Long {
        val sql = if (kind == null) "SELECT IFNULL(MAX(sort),0)+1 FROM $table"
        else "SELECT IFNULL(MAX(sort),0)+1 FROM $table WHERE kind=?"
        return if (kind == null) {
            rdb().rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getLong(0) else 1L }
        } else {
            rdb().rawQuery(sql, arrayOf(kind)).use { c -> if (c.moveToFirst()) c.getLong(0) else 1L }
        }
    }

    /** 按给定顺序重排账户（只改 sort，账目不动） */
    suspend fun reorderAccounts(ids: List<Long>) = withContext(Dispatchers.IO) {
        val db = wdb()
        db.beginTransaction()
        try {
            ids.forEachIndexed { i, id -> db.execSQL("UPDATE account SET sort=? WHERE id=?", arrayOf<Any>(i, id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 按给定顺序重排分类（只改 sort，账目不动） */
    suspend fun reorderCategories(ids: List<Long>) = withContext(Dispatchers.IO) {
        val db = wdb()
        db.beginTransaction()
        try {
            ids.forEachIndexed { i, id -> db.execSQL("UPDATE category SET sort=? WHERE id=?", arrayOf<Any>(i, id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 有流水的账户归档，没有流水直接删 */
    suspend fun removeAccount(id: Long): Boolean = withContext(Dispatchers.IO) {
        val has = rdb().rawQuery(
            "SELECT COUNT(*) FROM txn WHERE account_id=? OR to_account_id=?",
            arrayOf(id.toString(), id.toString())
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
        if (has > 0L) {
            wdb().execSQL("UPDATE account SET archived=1 WHERE id=?", arrayOf<Any>(id))
            true
        } else {
            wdb().delete("account", "id=?", arrayOf(id.toString()))
            false
        }
    }

    suspend fun restoreAccount(id: Long) = withContext(Dispatchers.IO) {
        wdb().execSQL("UPDATE account SET archived=0 WHERE id=?", arrayOf<Any>(id))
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
        categoryIcon = c.s("cemoji"),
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
            "SELECT IFNULL(c.name,'未分类') n, IFNULL(c.emoji,'other') em, SUM(t.amount) amt " +
                "FROM txn t LEFT JOIN category c ON c.id=t.category_id " +
                "WHERE t.kind=? AND t.date>=? AND t.date<? GROUP BY t.category_id ORDER BY amt DESC",
            arrayOf(kind, s.toString(), e.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(CatSum(c.getString(0), c.getString(1), c.getLong(2)))
        }
        out
    }

    /** 本月每日汇总，kind 区分支出/收入，返回 日 -> 金额（分） */
    suspend fun dailyExpense(key: String, kind: String = KIND_EXPENSE): Map<Int, Long> = withContext(Dispatchers.IO) {
        val s = Dates.monthStart(key)
        val e = Dates.monthEnd(key)
        val map = mutableMapOf<Int, Long>()
        rdb().rawQuery(
            "SELECT date, amount FROM txn WHERE kind=? AND date>=? AND date<?",
            arrayOf(kind, s.toString(), e.toString())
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

    // ---------------- 分类维护 ----------------

    suspend fun categoriesAll(): List<Category> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Category>()
        rdb().rawQuery(
            "SELECT id,name,kind,emoji FROM category ORDER BY kind, sort, id",
            null
        ).use { c ->
            while (c.moveToNext()) out.add(Category(c.l("id"), c.s("name"), c.s("kind"), c.s("emoji")))
        }
        out
    }

    /** 每个分类被多少笔流水引用 */
    suspend fun categoryUsage(): Map<Long, Int> = withContext(Dispatchers.IO) {
        val m = mutableMapOf<Long, Int>()
        rdb().rawQuery(
            "SELECT category_id, COUNT(*) FROM txn WHERE category_id IS NOT NULL GROUP BY category_id",
            null
        ).use { c ->
            while (c.moveToNext()) m[c.getLong(0)] = c.getInt(1)
        }
        m
    }

    /** 新增或修改分类；返回 null 表示成功，否则是错误文案 */
    suspend fun saveCategory(id: Long, name: String, kind: String, icon: String): String? =
        withContext(Dispatchers.IO) {
            val n = name.trim()
            if (n.isEmpty()) return@withContext "名字不能为空"
            if (n.length > 12) return@withContext "名字最多 12 个字"
            val dup = rdb().rawQuery(
                "SELECT COUNT(*) FROM category WHERE kind=? AND name=? AND id<>?",
                arrayOf(kind, n, id.toString())
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            if (dup > 0L) return@withContext "「$n」已经有了"
            val v = ContentValues().apply {
                put("name", n)
                put("kind", kind)
                put("emoji", icon.ifEmpty { BillParser.guessIcon(n, kind) })
            }
            if (id == 0L) {
                v.put("sort", nextSort("category", kind))
                wdb().insert("category", null, v)
            } else {
                wdb().update("category", v, "id=?", arrayOf(id.toString()))
            }
            null
        }

    /** 有流水在用就拒绝删除并返回提示；删除成功返回 null */
    suspend fun removeCategory(id: Long): String? = withContext(Dispatchers.IO) {
        val used = rdb().rawQuery(
            "SELECT COUNT(*) FROM txn WHERE category_id=?",
            arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
        if (used > 0L) return@withContext "有 $used 笔流水在用，先把它们改到别的分类"
        wdb().delete("category", "id=?", arrayOf(id.toString()))
        null
    }

    // ---------------- 外部账单导入 ----------------

    suspend fun planImport(o: ParseOutcome): ImportPlan = withContext(Dispatchers.IO) {
        // 按「指纹 -> 已有条数」比对，同一分钟两笔一模一样的账也能各留一份，
        // 而整份文件再导一次则全部判为重复
        val stored = mutableMapOf<String, Int>()
        rdb().rawQuery(
            "SELECT import_hash, COUNT(*) FROM txn WHERE import_hash IS NOT NULL GROUP BY import_hash",
            null
        ).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { stored[it] = c.getInt(1) }
        }
        // 手工记的账没有 import_hash 列，按字段实时算一份指纹，两者取较大值合并计数，
        // 保证「导出的 CSV 再导回来」对手工账和导入账都 100% 跳过
        val accMap = mutableMapOf<Long, String>()
        rdb().rawQuery("SELECT id,name FROM account", null).use { c ->
            while (c.moveToNext()) accMap[c.getLong(0)] = c.getString(1)
        }
        val computed = mutableMapOf<String, Int>()
        rdb().rawQuery("SELECT date,kind,amount,account_id,to_account_id,note FROM txn", null).use { c ->
            while (c.moveToNext()) {
                val d = c.getLong(0)
                val k = c.getString(1) ?: continue
                val amt = c.getLong(2)
                val an = accMap[c.getLong(3)] ?: ""
                val toId = c.isNull(4)
                val tan = if (toId) "" else (accMap[c.getLong(4)] ?: "")
                val nt = (c.getString(5) ?: "").trim()
                val h = BillParser.hashOf(d, k, amt, an.trim(), tan.trim(), nt)
                computed[h] = (computed[h] ?: 0) + 1
            }
        }
        val existing = mutableMapOf<String, Int>()
        (stored.keys + computed.keys).forEach { h ->
            existing[h] = maxOf(stored[h] ?: 0, computed[h] ?: 0)
        }
        val catKeys = mutableSetOf<String>()
        rdb().rawQuery("SELECT kind,name FROM category", null).use { c ->
            while (c.moveToNext()) catKeys.add(c.getString(0) + "|" + c.getString(1))
        }
        val accNames = mutableSetOf<String>()
        rdb().rawQuery("SELECT name FROM account", null).use { c ->
            while (c.moveToNext()) accNames.add(c.getString(0))
        }

        val fresh = mutableListOf<ImportRow>()
        val newCat = LinkedHashSet<Pair<String, String>>()
        val newAcc = LinkedHashSet<String>()
        val seen = mutableMapOf<String, Int>()
        var dup = 0
        for (r in o.rows) {
            val seq = (seen[r.hash] ?: 0) + 1
            seen[r.hash] = seq
            if ((existing[r.hash] ?: 0) >= seq) { dup++; continue }
            fresh.add(r)
            if (r.kind != KIND_TRANSFER && r.category.isNotEmpty() && (r.kind + "|" + r.category) !in catKeys) {
                catKeys.add(r.kind + "|" + r.category)
                newCat.add(r.category to r.kind)
            }
            if (r.account !in accNames) { accNames.add(r.account); newAcc.add(r.account) }
            if (r.toAccount.isNotEmpty() && r.toAccount !in accNames) {
                accNames.add(r.toAccount); newAcc.add(r.toAccount)
            }
        }
        val perMonth = LinkedHashMap<String, Int>()
        fresh.forEach { r ->
            val k = Dates.monthKey(r.date)
            perMonth[k] = (perMonth[k] ?: 0) + 1
        }
        ImportPlan(
            rows = fresh,
            dupCount = dup,
            newCategories = newCat.toList(),
            newAccounts = newAcc.toList(),
            badLines = o.badLines,
            encoding = o.encoding,
            delimiter = o.delimiter,
            monthly = perMonth.toList(),
            samples = o.samples
        )
    }

    /** 一个事务里补齐账户、分类，再写流水；返回实际写入条数 */
    suspend fun applyImport(plan: ImportPlan): Int = withContext(Dispatchers.IO) {
        val db = wdb()
        db.beginTransaction()
        try {
            val catId = mutableMapOf<String, Long>()
            db.rawQuery("SELECT id,kind,name FROM category", null).use { c ->
                while (c.moveToNext()) catId[c.getString(1) + "|" + c.getString(2)] = c.getLong(0)
            }
            plan.newCategories.forEach { (name, kind) ->
                val v = ContentValues().apply {
                    put("name", name)
                    put("kind", kind)
                    put("emoji", BillParser.guessIcon(name, kind))
                    put("sort", 500)
                }
                catId[kind + "|" + name] = db.insert("category", null, v)
            }
            val accId = mutableMapOf<String, Long>()
            db.rawQuery("SELECT id,name FROM account", null).use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(1)
                    if (accId[n] == null) accId[n] = c.getLong(0)
                }
            }
            plan.newAccounts.forEach { name ->
                val v = ContentValues().apply {
                    put("name", name)
                    put("type", BillParser.guessAccountType(name))
                    put("init_balance", 0L)
                    put("sort", 50)
                }
                accId[name] = db.insert("account", null, v)
            }
            var n = 0
            plan.rows.forEach { r ->
                val a = accId[r.account] ?: return@forEach
                val v = ContentValues().apply {
                    put("date", r.date)
                    put("kind", r.kind)
                    put("amount", r.amount)
                    put("account_id", a)
                    if (r.kind == KIND_TRANSFER) {
                        put("to_account_id", accId[r.toAccount] ?: a)
                    } else {
                        putNull("to_account_id")
                    }
                    val cid = if (r.kind == KIND_TRANSFER) null else catId[r.kind + "|" + r.category]
                    if (cid == null) putNull("category_id") else put("category_id", cid)
                    put("note", r.note)
                    put("import_hash", r.hash)
                }
                db.insert("txn", null, v)
                n++
            }
            db.setTransactionSuccessful()
            n
        } finally {
            db.endTransaction()
        }
    }

    suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        fun q(v: String): String {
            val clean = v.replace("\r", " ").replace("\n", " ")
            return if (clean.contains(',') || clean.contains('"')) "\"" + clean.replace("\"", "\"\"") + "\"" else clean
        }
        val sb = StringBuilder()
        sb.append("日期,类型,分类,金额(元),账户,目标账户,备注\n")
        rdb().rawQuery(
            baseTxnSql() + " ORDER BY t.date ASC, t.id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val row = mapTxn(c)
                sb.append(q(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.CHINA).format(java.util.Date(row.date)))).append(',')
                sb.append(q(kindLabel(row.kind))).append(',')
                sb.append(q(row.categoryName)).append(',')
                sb.append(String.format(Locale.CHINA, "%.2f", row.amount / 100.0)).append(',')
                sb.append(q(row.accountName)).append(',')
                sb.append(q(row.toAccountName)).append(',')
                sb.append(q(row.note ?: ""))
                sb.append('\n')
            }
        }
        sb.toString()
    }
}
