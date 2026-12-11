package com.nih.outingreminder

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * v2.0 · 主界面：Jetpack Compose + Kyant Backdrop 原库。
 * 功能与 v1.7 完全一致（清单/模板/常用/进度/撤销/每日提醒/WiFi 强提醒/远程更新），
 * 只是 UI 从原生 XML/Java 重写为 Compose。持久化键与 JSON 结构见 Store.kt，
 * 与 v1.x 一字不差，覆盖安装后清单不丢。
 *
 * 玻璃结构（照抄 Kyant BackdropDemoScaffold）：背景层（光斑 + 滚动内容）挂
 * Modifier.layerBackdrop(backdrop)，顶栏/进度卡/底导航/FAB/弹窗用
 * Modifier.drawBackdrop(backdrop, …) 采样它。FAB 嵌在 72dp 底导航正中间，
 * 夹在清单/提醒之间（v1.6 的位置不变）。
 */
class MainActivity : ComponentActivity() {

    companion object {
        const val REQ_NOTIF = 1001
    }

    // 供 onResume 刷新提醒页 WiFi 一节
    var wifiTick by mutableStateOf(0)
        private set

    fun bumpWifiTick() {
        wifiTick++
    }

    /**
     * 闪退日志：万一再闪退，把堆栈写进“下载”文件夹里的“出门提醒-闪退日志.txt”，
     * 文件管理里能直接看到，发给我就能定位；同时也写一份到应用专属目录。
     * 写完后照常走系统默认的闪退流程。
     */
    private fun installCrashHandler(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val trace = buildString {
                    appendLine("出门物品提醒 闪退日志")
                    appendLine("机型：${Build.MODEL} Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("版本：2.0.1 (10)")
                    appendLine(
                        "时间：" + java.text.SimpleDateFormat(
                            "yyyy-MM-dd HH:mm:ss",
                            java.util.Locale.CHINA
                        ).format(java.util.Date())
                    )
                    appendLine()
                    appendLine(e.stackTraceToString())
                }
                val name = "出门提醒-闪退日志.txt"
                try {
                    java.io.File(ctx.getExternalFilesDir(null), name).writeText(trace)
                } catch (_: Exception) {
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        val uri = ctx.contentResolver.insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            values
                        )
                        if (uri != null) {
                            ctx.contentResolver.openOutputStream(uri)?.use {
                                it.write(trace.toByteArray())
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            } catch (_: Exception) {
            }
            prev?.uncaughtException(t, e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashHandler(this)
        super.onCreate(savedInstanceState)
        val startPage = intent?.getIntExtra(Store.EXTRA_SHOW_PAGE, Store.PAGE_LIST) ?: Store.PAGE_LIST
        setContent { OutingReminderApp(startPage = startPage) }
    }

    override fun onResume() {
        super.onResume()
        wifiTick++
    }

    fun openBatterySettings() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = android.net.Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "打不开系统设置，请手动在设置里找到本应用，关闭电池优化", Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** 弹窗状态 */
sealed interface SheetState {
    data object None : SheetState
    data class Add(val editItem: Item? = null) : SheetState
    data class Confirm(
        val title: String,
        val message: String,
        val listText: String?,
        val positiveText: String,
        val onConfirm: () -> Unit
    ) : SheetState

    data class UpdateAvailable(val info: UpdateChecker.UpdateInfo) : SheetState
    data class Downloading(val info: UpdateChecker.UpdateInfo, val percent: Int = 0) : SheetState
}

@Composable
fun OutingReminderApp(startPage: Int) {
    val ctx = LocalContext.current
    val activity = ctx as MainActivity
    val scope = rememberCoroutineScope()

    val items: SnapshotStateList<Item> = remember {
        mutableStateListOf<Item>().apply { addAll(Store.loadItems(ctx)) }
    }
    val quickExtra: SnapshotStateList<String> = remember {
        mutableStateListOf<String>().apply { addAll(Store.loadQuickExtra(ctx)) }
    }
    var page by remember { mutableStateOf(startPage) }
    var sheet by remember { mutableStateOf<SheetState>(SheetState.None) }
    var deletedItem by remember { mutableStateOf<Item?>(null) }
    var deletedPos by remember { mutableStateOf(-1) }
    var showUndo by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf("") }
    var updateVersionText by remember { mutableStateOf("") }
    var reminderTick by remember { mutableStateOf(0) }

    fun saveItems() = Store.saveItems(ctx, items)
    fun refreshReminder() { reminderTick++ }

    fun addItem(name: String, cat: String, toQuick: Boolean): Boolean {
        if (items.any { it.name == name }) {
            Toast.makeText(ctx, "清单里已经有「$name」了", Toast.LENGTH_SHORT).show()
            return false
        }
        items.add(Item(name, false, cat))
        saveItems()
        refreshReminder()
        if (toQuick && name !in QUICK_ITEMS && name !in quickExtra) {
            quickExtra.add(name)
            Store.saveQuickExtra(ctx, quickExtra)
            Toast.makeText(ctx, "已加入常用物品", Toast.LENGTH_SHORT).show()
        }
        return true
    }

    fun deleteItem(item: Item) {
        deletedItem = item
        deletedPos = items.indexOf(item)
        items.remove(item)
        saveItems()
        refreshReminder()
        showUndo = true
        scope.launch {
            delay(5000)
            showUndo = false
            deletedItem = null
        }
    }

    fun undoDelete() {
        val item = deletedItem ?: return
        val pos = deletedPos.coerceIn(0, items.size)
        items.add(pos, item)
        deletedItem = null
        deletedPos = -1
        showUndo = false
        saveItems()
        refreshReminder()
        Toast.makeText(ctx, "已恢复", Toast.LENGTH_SHORT).show()
    }

    fun showTemplateConfirm(scene: String) {
        val preset = TEMPLATES[scene] ?: return
        val toAdd = preset.filter { name -> items.none { it.name == name } }
        val dup = preset.filter { name -> items.any { it.name == name } }
        if (toAdd.isEmpty()) {
            Toast.makeText(ctx, "「$scene」模板里的物品都已在清单里了", Toast.LENGTH_SHORT).show()
            return
        }
        val listText = buildString {
            append("新增 ${toAdd.size} 项：").append(toAdd.joinToString("、"))
            if (dup.isNotEmpty()) append("\n已有 ${dup.size} 项将跳过：").append(dup.joinToString("、"))
        }
        sheet = SheetState.Confirm(
            title = "加载「$scene」模板？",
            message = "将合并到现有清单，不会清空已有物品。",
            listText = listText,
            positiveText = "加载"
        ) {
            for (name in toAdd) items.add(Item(name, false, categoryFor(name, "")))
            saveItems()
            refreshReminder()
            Toast.makeText(ctx, "已加载「$scene」模板，新增 ${toAdd.size} 项", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- 权限 ----
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) Toast.makeText(ctx, "你拒绝了通知权限，提醒将不会弹出。想收到提醒的话，去系统设置里打开本应用的通知权限即可。", Toast.LENGTH_LONG).show()
        else Toast.makeText(ctx, "通知已允许，到点会提醒你检查清单", Toast.LENGTH_SHORT).show()
    }
    val wifiPermsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        Toast.makeText(ctx, "已按当前权限开启：没给相机权限就不闪光，没给定位权限就对任意 WiFi 断开都提醒", Toast.LENGTH_LONG).show()
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = Store.prefs(ctx)
        if (prefs.getBoolean(Store.KEY_NOTIF_ASKED, false)) return
        prefs.edit().putBoolean(Store.KEY_NOTIF_ASKED, true).apply()
        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun saveReminder(on: Boolean, hour: Int, minute: Int) {
        Store.prefs(ctx).edit()
            .putBoolean(Store.KEY_REMINDER_ON, on)
            .putInt(Store.KEY_HOUR, hour)
            .putInt(Store.KEY_MINUTE, minute)
            .apply()
        if (on) {
            ReminderReceiver.schedule(ctx, hour, minute)
            requestNotifPermissionIfNeeded()
        } else {
            ReminderReceiver.cancel(ctx)
        }
        refreshReminder()
    }

    fun setWifiWatch(on: Boolean) {
        Store.prefs(ctx).edit().putBoolean(Store.KEY_WIFI_ON, on).apply()
        if (on) {
            val ssid = WifiWatchService.readSsid(ctx)
            if (!ssid.isNullOrEmpty() && Store.prefs(ctx).getString(Store.KEY_HOME_SSID, "").isNullOrEmpty()) {
                Store.prefs(ctx).edit().putString(Store.KEY_HOME_SSID, ssid).apply()
            }
            // 相机 / 定位 / 通知权限：只友好申请一次，拒绝也以降级模式运行
            val need = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) need.add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) need.add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
            ) need.add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (need.isNotEmpty()) {
                val prefs = Store.prefs(ctx)
                if (!prefs.getBoolean(Store.KEY_WIFI_PERMS_ASKED, false)) {
                    prefs.edit().putBoolean(Store.KEY_WIFI_PERMS_ASKED, true).apply()
                    wifiPermsLauncher.launch(need.toTypedArray())
                }
            }
            WifiWatchService.start(ctx)
        } else {
            WifiWatchService.stop(ctx)
            AlertPlayer.stop(ctx)
        }
        activity.bumpWifiTick()
    }

    // ---- 远程更新 ----
    fun checkForUpdate(manual: Boolean) {
        if (manual) updateStatus = "正在检查更新…"
        UpdateChecker.checkForUpdate(ctx, manual, object : UpdateChecker.CheckCallback {
            override fun onResult(info: UpdateChecker.UpdateInfo) {
                if (info.available) {
                    updateStatus = "发现新版本 ${info.versionName}（来自 ${info.source}）"
                    sheet = SheetState.UpdateAvailable(info)
                } else {
                    updateStatus = "已是最新版（${UpdateChecker.currentVersionName(ctx)}），上次检查：" +
                        SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date())
                    if (manual) Toast.makeText(ctx, "已是最新版", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(message: String) {
                updateStatus = "检查失败，请检查网络后稍后再试"
                if (manual) Toast.makeText(ctx, "检查失败，请检查网络后稍后再试", Toast.LENGTH_LONG).show()
            }
        })
    }

    fun startDownload(info: UpdateChecker.UpdateInfo) {
        sheet = SheetState.Downloading(info, 0)
        UpdateChecker.downloadApk(ctx, info, object : UpdateChecker.DownloadCallback {
            override fun onProgress(percent: Int) {
                sheet = SheetState.Downloading(info, percent)
            }

            override fun onDone(apkFile: java.io.File) {
                sheet = SheetState.None
                Toast.makeText(ctx, "下载完成，正在打开安装器…", Toast.LENGTH_SHORT).show()
                try {
                    UpdateChecker.installApk(ctx, apkFile)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "打不开安装器：${e.message}，请去系统设置里允许本应用“安装未知应用”后重试", Toast.LENGTH_LONG).show()
                }
            }

            override fun onError(message: String) {
                sheet = SheetState.None
                updateStatus = "下载失败：$message"
                Toast.makeText(ctx, "下载失败：$message", Toast.LENGTH_LONG).show()
            }
        })
    }

    // 每天打开自动检查一次
    LaunchedEffect(Unit) {
        updateVersionText = "当前版本：${UpdateChecker.currentVersionName(ctx)}（versionCode ${UpdateChecker.currentVersionCode(ctx)}）"
        val prefs = Store.prefs(ctx)
        val last = prefs.getLong(Store.KEY_UPDATE_LAST_CHECK, 0)
        val now = System.currentTimeMillis()
        if (now - last >= UpdateChecker.AUTO_CHECK_INTERVAL_MS) {
            prefs.edit().putLong(Store.KEY_UPDATE_LAST_CHECK, now).apply()
            checkForUpdate(false)
        }
    }

    val backdrop = rememberLayerBackdrop()
    val total = items.size
    val done = items.count { it.checked }
    val remaining = total - done

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour in 5..8 -> "早上好"
            hour < 12 -> "上午好"
            hour < 14 -> "中午好"
            hour < 18 -> "下午好"
            hour < 23 -> "晚上好"
            else -> "夜深了"
        }
    }
    val dateText = remember {
        val cal = Calendar.getInstance()
        val week = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
        "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 ${week[cal.get(Calendar.DAY_OF_WEEK) - 1]}"
    }

    Box(Modifier.fillMaxSize()) {
        // ---- Backdrop 内容层：光斑 + 滚动内容（玻璃采样的就是这一层）----
        Box(Modifier.layerBackdrop(backdrop).fillMaxSize()) {
            GlowBackground()
            if (page == Store.PAGE_LIST) {
                ListPage(
                    backdrop = backdrop,
                    itemList = items,
                    quickExtra = quickExtra,
                    total = total,
                    done = done,
                    remaining = remaining,
                    greeting = greeting,
                    dateText = dateText,
                    onToggle = { item ->
                        item.checked = !item.checked
                        saveItems()
                        refreshReminder()
                    },
                    onDelete = ::deleteItem,
                    onRename = { item -> sheet = SheetState.Add(editItem = item) },
                    onAddItem = ::addItem,
                    onTemplate = ::showTemplateConfirm,
                    onCheckAll = { items.forEach { it.checked = true }; saveItems(); refreshReminder() },
                    onUncheckAll = { items.forEach { it.checked = false }; saveItems(); refreshReminder() },
                    onClear = {
                        if (items.isEmpty()) {
                            Toast.makeText(ctx, "清单已经是空的", Toast.LENGTH_SHORT).show()
                        } else {
                            sheet = SheetState.Confirm(
                                title = "清空清单？",
                                message = "将删除清单里的全部物品，这个操作不能和单条删除一样撤销。确定要清空吗？",
                                listText = null,
                                positiveText = "清空清单"
                            ) { items.clear(); saveItems(); refreshReminder() }
                        }
                    }
                )
            } else {
                ReminderPage(
                    backdrop = backdrop,
                    reminderTick = reminderTick,
                    wifiTick = activity.wifiTick,
                    total = total,
                    done = done,
                    updateVersionText = updateVersionText,
                    updateStatus = updateStatus,
                    onSaveReminder = ::saveReminder,
                    onWifiWatch = ::setWifiWatch,
                    onWifiTest = {
                        if (!Store.prefs(ctx).getBoolean(Store.KEY_WIFI_ON, false)) {
                            Toast.makeText(ctx, "请先打开“出门主动提醒”开关", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(ctx, "正在触发一次测试强提醒，点“知道了”可以停掉", Toast.LENGTH_SHORT).show()
                            WifiWatchService.test(ctx)
                        }
                    },
                    onBattery = { activity.openBatterySettings() },
                    onCheckUpdate = { checkForUpdate(true) }
                )
            }
        }

        // ---- 顶栏玻璃（覆盖在内容之上）----
        LiquidGlassCard(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            cornerRadius = 24.dp,
            surfaceColor = AppColors.GlassTop
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    androidx.compose.foundation.text.BasicText(
                        greeting,
                        style = TextStyle(color = AppColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    )
                    androidx.compose.foundation.text.BasicText(
                        "$dateText · 出门前 30 秒，确认一遍",
                        style = TextStyle(color = AppColors.MutedDark, fontSize = 13.sp)
                    )
                }
                val prefs = Store.prefs(ctx)
                val h = prefs.getInt(Store.KEY_HOUR, 7)
                val m = prefs.getInt(Store.KEY_MINUTE, 30)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColors.Mint.copy(alpha = 0.18f))
                        .clickable { page = Store.PAGE_REMINDER }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    androidx.compose.foundation.text.BasicText(
                        String.format("%02d:%02d", h, m),
                        style = TextStyle(color = AppColors.Primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // ---- 撤销条（导航上方）----
        AnimatedVisibility(
            visible = showUndo,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF24352D))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.text.BasicText(
                    "已删除「${deletedItem?.name ?: ""}」",
                    style = TextStyle(color = Color.White, fontSize = 14.sp)
                )
                Spacer(Modifier.width(16.dp))
                androidx.compose.foundation.text.BasicText(
                    "撤销",
                    modifier = Modifier.clickable { undoDelete() },
                    style = TextStyle(color = AppColors.Mint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        // ---- 底部导航：清单 / + / 提醒（FAB 嵌在正中间）----
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            LiquidNavBar(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavTab(
                        label = "清单",
                        icon = "☰",
                        selected = page == Store.PAGE_LIST,
                        onClick = { page = Store.PAGE_LIST },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(72.dp))
                    NavTab(
                        label = "提醒",
                        icon = "◷",
                        selected = page == Store.PAGE_REMINDER,
                        onClick = { page = Store.PAGE_REMINDER },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            LiquidFab(
                backdrop = backdrop,
                onClick = { sheet = SheetState.Add() },
                modifier = Modifier.align(Alignment.Center)
            ) {
                androidx.compose.foundation.text.BasicText(
                    "+",
                    style = TextStyle(color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        // ---- 弹窗 ----
        when (val s = sheet) {
            is SheetState.Add -> AddItemSheet(
                backdrop = backdrop,
                editItem = s.editItem,
                items = items,
                quickExtra = quickExtra,
                onDismiss = { sheet = SheetState.None },
                onSave = { name, cat, toQuick ->
                    if (s.editItem != null) {
                        if (items.any { it !== s.editItem && it.name == name }) {
                            Toast.makeText(ctx, "清单里已经有「$name」了", Toast.LENGTH_SHORT).show()
                            false
                        } else {
                            s.editItem.name = name
                            s.editItem.cat = cat
                            saveItems()
                            refreshReminder()
                            Toast.makeText(ctx, "已重命名为「$name」", Toast.LENGTH_SHORT).show()
                            sheet = SheetState.None
                            true
                        }
                    } else {
                        if (addItem(name, cat, toQuick)) {
                            sheet = SheetState.None
                            true
                        } else false
                    }
                }
            )
            is SheetState.Confirm -> ConfirmSheet(
                backdrop = backdrop,
                title = s.title,
                message = s.message,
                listText = s.listText,
                positiveText = s.positiveText,
                onDismiss = { sheet = SheetState.None },
                onConfirm = { sheet = SheetState.None; s.onConfirm() }
            )
            is SheetState.UpdateAvailable -> ConfirmSheet(
                backdrop = backdrop,
                title = "发现新版本 ${s.info.versionName}",
                message = "有新版可以更新，更新内容见下方。点“立即更新”会下载新版 APK，下载完打开系统安装器，由你自己点“安装”。",
                listText = s.info.changelog.ifBlank { null },
                positiveText = "立即更新",
                onDismiss = { sheet = SheetState.None },
                onConfirm = { startDownload(s.info) }
            )
            is SheetState.Downloading -> DownloadSheet(
                backdrop = backdrop,
                info = s.info,
                percent = s.percent,
                onCancel = {
                    UpdateChecker.cancelDownload = true
                    sheet = SheetState.None
                }
            )
            SheetState.None -> {}
        }
    }
}

@Composable
private fun NavTab(
    label: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.foundation.text.BasicText(
            icon,
            style = TextStyle(
                color = if (selected) AppColors.Primary else AppColors.MutedDark,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        )
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = if (selected) AppColors.Primary else AppColors.MutedDark,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        )
    }
}

/** 清单页 */
@Composable
fun ListPage(
    backdrop: com.kyant.backdrop.Backdrop,
    itemList: SnapshotStateList<Item>,
    quickExtra: SnapshotStateList<String>,
    total: Int,
    done: Int,
    remaining: Int,
    greeting: String,
    dateText: String,
    onToggle: (Item) -> Unit,
    onDelete: (Item) -> Unit,
    onRename: (Item) -> Unit,
    onAddItem: (String, String, Boolean) -> Boolean,
    onTemplate: (String) -> Unit,
    onCheckAll: () -> Unit,
    onUncheckAll: () -> Unit,
    onClear: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 96.dp, bottom = 112.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 进度卡
        item {
            LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
                        ProgressRing(percent = if (total == 0) 0 else done * 100 / total, done = total > 0 && done == total)
                        androidx.compose.foundation.text.BasicText(
                            if (total == 0) "0%" else "${done * 100 / total}%",
                            style = TextStyle(color = AppColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        androidx.compose.foundation.text.BasicText(
                            "今日出门准备",
                            style = TextStyle(color = AppColors.Primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.foundation.text.BasicText(
                            when {
                                total == 0 -> "清单是空的"
                                done == total -> "✓ 可以出门了"
                                else -> "还差 $remaining 样没带"
                            },
                            style = TextStyle(color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.foundation.text.BasicText(
                            "已带 $done / 共 $total",
                            style = TextStyle(color = AppColors.MutedDark, fontSize = 14.sp)
                        )
                        androidx.compose.foundation.text.BasicText(
                            when {
                                total == 0 -> "出门前 30 秒，确认一遍"
                                done == total -> "东西都带齐了，放心出门吧"
                                else -> "还差 $remaining 样，检查一下再出门"
                            },
                            style = TextStyle(color = AppColors.MutedDark, fontSize = 13.sp)
                        )
                    }
                }
            }
        }
        // 场景模板
        item {
            SectionTitle("场景模板", "合并加载，不会清空已有物品")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                for (scene in TEMPLATES.keys) {
                    Chip(text = scene, onClick = { onTemplate(scene) })
                }
            }
        }
        // 常用物品
        item {
            SectionTitle("常用物品", "点一下即可添加")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                val allQuick = (QUICK_ITEMS + quickExtra).distinct()
                for (name in allQuick) {
                    val ci = catIndex(categoryFor(name, ""))
                    Chip(
                        text = name,
                        bg = CAT_BG[ci],
                        fg = CAT_FG[ci],
                        onClick = { onAddItem(name, categoryFor(name, ""), false) }
                    )
                }
            }
        }
        // 批量操作
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for ((label, action) in listOf("全部勾选" to onCheckAll, "全部取消" to onUncheckAll, "清空清单" to onClear)) {
                    androidx.compose.foundation.text.BasicText(
                        label,
                        modifier = Modifier.clickable { action() },
                        style = TextStyle(color = AppColors.Primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
        // 空态
        if (itemList.isEmpty()) {
            item {
                LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            "清单是空的，先加几样常带的东西吧",
                            style = TextStyle(color = AppColors.MutedDark, fontSize = 15.sp, textAlign = TextAlign.Center)
                        )
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.text.BasicText(
                            "加载「上班」模板",
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky)))
                                .clickable { onTemplate("上班") }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            style = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
        // 分组清单：未带在前、已带在后
        val groups = CATEGORIES.map { cat ->
            cat to itemList.filter { categoryFor(it.name, it.cat) == cat }
                .sortedBy { if (it.checked) 1 else 0 }
        }.filter { it.second.isNotEmpty() }
        for ((cat, group) in groups) {
            item {
                androidx.compose.foundation.text.BasicText(
                    "$cat · ${group.size}",
                    style = TextStyle(color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                )
            }
            items(group) { item ->
                ItemRow(item = item, onToggle = { onToggle(item) }, onDelete = { onDelete(item) }, onRename = { onRename(item) })
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, hint: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.text.BasicText(
            title,
            style = TextStyle(color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.width(8.dp))
        androidx.compose.foundation.text.BasicText(
            hint,
            style = TextStyle(color = AppColors.Muted, fontSize = 12.sp)
        )
    }
}

@Composable
fun Chip(
    text: String,
    onClick: () -> Unit,
    bg: Color = Color.White.copy(alpha = 0.75f),
    fg: Color = AppColors.Text
) {
    androidx.compose.foundation.text.BasicText(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        style = TextStyle(color = fg, fontSize = 14.sp)
    )
}

@Composable
private fun ItemRow(
    item: Item,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit
) {
    val ci = catIndex(categoryFor(item.name, item.cat))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.95f))
            .pointerInput(item) {
                detectTapGestures(onTap = { onToggle() }, onLongPress = { onRename() })
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 勾选圆
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (item.checked) Modifier.background(Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky)))
                    else Modifier.background(Color(0xFFDCE9F5))
                )
                .clickable { onToggle() },
            contentAlignment = Alignment.Center
        ) {
            if (item.checked) {
                androidx.compose.foundation.text.BasicText(
                    "✓",
                    style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // 分类图标圆（首字）
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(CAT_BG[ci]),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.text.BasicText(
                item.name.firstOrNull()?.toString() ?: "·",
                style = TextStyle(color = CAT_FG[ci], fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            androidx.compose.foundation.text.BasicText(
                item.name,
                style = TextStyle(
                    color = AppColors.Text.copy(alpha = if (item.checked) 0.55f else 1f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                )
            )
            androidx.compose.foundation.text.BasicText(
                categoryFor(item.name, item.cat),
                style = TextStyle(color = CAT_FG[ci].copy(alpha = if (item.checked) 0.55f else 1f), fontSize = 12.sp)
            )
        }
        androidx.compose.foundation.text.BasicText(
            "✎",
            modifier = Modifier
                .clickable { onRename() }
                .padding(8.dp),
            style = TextStyle(color = AppColors.MutedDark, fontSize = 18.sp)
        )
        androidx.compose.foundation.text.BasicText(
            "✕",
            modifier = Modifier
                .clickable { onDelete() }
                .padding(8.dp),
            style = TextStyle(color = AppColors.MutedDark, fontSize = 18.sp)
        )
    }
}
