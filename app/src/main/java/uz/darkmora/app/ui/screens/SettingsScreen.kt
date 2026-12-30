package uz.darkmora.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.darkmora.app.BuildConfig
import uz.darkmora.app.data.AppSettings
import uz.darkmora.app.data.AppStorage
import uz.darkmora.app.data.MotionStyle
import uz.darkmora.app.data.UserSessionManager
import uz.darkmora.app.data.WatchProgress
import uz.darkmora.app.ui.components.appear
import uz.darkmora.app.ui.components.bounceClick
import uz.darkmora.app.ui.motion.PageMotion
import uz.darkmora.app.ui.theme.*
import java.util.Locale

@Composable
fun SettingsScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { UserSessionManager(context) }

    var notificationsOn by remember { mutableStateOf(sessionManager.isNotificationsEnabled()) }
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var askClearHistory by remember { mutableStateOf(false) }
    var askReset by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheBytes = AppStorage.cacheSize(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .bounceClick(onClick = onBackClick)
                    .clip(CircleShape)
                    .background(BgCard)
                    .border(0.8.dp, CardBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = tr("Orqaga", "Back", "Назад"),
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = tr("Sozlamalar", "Settings", "Настройки"),
                color = TextPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ---------------------------------------------------------- Motion
            SettingsSection(tr("Sahifa animatsiyasi", "Page animation", "Анимация страниц"), 0) {
                MotionPreview()
                ChipRow(
                    options = listOf(
                        MotionStyle.SLIDE to tr("Silliq", "Slide", "Плавно"),
                        MotionStyle.DEPTH to tr("Chuqurlik", "Depth", "Глубина"),
                        MotionStyle.CUBE to tr("3D kub", "3D cube", "3D куб"),
                        MotionStyle.FADE to tr("Erish", "Fade", "Растворение"),
                        MotionStyle.NONE to tr("O'chiq", "Off", "Выкл")
                    ),
                    selected = AppSettings.motion,
                    onSelect = { AppSettings.motion = it }
                )
                AnimatedVisibility(visible = AppSettings.motion != MotionStyle.NONE) {
                    ChoiceRow(
                        icon = Icons.Outlined.Speed,
                        title = tr("Animatsiya tezligi", "Animation speed", "Скорость анимации"),
                        options = listOf(
                            0 to tr("Tez", "Fast", "Быстро"),
                            1 to tr("O'rtacha", "Normal", "Средне"),
                            2 to tr("Sekin", "Slow", "Медленно")
                        ),
                        selected = AppSettings.motionSpeed,
                        onSelect = { AppSettings.motionSpeed = it }
                    )
                }
            }

            // ------------------------------------------------------ Appearance
            SettingsSection(tr("Ko'rinish", "Appearance", "Внешний вид"), 1) {
                AccentRow()
                SettingsDivider()
                SwitchRow(
                    icon = Icons.Outlined.DarkMode,
                    title = tr("Tungi mavzu", "Dark theme", "Тёмная тема"),
                    checked = AppThemeState.isDark,
                    onChange = {
                        AppThemeState.isDark = it
                        sessionManager.setDarkMode(it)
                    }
                )
                AnimatedVisibility(visible = AppThemeState.isDark) {
                    SwitchRow(
                        icon = Icons.Outlined.Contrast,
                        title = tr("Haqiqiy qora", "Pure black", "Чистый чёрный"),
                        subtitle = tr(
                            "AMOLED ekranlarda batareyani tejaydi",
                            "Saves battery on AMOLED screens",
                            "Экономит заряд на AMOLED-экранах"
                        ),
                        checked = AppSettings.pureBlack,
                        onChange = { AppSettings.pureBlack = it }
                    )
                }
                SwitchRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = tr("Kirish animatsiyasi", "Launch animation", "Анимация запуска"),
                    subtitle = tr(
                        "Ilova ochilganda logotip chiqadi",
                        "Shows the logo when the app opens",
                        "Показывает логотип при запуске"
                    ),
                    checked = AppSettings.showIntro,
                    onChange = { AppSettings.showIntro = it }
                )
            }

            // ---------------------------------------------------------- Player
            SettingsSection(tr("Pleyer", "Player", "Плеер"), 2) {
                SwitchRow(
                    icon = Icons.Outlined.History,
                    title = tr("To'xtagan joydan davom etish", "Resume where you stopped", "Продолжать с места остановки"),
                    checked = AppSettings.resumePlayback,
                    onChange = { AppSettings.resumePlayback = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.SkipNext,
                    title = tr("Keyingi qismga avtomatik o'tish", "Play next episode automatically", "Автопереход к следующей серии"),
                    checked = AppSettings.autoNext,
                    onChange = { AppSettings.autoNext = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.FastForward,
                    title = tr("Introni o'zi o'tkazsin", "Skip intro automatically", "Пропускать опенинг автоматически"),
                    checked = AppSettings.autoSkipIntro,
                    onChange = { AppSettings.autoSkipIntro = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.FastForward,
                    title = tr("Outroni o'zi o'tkazsin", "Skip outro automatically", "Пропускать эндинг автоматически"),
                    checked = AppSettings.autoSkipOutro,
                    onChange = { AppSettings.autoSkipOutro = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    title = tr("Chiqqanda kichik oynaga o'tish", "Small window when leaving", "Мини-окно при выходе"),
                    checked = AppSettings.autoPip,
                    onChange = { AppSettings.autoPip = it }
                )
                SettingsDivider()
                ChoiceRow(
                    icon = Icons.Outlined.TouchApp,
                    title = tr("Ikki marta bosib o'tkazish", "Double-tap seek", "Перемотка двойным касанием"),
                    options = listOf(5, 10, 15, 30).map { it to "$it ${tr("s", "s", "с")}" },
                    selected = AppSettings.doubleTapSeconds,
                    onSelect = { AppSettings.doubleTapSeconds = it }
                )
                ChoiceRow(
                    icon = Icons.Outlined.SlowMotionVideo,
                    title = tr("Boshlang'ich tezlik", "Default speed", "Скорость по умолчанию"),
                    options = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).map { it to "${it}x" },
                    selected = AppSettings.defaultSpeed,
                    onSelect = { AppSettings.defaultSpeed = it }
                )
            }

            // ------------------------------------------------------ Watch chat
            SettingsSection(tr("Birga ko'rish chati", "Watch party chat", "Чат совместного просмотра"), 3) {
                SwitchRow(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = tr("Yangi xabarni video ustida ko'rsatish", "Show new messages over the video", "Новые сообщения поверх видео"),
                    checked = AppSettings.chatBanners,
                    onChange = { AppSettings.chatBanners = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.Mic,
                    title = tr("Ovozli xabarni o'zi eshittirsin", "Play voice messages automatically", "Автовоспроизведение голосовых"),
                    checked = AppSettings.chatVoiceAutoPlay,
                    onChange = { AppSettings.chatVoiceAutoPlay = it }
                )
            }

            // --------------------------------------------- Downloads and alerts
            SettingsSection(tr("Yuklash va bildirishnoma", "Downloads and alerts", "Загрузки и уведомления"), 4) {
                SwitchRow(
                    icon = Icons.Outlined.Wifi,
                    title = tr("Faqat Wi-Fi orqali yuklash", "Download on Wi-Fi only", "Загружать только по Wi-Fi"),
                    checked = AppSettings.downloadWifiOnly,
                    onChange = { AppSettings.downloadWifiOnly = it }
                )
                SwitchRow(
                    icon = Icons.Outlined.Notifications,
                    title = tr("Yangi qism bildirishnomalari", "New episode alerts", "Уведомления о новых сериях"),
                    checked = notificationsOn,
                    onChange = {
                        notificationsOn = it
                        sessionManager.setNotificationsEnabled(it)
                    }
                )
            }

            // --------------------------------------------------------- Storage
            SettingsSection(tr("Xotira va tarix", "Storage and history", "Память и история"), 5) {
                ActionRow(
                    icon = Icons.Outlined.CleaningServices,
                    title = tr("Keshni tozalash", "Clear cache", "Очистить кэш"),
                    subtitle = tr(
                        "Yuklab olingan qismlar o'chmaydi",
                        "Downloaded episodes are kept",
                        "Загруженные серии сохранятся"
                    ),
                    value = cacheBytes?.let { formatBytes(it) } ?: "…",
                    onClick = {
                        scope.launch {
                            AppStorage.clearCache(context)
                            cacheBytes = AppStorage.cacheSize(context)
                            Toast.makeText(
                                context,
                                tr("Kesh tozalandi", "Cache cleared", "Кэш очищен"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
                ActionRow(
                    icon = Icons.Outlined.DeleteSweep,
                    title = tr("Ko'rish tarixini tozalash", "Clear watch history", "Очистить историю просмотра"),
                    value = "${WatchProgress.entries.size}",
                    onClick = { if (WatchProgress.entries.isNotEmpty()) askClearHistory = true }
                )
                ActionRow(
                    icon = Icons.Outlined.RestartAlt,
                    title = tr("Sozlamalarni asliga qaytarish", "Reset settings", "Сбросить настройки"),
                    onClick = { askReset = true }
                )
            }

            Text(
                text = "DarkMora v${BuildConfig.VERSION_NAME}",
                color = TextDim,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }

    if (askClearHistory) {
        ConfirmDialog(
            title = tr("Tarix tozalansinmi?", "Clear history?", "Очистить историю?"),
            text = tr(
                "Barcha qismlarning to'xtagan joyi o'chadi.",
                "The saved position of every episode will be removed.",
                "Сохранённые места всех серий будут удалены."
            ),
            confirm = tr("Tozalash", "Clear", "Очистить"),
            onConfirm = { WatchProgress.clear() },
            onDismiss = { askClearHistory = false }
        )
    }

    if (askReset) {
        ConfirmDialog(
            title = tr("Sozlamalar qaytarilsinmi?", "Reset settings?", "Сбросить настройки?"),
            text = tr(
                "Animatsiya, rang, pleyer va chat sozlamalari boshlang'ich holatga qaytadi.",
                "Animation, colour, player and chat settings return to their defaults.",
                "Настройки анимации, цвета, плеера и чата вернутся к исходным."
            ),
            confirm = tr("Qaytarish", "Reset", "Сбросить"),
            onConfirm = { AppSettings.resetAll() },
            onDismiss = { askReset = false }
        )
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1024f) {
        String.format(Locale.US, "%.1f GB", mb / 1024f)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

/** Plays the chosen transition over and over between two small pages. */
@Composable
private fun MotionPreview() {
    var page by remember { mutableIntStateOf(0) }
    val style = AppSettings.motion
    val speed = AppSettings.motionSpeed

    LaunchedEffect(style, speed) {
        delay(250)
        page++
        while (true) {
            delay(1700)
            page++
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(176.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(BgDark)
                .border(1.5.dp, CardBorder, RoundedCornerShape(20.dp))
                .clipToBounds()
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = { PageMotion.enter() togetherWith PageMotion.exit() },
                label = "motionPreview"
            ) { index ->
                val tone = if (index % 2 == 0) PrimaryBlue else AccentViolet
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgSurface)
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(tone, tone.copy(alpha = 0.35f))))
                    )
                    repeat(4) { line ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (line % 2 == 0) 0.9f else 0.6f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(TextPrimary.copy(alpha = 0.14f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentRow() {
    Column(
        modifier = Modifier.padding(top = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RowLabel(Icons.Outlined.Palette, tr("Asosiy rang", "Accent colour", "Основной цвет"))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AccentPresets.forEachIndexed { index, preset ->
                val selected = AppSettings.accentIndex == index
                val ring by animateColorAsState(
                    targetValue = if (selected) TextPrimary else Color.Transparent,
                    animationSpec = tween(220),
                    label = "accentRing"
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .bounceClick { AppSettings.accentIndex = index }
                        .border(2.dp, ring, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(preset.glow, preset.main))),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = tr("Tanlangan", "Selected", "Выбрано"),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    index: Int,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.appear(index)) {
        Text(
            text = title,
            color = TextMuted,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(BgCard)
                .border(0.8.dp, CardBorder, RoundedCornerShape(22.dp)),
            content = content
        )
    }
}

@Composable
private fun RowLabel(icon: ImageVector, title: String) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(21.dp))
        Text(title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(21.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, color = TextMuted, fontSize = 12.sp)
            }
        }
        GlassSwitch(checked)
    }
}

@Composable
private fun GlassSwitch(checked: Boolean) {
    val track by animateColorAsState(
        targetValue = if (checked) PrimaryBlue else TextPrimary.copy(alpha = 0.14f),
        animationSpec = tween(220),
        label = "switchTrack"
    )
    val offset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "switchThumb"
    )
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(track)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = offset)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(21.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, color = TextMuted, fontSize = 12.sp)
            }
        }
        if (value != null) {
            Text(value, color = TextMuted, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        RowLabel(icon, title)
        ChipRow(options, selected, onSelect)
    }
}

@Composable
private fun <T> ChipRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val fill by animateColorAsState(
                targetValue = if (isSelected) PrimaryBlue else TextPrimary.copy(alpha = 0.07f),
                animationSpec = tween(220),
                label = "chipFill"
            )
            Text(
                text = label,
                color = if (isSelected) Color.White else TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .bounceClick { onSelect(value) }
                    .clip(RoundedCornerShape(50))
                    .background(fill)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(0.7.dp)
            .background(DividerTone)
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
        text = { Text(text, color = TextMuted, fontSize = 14.sp) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                Text(confirm, color = RedBadge, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Bekor qilish", "Cancel", "Отмена"), color = TextMuted)
            }
        }
    )
}
