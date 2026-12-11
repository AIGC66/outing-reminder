package com.nih.outingreminder

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.0 · 数据层：与 v1.x 完全一致的 SharedPreferences 键与 JSON 结构。
 * 这是覆盖安装后清单不丢的红线——键名、字段名一个字都不能改：
 *   PREFS = "outing_reminder"
 *   KEY_ITEMS = "items_json"：[{"name": "...", "checked": false, "cat": "随身必备"}]
 *   KEY_QUICK_EXTRA = "quick_extra_json"：["充电线", ...]
 *   其余开关/时间键见下方常量，与 v1.7 的 MainActivity 逐一核对过。
 */
object Store {
    const val PREFS = "outing_reminder"
    const val KEY_ITEMS = "items_json"
    const val KEY_REMINDER_ON = "reminder_on"
    const val KEY_HOUR = "reminder_hour"
    const val KEY_MINUTE = "reminder_minute"
    const val KEY_QUICK_EXTRA = "quick_extra_json"
    const val KEY_NOTIF_ASKED = "notif_asked"
    const val KEY_WIFI_ON = "wifi_watch_on"
    const val KEY_HOME_SSID = "wifi_home_ssid"
    const val KEY_WIFI_LAST_TRIGGER = "wifi_last_trigger"
    const val KEY_WIFI_RUNNING = "wifi_watch_running"
    const val KEY_WIFI_PERMS_ASKED = "wifi_perms_asked"
    const val KEY_UPDATE_LAST_CHECK = "update_last_check"

    const val EXTRA_SHOW_PAGE = "extra_show_page"
    const val PAGE_LIST = 0
    const val PAGE_REMINDER = 1

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadItems(ctx: Context): MutableList<Item> {
        val list = mutableListOf<Item>()
        try {
            val arr = JSONArray(prefs(ctx).getString(KEY_ITEMS, "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name", "")
                if (name.isNotBlank()) {
                    list.add(Item(name, o.optBoolean("checked", false), o.optString("cat", "")))
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveItems(ctx: Context, list: List<Item>) {
        try {
            val arr = JSONArray()
            for (it in list) {
                val o = JSONObject()
                o.put("name", it.name)
                o.put("checked", it.checked)
                o.put("cat", it.cat.ifEmpty { "" })
                arr.put(o)
            }
            prefs(ctx).edit().putString(KEY_ITEMS, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun loadQuickExtra(ctx: Context): MutableList<String> {
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(prefs(ctx).getString(KEY_QUICK_EXTRA, "[]"))
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty()) list.add(s)
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveQuickExtra(ctx: Context, list: List<String>) {
        try {
            val arr = JSONArray()
            for (s in list) arr.put(s)
            prefs(ctx).edit().putString(KEY_QUICK_EXTRA, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun countTotal(ctx: Context): Int = try {
        JSONArray(prefs(ctx).getString(KEY_ITEMS, "[]")).length()
    } catch (_: Exception) {
        0
    }

    fun countUnchecked(ctx: Context): Int {
        var n = 0
        try {
            val arr = JSONArray(prefs(ctx).getString(KEY_ITEMS, "[]"))
            for (i in 0 until arr.length()) {
                if (!arr.getJSONObject(i).optBoolean("checked", false)) n++
            }
        } catch (_: Exception) {
        }
        return n
    }
}

data class Item(var name: String, var checked: Boolean, var cat: String = "")

/** 分类（固定顺序）与名称映射；自定义物品默认“随身必备”——与 v1.7 完全一致。 */
val CATEGORIES = listOf("随身必备", "数码", "学习", "出行", "生活")

fun catIndex(cat: String): Int = CATEGORIES.indexOf(cat).takeIf { it >= 0 } ?: 0

fun categoryFor(name: String, stored: String): String {
    if (stored.isNotEmpty()) return stored
    return when (name) {
        "充电宝", "充电器", "充电线", "耳机", "笔记本电脑", "相机" -> "数码"
        "书包", "课本", "文具盒" -> "学习"
        "雨伞", "水杯", "口罩", "纸巾", "机票/车票", "零食" -> "出行"
        "换洗衣物", "洗漱包", "洗漱用品", "运动鞋", "运动服", "毛巾" -> "生活"
        else -> "随身必备"
    }
}

/** v1.7 · 分类淡彩（只用薄荷/天蓝/淡紫/蓝绿系） */
val CAT_BG = listOf(
    Color(0xFFD9F5E8), Color(0xFFDCEFFF), Color(0xFFE9E4FF), Color(0xFFD3EBFF), Color(0xFFDEF5E3)
)
val CAT_FG = listOf(
    Color(0xFF1F7A5C), Color(0xFF1D6FD1), Color(0xFF6A5AE0), Color(0xFF1668B5), Color(0xFF2E7D4F)
)

val TEMPLATES: Map<String, List<String>> = linkedMapOf(
    "上班" to listOf("手机", "钥匙", "钱包", "工牌", "充电宝", "雨伞", "水杯", "口罩"),
    "上学" to listOf("书包", "课本", "文具盒", "水杯", "饭卡", "钥匙", "手机", "雨伞"),
    "出差" to listOf("身份证", "手机", "充电器", "充电宝", "笔记本电脑", "换洗衣物", "洗漱包", "机票/车票"),
    "旅行" to listOf("身份证", "手机", "充电宝", "相机", "换洗衣物", "洗漱用品", "雨伞", "零食"),
    "运动" to listOf("运动鞋", "运动服", "水杯", "毛巾", "耳机", "手机"),
    "约会" to listOf("手机", "钱包", "钥匙", "口红", "香水", "纸巾", "充电宝")
)

val QUICK_ITEMS = listOf("手机", "钥匙", "钱包", "身份证", "雨伞", "充电宝", "耳机", "水杯", "口罩", "纸巾")

/** v1.7 酷安风格配色（v2.0 延续） */
object AppColors {
    val Bg = Color(0xFFEFF5FB)
    val Text = Color(0xFF24352D)
    val Muted = Color(0xFF82928A)
    val MutedDark = Color(0xFF5F7268)
    val Primary = Color(0xFF287D5A)
    val Mint = Color(0xFF2ED3A3)
    val Sky = Color(0xFF38BDF8)
    val Violet = Color(0xFF9A8CFF)
    val DeepGreen = Color(0xFF1E7A70)
    val Danger = Color(0xFFB3261E)
    /** 玻璃表面：白色约 55%（卡片）/ 50%（顶栏）/ 60%（导航），与 v1.7 一致 */
    val GlassCard = Color.White.copy(alpha = 0.55f)
    val GlassTop = Color.White.copy(alpha = 0.50f)
    val GlassNav = Color.White.copy(alpha = 0.60f)
    val GlassSheet = Color.White.copy(alpha = 0.85f)
}
