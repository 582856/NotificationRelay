package com.zephyr.notificationrelay

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Settings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.*

class ModuleSettingsActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent {
            MiuixTheme(colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                SettingsHome()
            }
        }
    }

    @Composable private fun SettingsHome() {
        val pager = rememberPagerState { 2 }
        val scope = rememberCoroutineScope()
        fun navigate(page: Int) {
            scope.launch { pager.animateScrollToPage(page, animationSpec = tween(280)) }
        }
        BackHandler(enabled = pager.currentPage != 0 || pager.targetPage != 0) { navigate(0) }
        val colors = MiuixTheme.colorScheme
        val backdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
        val dark = isSystemInDarkTheme()
        val shape = RoundedCornerShape(30.dp)
        Box(Modifier.fillMaxSize().background(colors.background)) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop).drawWithCache {
                // Keep some detail behind the lens even on the short settings page.
                val radius = minOf(220.dp.toPx(), size.width * 0.48f)
                val y = size.height - 48.dp.toPx()
                val blue = Color(0xFF669BFF)
                val mint = Color(0xFF51CDBB)
                val left = Brush.radialGradient(listOf(blue.copy(alpha = if (dark) .28f else .25f), blue.copy(alpha = 0f)),
                    Offset(size.width / 2 - radius * .56f, y), radius.coerceAtLeast(1f))
                val right = Brush.radialGradient(listOf(mint.copy(alpha = if (dark) .22f else .19f), mint.copy(alpha = 0f)),
                    Offset(size.width / 2 + radius * .66f, y + radius * .15f), (radius * .9f).coerceAtLeast(1f))
                onDrawBehind { drawRect(left); drawRect(right) }
            }.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                HorizontalPager(state = pager, modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    verticalAlignment = Alignment.Top) { page ->
                    val about = page == 1
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 112.dp)) {
                        Text(if (about) "关于" else "跨设备通知设置", fontSize = 28.sp, modifier = Modifier.padding(vertical = 20.dp))
                        if (about) {
                            AboutContent()
                        } else Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            Column {
                                ArrowPreference(title = "普通消息浏览", onClick = { openMessages() })
                                DirectionSwitch("平板超级岛流转到手机", IslandPreferences.SEND)
                                DirectionSwitch("接收手机超级岛", IslandPreferences.RECEIVE)
                                if (BuildConfig.RELAY_DIAGNOSTICS) ArrowPreference(title = "入口诊断", onClick = {
                                    startActivity(Intent().setClassName(this@ModuleSettingsActivity, "com.zephyr.notificationrelay.DiagnosticsActivity"))
                                })
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                FloatingNavigationBar(color = Color.Transparent, cornerRadius = 30.dp, shadowElevation = 0.dp,
                    modifier = Modifier.drawBackdrop(backdrop = backdrop, shape = { shape },
                        effects = { blur(1.4.dp.toPx(), 1.4.dp.toPx()); lens(14.dp.toPx(), 10.dp.toPx()) },
                        highlight = { if (dark) Highlight.GlassStrokeMiddleDark else Highlight.GlassStrokeMiddleLight },
                        onDrawSurface = { drawRect(Color.White.copy(alpha = if (dark) 0.035f else 0.065f)) })) {
                    val tabWidth = 72.dp
                    FloatingNavigationBarItem(selected = pager.currentPage == 0, onClick = { navigate(0) },
                        modifier = Modifier.width(tabWidth), icon = MiuixIcons.Settings, label = "设置")
                    FloatingNavigationBarItem(selected = pager.currentPage == 1, onClick = { navigate(1) },
                        modifier = Modifier.width(tabWidth), icon = MiuixIcons.Info, label = "关于")
                }
            }
        }
    }

    @Composable private fun AboutContent() {
        Text("平板跨设备通知扩展", fontSize = 20.sp)
        Text("版本 ${BuildConfig.VERSION_NAME} · 由@枫彡开发", color = MiuixTheme.colorScheme.onSurfaceContainer.copy(alpha = .72f),
            fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp))
        val radius = 16.dp
        val colors = MiuixTheme.colorScheme
        val outline = lerp(colors.dividerLine, colors.onSurfaceContainer, .10f)
        Card(modifier = Modifier.fillMaxWidth().border(1.dp, outline, RoundedCornerShape(radius)),
            cornerRadius = radius, insideMargin = PaddingValues(0.dp)) {
            Column {
                BasicComponent(title = "普通消息流转", summary = "在普通消息浏览中管理订阅，用右上角的加号搜索并添加应用，长按可删除已添加的应用。")
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.dividerLine)
                BasicComponent(title = "通知图标与分组", summary = "状态栏按来源应用显示图标，同一应用的多条消息合并后保留设备互联角标。")
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.dividerLine)
                BasicComponent(title = "超级岛流转", summary = "发送和接收可单独开启。平板发往手机不限亮灭屏；手机发往平板时，平板需亮屏，手机锁屏亮屏时保留，连续解锁一分钟后撤回。局域网支持各应用的标准超级岛；跨网仅流转外卖类应用的超级岛。")
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = colors.dividerLine)
                BasicComponent(title = "游戏弹幕", summary = "在弹幕通知的应用管理中开启设备互联，可在游戏里看到流转消息及其来源。")
            }
        }
    }

    @Composable private fun DirectionSwitch(title: String, key: String) {
        var checked by remember(key) { mutableStateOf(IslandPreferences.read(this, key)) }
        SwitchPreference(title = title, checked = checked, onCheckedChange = { value ->
            IslandPreferences.write(this, key, value)
            checked = value
        })
    }
    private fun openMessages() {
        try {
            startActivity(Intent("com.milink.service.notification.SUBSCRIPTION_APP").setPackage("com.milink.service")
                .putExtra("zephyr_open_app_list", true))
        } catch (e: RuntimeException) {
            if (e !is ActivityNotFoundException && e !is SecurityException) throw e
            Toast.makeText(this, "无法打开跨设备通知设置", Toast.LENGTH_SHORT).show()
        }
    }
}
