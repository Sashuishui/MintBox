package com.mintbox.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class BookDb(ctx: Context) : SQLiteOpenHelper(ctx, "mintbox.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE account(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "type TEXT NOT NULL," +
                "init_balance INTEGER NOT NULL DEFAULT 0," +
                "note TEXT," +
                "sort INTEGER NOT NULL DEFAULT 0," +
                "archived INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE category(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "kind TEXT NOT NULL," +
                "emoji TEXT NOT NULL DEFAULT ''," +
                "sort INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE txn(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "date INTEGER NOT NULL," +
                "kind TEXT NOT NULL," +
                "amount INTEGER NOT NULL," +
                "account_id INTEGER NOT NULL," +
                "to_account_id INTEGER," +
                "category_id INTEGER," +
                "note TEXT," +
                "import_hash TEXT)"
        )
        db.execSQL("CREATE TABLE budget(month TEXT PRIMARY KEY, amount INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_txn_date ON txn(date)")
        db.execSQL("CREATE INDEX idx_txn_account ON txn(account_id)")
        db.execSQL("CREATE INDEX idx_txn_hash ON txn(import_hash)")
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 只做加法：绝不 DROP / 重建，老账本必须原样保留
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE txn ADD COLUMN import_hash TEXT")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_txn_hash ON txn(import_hash)")
        }
    }

    private fun seed(db: SQLiteDatabase) {
        val accounts = listOf(
            "现金" to "cash",
            "微信" to "wechat",
            "支付宝" to "alipay",
            "银行卡" to "bank"
        )
        accounts.forEachIndexed { i, p ->
            db.execSQL(
                "INSERT INTO account(name,type,init_balance,sort) VALUES(?,?,?,?)",
                arrayOf<Any>(p.first, p.second, 0L, i)
            )
        }
        val expenses = listOf(
            "餐饮" to "food", "交通" to "bus", "购物" to "shopping", "居住" to "home", "娱乐" to "game",
            "医疗" to "pill", "学习" to "book", "人情" to "gift", "通讯" to "phone", "其他" to "other"
        )
        expenses.forEachIndexed { i, p ->
            db.execSQL(
                "INSERT INTO category(name,kind,emoji,sort) VALUES(?,?,?,?)",
                arrayOf<Any>(p.first, KIND_EXPENSE, p.second, i)
            )
        }
        val incomes = listOf(
            "工资" to "salary", "奖金" to "bonus", "理财" to "invest", "兼职" to "parttime", "红包" to "redpacket",
            "其他" to "other"
        )
        incomes.forEachIndexed { i, p ->
            db.execSQL(
                "INSERT INTO category(name,kind,emoji,sort) VALUES(?,?,?,?)",
                arrayOf<Any>(p.first, KIND_INCOME, p.second, i)
            )
        }
    }
}
