package com.nih.outingreminder

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * v1.3 · 断开 WiFi 强提醒全屏弹窗。v2.0：Compose 重写，行为不变。
 * 锁屏亮屏弹出，进入即开始震动+响铃+闪光（AlertPlayer），直到用户点掉、
 * 或在弹窗里把未带项全部勾完（自动停掉三件套并显示“可以出门了”）为止。
 * 未带物品点一下直接勾选为已带，实时更新还差数，数据写回 SharedPreferences。
 */
class WifiAlertActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TEST = "extra_test"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { WifiAlertScreen() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 重新进入时再开始一次强提醒（Compose 侧用 key 重建处理）
        AlertPlayer.start(this)
    }

    override fun onBackPressed() {
        AlertPlayer.stop(this)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        AlertPlayer.stop(this)
    }
}

@androidx.compose.runtime.Composable
private fun WifiAlertScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val activity = ctx as WifiAlertActivity
    val itemList = remember { mutableStateListOf<Item>().apply { addAll(Store.loadItems(ctx)) } }
    var refreshTick by remember { mutableStateOf(0) }

    @Suppress("UNUSED_EXPRESSION")
    refreshTick
    val unchecked = itemList.filter { !it.checked }
    val total = itemList.size

    // 进入即开始强提醒三件套（首次组合时）
    androidx.compose.runtime.LaunchedEffect(Unit) {
        AlertPlayer.start(ctx)
    }

    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {  // v2.0.3 诊断：Kyant 全剥离
            GlowBackground()
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            BasicText(
                "出门前检查一下！",
                style = TextStyle(color = AppColors.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            )
            Spacer(Modifier.height(8.dp))
            if (unchecked.isEmpty()) {
                BasicText(
                    "✓ 全部带齐，可以出门了",
                    style = TextStyle(color = AppColors.Primary, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                )
            } else {
                BasicText(
                    "还差 ${unchecked.size} 样没带（共 $total 样）",
                    style = TextStyle(color = AppColors.Text, fontSize = 18.sp, textAlign = TextAlign.Center)
                )
            }
            Spacer(Modifier.height(20.dp))
            if (unchecked.isEmpty()) {
                // 全部带齐：自动停掉响铃/震动/闪光
                androidx.compose.runtime.LaunchedEffect(Unit) { AlertPlayer.stop(ctx) }
                GlassButton(
                    text = "知道了，出门吧",
                    onClick = { AlertPlayer.stop(ctx); activity.finish() },
                    primary = true
                )
            } else {
                LiquidGlassCard(backdrop = backdrop, modifier = Modifier.fillMaxWidth().weight(1f)) {
                    LazyColumn(
                        Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(unchecked) { item ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.9f))
                                    .clickable {
                                        item.checked = true
                                        Store.saveItems(ctx, itemList)
                                        refreshTick++
                                        if (itemList.none { !it.checked }) AlertPlayer.stop(ctx)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFDCE9F5)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText("○", style = TextStyle(color = AppColors.MutedDark, fontSize = 16.sp))
                                }
                                Spacer(Modifier.width(12.dp))
                                BasicText(
                                    item.name,
                                    style = TextStyle(color = AppColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton(
                        text = "都带齐了，知道了",
                        onClick = { AlertPlayer.stop(ctx); activity.finish() },
                        primary = true
                    )
                    GlassButton(
                        text = "打开清单",
                        onClick = {
                            AlertPlayer.stop(ctx)
                            val intent = Intent(ctx, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(Store.EXTRA_SHOW_PAGE, Store.PAGE_LIST)
                            }
                            ctx.startActivity(intent)
                            activity.finish()
                        },
                        primary = false
                    )
                }
            }
        }
    }
}
