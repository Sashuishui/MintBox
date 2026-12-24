package com.mintbox.app.data

data class Account(
    val id: Long,
    val name: String,
    val type: String,
    val initBalance: Long,
    val note: String?,
    val archived: Boolean
)

data class AccountRow(val account: Account, val balance: Long)

data class Category(
    val id: Long,
    val name: String,
    val kind: String,
    val emoji: String
)

data class TxnRow(
    val id: Long,
    val date: Long,
    val kind: String,
    val amount: Long,
    val accountId: Long,
    val toAccountId: Long?,
    val categoryId: Long?,
    val note: String?,
    val categoryName: String,
    val categoryEmoji: String,
    val accountName: String,
    val toAccountName: String
)

data class CatSum(val name: String, val emoji: String, val amount: Long)

data class MonthStat(val expense: Long, val income: Long)

const val KIND_EXPENSE = "expense"
const val KIND_INCOME = "income"
const val KIND_TRANSFER = "transfer"

fun kindLabel(kind: String): String = when (kind) {
    KIND_EXPENSE -> "支出"
    KIND_INCOME -> "收入"
    else -> "转账"
}

fun accountEmoji(type: String): String = when (type) {
    "cash" -> "💵"
    "wechat" -> "💬"
    "alipay" -> "🔷"
    "bank" -> "💳"
    "credit" -> "🏦"
    else -> "🪙"
}

fun accountTypeLabel(type: String): String = when (type) {
    "cash" -> "现金"
    "wechat" -> "微信"
    "alipay" -> "支付宝"
    "bank" -> "储蓄卡"
    "credit" -> "信用卡"
    else -> "其他"
}
