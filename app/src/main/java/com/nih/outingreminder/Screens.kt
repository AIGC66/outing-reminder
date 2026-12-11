package com.nih.outingreminder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.TimePicker
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.Backdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v2.0 · 提醒页 + 弹窗（Compose + Kyant 玻璃）。
 * 提醒页内容与 v1.7 完全一致：当前时间大字 + 开关 + 时间选择器 + 通知/精确闹钟
 * 说明；WiFi 强提醒一节（开关/测试/电池优化/状态）；关于与更新一节。
 */

/** 提醒页 */
@Composable
fun ReminderPage(
    backdrop: Backdrop,
    reminderTick: Int,
    wifiTick: Int,
    total: Int,
    done: Int,
    updateVersionText: String,
    updateStatus: String,
    onSaveReminder: (Boolean, Int, Int) -> Unit,
    onWifiWatch: (Boolean) -> Unit,
    onWifiTest: () -> Unit,
    onBattery: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    val ctx = LocalContext.current
    // reminderTick 变化时重读一次（开关/时间改动后刷新）
    @Suppress("UNUSED_EXPRESSION")
    reminderTick
    val prefs = Store.prefs(ctx)
    val reminderOn = prefs.getBoolean(Store.KEY_REMINDER_ON, false)
    val hour = prefs.getInt(Store.KEY_HOUR, 7)
    val minute = prefs.getInt(Store.KEY_MINUTE, 30)

    // WiFi 一节：wifiTick 变化时重读
    @Suppress("UNUSED_EXPRESSION")
    wifiTick
    val wifiOn = prefs.getBoolean(Store.KEY_WIFI_ON, false)
    val wifiRunning = prefs.getBoolean(Store.KEY_WIFI_RUNNING, false)
    val homeSsid = prefs.getString(Store.KEY_HOME_SSID, "") ?: ""
    val lastTrigger = prefs.getLong(Store.KEY_WIFI_LAST_TRIGGER, 0)
    val currentSsid = WifiWatchService.readSsid(ctx)
    val locGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val camGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
        ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 96.dp, bottom = 112.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    BasicText(
                        "每日出门提醒",
                        style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    )
                    BasicText(
                        "每天按时提醒你检查清单",
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 13.sp)
                    )
                    Spacer(Modifier.height(12.dp))
                    BasicText(
                        String.format("%02d:%02d", hour, minute),
                        style = TextStyle(color = AppColors.Text, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            if (reminderOn) "提醒已开启，每天 %02d:%02d 提醒你检查物品".format(hour, minute)
                            else "提醒未开启（打开开关后，每天按设定时间提醒）",
                            modifier = Modifier.weight(1f),
                            style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                        )
                        LiquidToggle(
                            checked = reminderOn,
                            onCheckedChange = { onSaveReminder(it, hour, minute) },
                            backdrop = backdrop
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    // 时间选择器：直接嵌原生 TimePicker，行为与 v1.x 完全一致
                    AndroidView(
                        factory = { c ->
                            TimePicker(c).apply {
                                setIs24HourView(true)
                                setHour(hour)
                                setMinute(minute)
                                setOnTimeChangedListener { _, h, m ->
                                    onSaveReminder(
                                        Store.prefs(c).getBoolean(Store.KEY_REMINDER_ON, false), h, m
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    BasicText(
                        if (total == 0) "今天的清单还是空的"
                        else "今天的清单：已带 $done / 共 $total",
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                    )
                    BasicText(
                        "如果系统没有给精确闹钟权限，提醒可能晚几分钟弹出，不影响使用；可以在系统设置里打开“闹钟和提醒”权限。",
                        style = TextStyle(color = AppColors.Muted, fontSize = 12.sp)
                    )
                }
            }
        }
        item {
            LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    BasicText(
                        "出门主动提醒（断开 WiFi）",
                        style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    )
                    BasicText(
                        "断开 WiFi 时震动 + 响铃 + 闪光，强弹窗提醒你检查物品",
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 13.sp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            if (wifiOn) {
                                if (wifiRunning) "守护运行中：断开 WiFi 时会强提醒你检查物品"
                                else "已开启，守护正在启动…（若一直显示这句，请检查后台运行权限）"
                            } else "已关闭：断开 WiFi 时不会提醒",
                            modifier = Modifier.weight(1f),
                            style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                        )
                        LiquidToggle(checked = wifiOn, onCheckedChange = onWifiWatch, backdrop = backdrop)
                    }
                    Spacer(Modifier.height(8.dp))
                    BasicText("当前 WiFi：${currentSsid ?: "未连接或读不到（未给定位权限时读不到）"}", style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp))
                    BasicText("家里 WiFi：${if (homeSsid.isEmpty()) "未识别（将对任意 WiFi 断开都提醒）" else homeSsid}", style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp))
                    BasicText(
                        if (lastTrigger == 0L) "最近一次触发：还没有触发过"
                        else "最近一次触发：" + SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(lastTrigger)),
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                    )
                    BasicText(
                        "当前模式：" + (if (locGranted) "只在断开家里 WiFi 时提醒" else "任意 WiFi 断开都提醒（未给定位权限，识别不了家里 WiFi）") +
                            "；闪光：" + (if (camGranted) "已允许" else "未允许，触发时只震动+响铃"),
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassButton(text = "测试一下强提醒", onClick = onWifiTest, primary = true)
                        GlassButton(text = "电池优化设置", onClick = onBattery, primary = false)
                    }
                }
            }
        }
        item {
            LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    BasicText(
                        "关于与更新",
                        style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(8.dp))
                    BasicText(updateVersionText, style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp))
                    if (updateStatus.isNotEmpty()) {
                        BasicText(updateStatus, style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp))
                    }
                    Spacer(Modifier.height(12.dp))
                    GlassButton(text = "检查更新", onClick = onCheckUpdate, primary = true)
                }
            }
        }
    }
}

@Composable
fun GlassButton(text: String, onClick: () -> Unit, primary: Boolean) {
    BasicText(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (primary) Modifier.background(Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky)))
                else Modifier.background(Color.White.copy(alpha = 0.75f))
            )
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 11.dp),
        style = TextStyle(
            color = if (primary) Color.White else AppColors.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    )
}

/** 底部弹窗外壳：遮罩 + 玻璃片 */
@Composable
private fun SheetShell(
    backdrop: Backdrop,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable { onDismiss() }
        )
        LiquidGlassCard(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            cornerRadius = 28.dp,
            surfaceColor = AppColors.GlassSheet
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFD9E6F2))
                        .align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

@Composable
private fun SheetButtons(
    positiveText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassButton(text = "取消", onClick = onDismiss, primary = false)
        GlassButton(text = positiveText, onClick = onConfirm, primary = true)
    }
}

/** 添加 / 重命名物品弹窗 */
@Composable
fun AddItemSheet(
    backdrop: Backdrop,
    editItem: Item?,
    items: SnapshotStateList<Item>,
    quickExtra: SnapshotStateList<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Boolean
) {
    val isRename = editItem != null
    var name by remember { mutableStateOf(editItem?.name ?: "") }
    var selectedCat by remember { mutableStateOf(if (isRename) categoryFor(editItem!!.name, editItem.cat) else CATEGORIES[0]) }
    var toQuick by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val allQuick = remember { (QUICK_ITEMS + quickExtra).distinct() }

    SheetShell(backdrop = backdrop, onDismiss = onDismiss) {
        BasicText(
            if (isRename) "重命名" else "添加物品",
            style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = name,
            onValueChange = { name = it; error = "" },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.9f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            textStyle = TextStyle(color = AppColors.Text, fontSize = 17.sp),
            singleLine = true,
            decorationBox = { inner ->
                if (name.isEmpty()) BasicText(
                    "输入物品名称，例如：充电线",
                    style = TextStyle(color = AppColors.Muted, fontSize = 17.sp)
                )
                inner()
            }
        )
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            BasicText(error, style = TextStyle(color = AppColors.Danger, fontSize = 13.sp))
        }
        Spacer(Modifier.height(12.dp))
        BasicText("分类", style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp, fontWeight = FontWeight.Bold))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            for (cat in CATEGORIES) {
                val sel = cat == selectedCat
                BasicText(
                    cat,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .then(
                            if (sel) Modifier.background(Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky)))
                            else Modifier.background(Color.White.copy(alpha = 0.75f))
                        )
                        .clickable { selectedCat = cat }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    style = TextStyle(
                        color = if (sel) Color.White else AppColors.Text,
                        fontSize = 14.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                    )
                )
            }
        }
        if (!isRename) {
            Spacer(Modifier.height(12.dp))
            BasicText("常用物品，点一下填入", style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp, fontWeight = FontWeight.Bold))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                for (q in allQuick) {
                    Chip(text = q, onClick = { name = q; error = "" })
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { toQuick = !toQuick }
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (toQuick) AppColors.Mint else Color(0xFFDCE9F5))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    BasicText("✓", style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.width(8.dp))
                BasicText("同时加入常用物品，下次一键添加", style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp))
            }
        }
        Spacer(Modifier.height(16.dp))
        SheetButtons(
            positiveText = if (isRename) "保存" else "添加",
            onDismiss = onDismiss,
            onConfirm = {
                val trimmed = name.trim()
                if (trimmed.isEmpty()) {
                    error = "请先输入物品名称"
                } else {
                    if (!onSave(trimmed, selectedCat, toQuick)) {
                        error = "清单里已经有「$trimmed」了"
                    }
                }
            }
        )
    }
}

/** 通用确认弹窗（模板确认 / 清空 / 发现新版） */
@Composable
fun ConfirmSheet(
    backdrop: Backdrop,
    title: String,
    message: String,
    listText: String?,
    positiveText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    SheetShell(backdrop = backdrop, onDismiss = onDismiss) {
        BasicText(title, style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        BasicText(message, style = TextStyle(color = AppColors.MutedDark, fontSize = 15.sp))
        if (!listText.isNullOrEmpty()) {
            Spacer(Modifier.height(8.dp))
            BasicText(listText, style = TextStyle(color = AppColors.Text, fontSize = 15.sp))
        }
        Spacer(Modifier.height(16.dp))
        SheetButtons(positiveText = positiveText, onDismiss = onDismiss, onConfirm = onConfirm)
    }
}

/** 下载进度弹窗 */
@Composable
fun DownloadSheet(
    backdrop: Backdrop,
    info: UpdateChecker.UpdateInfo,
    percent: Int,
    onCancel: () -> Unit
) {
    SheetShell(backdrop = backdrop, onDismiss = {}) {
        BasicText("正在下载新版…", style = TextStyle(color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        BasicText("正在下载 v${info.versionName}，请保持网络畅通", style = TextStyle(color = AppColors.MutedDark, fontSize = 15.sp))
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFDCE9F5))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction = percent / 100f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky)))
            )
        }
        Spacer(Modifier.height(8.dp))
        BasicText("$percent%", style = TextStyle(color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(16.dp))
        GlassButton(text = "取消下载", onClick = onCancel, primary = false)
    }
}
