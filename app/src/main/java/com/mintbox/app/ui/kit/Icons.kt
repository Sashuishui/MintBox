package com.mintbox.app.ui.kit

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsSubway
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RiceBowl
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.DragHandle

/**
 * 全应用图标：统一取自开源的 Material Icons（Apache-2.0），不再用 emoji。
 *
 * 分类图标在数据库里存的是**图标 key**（如 `food`）；v2.1 及以前存的是 emoji，
 * [categoryIcon] 会把旧值映射到语义相近的 key，所以老账本的分类图标不会丢。
 */
object AppIcons {
    // 导航与通用
    val back = Icons.AutoMirrored.Filled.KeyboardArrowLeft
    val chevron = Icons.AutoMirrored.Filled.KeyboardArrowRight
    val chevronRight = Icons.Filled.ChevronRight
    val add = Icons.Filled.Add
    val check = Icons.Filled.Check
    val close = Icons.Filled.Close
    val drag = Icons.Filled.DragHandle
    val more = Icons.Filled.MoreVert
    val moreHoriz = Icons.Filled.MoreHoriz
    val search = Icons.Filled.Search
    val refresh = Icons.Filled.Refresh
    val settings = Icons.Filled.Settings
    val tune = Icons.Filled.Tune
    val edit = Icons.Filled.Edit
    val delete = Icons.Filled.DeleteOutline
    val pause = Icons.Filled.Pause
    val play = Icons.Filled.PlayArrow
    val grid = Icons.Filled.GridView
    val history = Icons.Filled.History
    val openInNew = Icons.Filled.OpenInNew
    val link = Icons.Filled.Link

    // 底部导航
    val tabBook = Icons.Filled.ReceiptLong
    val tabDownload = Icons.Filled.Download
    val tabTools = Icons.Filled.Apps
    val tabMine = Icons.Filled.Person

    // 我的页面二级菜单
    val ledger = Icons.Filled.AccountBalanceWallet
    val config = Icons.Filled.Tune
    val update = Icons.Filled.SystemUpdateAlt
    val about = Icons.Filled.Info
    val guide = Icons.Filled.Description
    val shield = Icons.Filled.VerifiedUser
    val policy = Icons.Filled.Policy
    val palette = Icons.Filled.Palette
    val code = Icons.Filled.Code
    val cookie = Icons.Filled.Cookie

    // 记账
    val stats = Icons.Filled.PieChart
    val trend = Icons.Filled.ShowChart
    val accounts = Icons.Filled.AccountBalanceWallet
    val bills = Icons.Filled.ReceiptLong
    val importBill = Icons.Filled.Upload
    val exportBill = Icons.Filled.Download
    val categories = Icons.Filled.Folder
    val transfer = Icons.Filled.SwapHoriz

    // 下载
    val video = Icons.Filled.Videocam
    val image = Icons.Filled.Image
    val audio = Icons.Filled.MusicNote
    val book = Icons.Filled.MenuBook
    val cloud = Icons.Filled.CloudDownload
    val folder = Icons.Filled.FolderOpen
    val proxy = Icons.Filled.Wifi

    // 工具箱
    val qr = Icons.Filled.QrCode
    val unit = Icons.Filled.Straighten
    val media = Icons.Filled.PermMedia
    val date = Icons.Filled.DateRange
    val text = Icons.Filled.TextFields
    val loan = Icons.Filled.Calculate
    val fuel = Icons.Filled.LocalGasStation
    val bmi = Icons.Filled.MonitorWeight
    val dice = Icons.Filled.Casino

    // 状态
    val info = Icons.Filled.Info
    val warning = Icons.Filled.Warning
    val error = Icons.Filled.ErrorOutline
    val empty = Icons.Filled.Inbox
}

/** 分类图标 key → 矢量图标；[CategoryIconKeys] 就是分类编辑页的图标选择器 */
private val CategoryIconMap: Map<String, ImageVector> = mapOf(
    // 餐饮
    "food" to Icons.Filled.Restaurant,
    "grain" to Icons.Filled.RiceBowl,
    "veg" to Icons.Filled.Eco,
    "dessert" to Icons.Filled.Cake,
    "drink" to Icons.Filled.LocalBar,
    "coffee" to Icons.Filled.LocalCafe,
    "grocery" to Icons.Filled.ShoppingCart,
    // 交通
    "bus" to Icons.Filled.DirectionsBus,
    "taxi" to Icons.Filled.LocalTaxi,
    "subway" to Icons.Filled.DirectionsSubway,
    "fuel" to Icons.Filled.LocalGasStation,
    "parking" to Icons.Filled.LocalParking,
    "bike" to Icons.Filled.PedalBike,
    "flight" to Icons.Filled.Flight,
    "hotel" to Icons.Filled.Hotel,
    "car" to Icons.Filled.DirectionsCar,
    // 购物
    "shopping" to Icons.Filled.ShoppingBag,
    "daily" to Icons.Filled.CleaningServices,
    "clothes" to Icons.Filled.Checkroom,
    "beauty" to Icons.Filled.Spa,
    "jewelry" to Icons.Filled.Diamond,
    "package" to Icons.Filled.Inventory2,
    // 居住
    "home" to Icons.Filled.Home,
    "power" to Icons.Filled.Bolt,
    "gas" to Icons.Filled.Whatshot,
    "water" to Icons.Filled.WaterDrop,
    "building" to Icons.Filled.Apartment,
    "phone" to Icons.Filled.Smartphone,
    "internet" to Icons.Filled.Wifi,
    // 医疗与学习
    "pill" to Icons.Filled.Medication,
    "hospital" to Icons.Filled.LocalHospital,
    "health" to Icons.Filled.HealthAndSafety,
    "book" to Icons.Filled.MenuBook,
    "school" to Icons.Filled.School,
    "computer" to Icons.Filled.Computer,
    "office" to Icons.Filled.Folder,
    // 娱乐与人情
    "game" to Icons.Filled.SportsEsports,
    "movie" to Icons.Filled.Movie,
    "music" to Icons.Filled.MusicNote,
    "gift" to Icons.Filled.CardGiftcard,
    "redpacket" to Icons.Filled.Redeem,
    "social" to Icons.Filled.Groups,
    "pet" to Icons.Filled.Pets,
    // 收入
    "salary" to Icons.Filled.Payments,
    "bonus" to Icons.Filled.EmojiEvents,
    "invest" to Icons.Filled.TrendingUp,
    "parttime" to Icons.Filled.Work,
    "refund" to Icons.AutoMirrored.Filled.Undo,
    "transfer" to Icons.Filled.SwapHoriz,
    "coin" to Icons.Filled.MonetizationOn,
    // 其他
    "receipt" to Icons.Filled.ReceiptLong,
    "tag" to Icons.Filled.Label,
    "other" to Icons.Filled.MoreHoriz
)

/** 分类编辑页可选的图标 key（顺序即展示顺序） */
val CategoryIconKeys: List<String> = CategoryIconMap.keys.toList()

/** v2.1 及以前存进数据库的 emoji → 图标 key（老账本兼容） */
private val LegacyEmojiKeys: Map<String, String> = mapOf(
    "🍜" to "food", "🍚" to "grain", "🥬" to "veg", "🍎" to "veg", "🍪" to "dessert",
    "🥤" to "drink", "☕" to "coffee", "🍱" to "food", "🥟" to "food", "🥡" to "food", "🍲" to "food",
    "🚌" to "bus", "🚕" to "taxi", "🚇" to "subway", "⛽" to "fuel", "🅿️" to "parking",
    "🚲" to "bike", "✈️" to "flight", "🏨" to "hotel", "🚗" to "car",
    "🛍️" to "shopping", "🧴" to "daily", "👕" to "clothes", "👟" to "clothes", "💄" to "beauty",
    "💍" to "jewelry", "🛒" to "grocery", "📦" to "package",
    "🏠" to "home", "💡" to "power", "🔥" to "gas", "💧" to "water", "🧹" to "daily",
    "🏢" to "building", "📱" to "phone", "🌐" to "internet", "📶" to "internet",
    "💊" to "pill", "🏥" to "hospital", "📚" to "book", "🎓" to "school",
    "🎮" to "game", "🎬" to "movie", "🎵" to "music", "🎁" to "gift", "🧧" to "redpacket", "🤝" to "social",
    "🐾" to "pet", "🐱" to "pet", "🐶" to "pet", "💻" to "computer", "🗂" to "office", "🧾" to "receipt",
    "💰" to "salary", "📈" to "invest", "🎉" to "bonus", "↩️" to "refund", "🔁" to "transfer",
    "🪙" to "coin", "⋯" to "other", "🍃" to "other", "🏷️" to "tag", "🧰" to "other"
)

/** 分类图标：key、旧的 emoji、认不出的值都能拿到一个图标 */
fun categoryIcon(stored: String): ImageVector =
    CategoryIconMap[stored]
        ?: CategoryIconMap[LegacyEmojiKeys[stored]]
        ?: Icons.Filled.Label

/** 账户类型图标 */
fun accountIcon(type: String): ImageVector = when (type) {
    "cash" -> Icons.Filled.Payments
    "wechat" -> Icons.Filled.Chat
    "alipay" -> Icons.Filled.AccountBalanceWallet
    "bank" -> Icons.Filled.AccountBalance
    "credit" -> Icons.Filled.CreditCard
    else -> Icons.Filled.Wallet
}
