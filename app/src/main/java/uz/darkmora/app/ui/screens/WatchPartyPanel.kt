package uz.darkmora.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import uz.darkmora.app.data.W2gMemberItem
import uz.darkmora.app.data.W2gMessageItem
import uz.darkmora.app.ui.components.bounceClick
import uz.darkmora.app.ui.theme.PrimaryBlue
import uz.darkmora.app.ui.theme.PrimaryGlow
import uz.darkmora.app.ui.theme.RedBadge
import uz.darkmora.app.ui.theme.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

internal val PartyReactions = listOf("🔥", "😂", "❤️", "😱", "😭", "👏", "👍", "🤯")

private val NameTones = listOf(
    Color(0xFF7DD3FC), Color(0xFFFDA4AF), Color(0xFFA7F3D0),
    Color(0xFFFDE68A), Color(0xFFC4B5FD), Color(0xFFFDBA74)
)

private fun toneFor(clientId: String): Color = NameTones[abs(clientId.hashCode() % NameTones.size)]

private fun clockOf(seconds: Long): String =
    if (seconds <= 0L) "" else SimpleDateFormat("HH:mm", Locale.US).format(Date(seconds * 1000L))

/** Chat of a watch party: a full-height panel on the right, so the video stays visible. */
@Composable
internal fun WatchPartyPanel(
    roomCode: String,
    myId: String,
    isHost: Boolean,
    members: List<W2gMemberItem>,
    messages: List<W2gMessageItem>,
    input: String,
    onInputChange: (String) -> Unit,
    isSending: Boolean,
    onSend: () -> Unit,
    onReaction: (String) -> Unit,
    isRecording: Boolean,
    recordSeconds: Int,
    onMicClick: () -> Unit,
    onCancelRecording: () -> Unit,
    playingVoiceId: Int?,
    onVoiceClick: (W2gMessageItem) -> Unit,
    onShare: () -> Unit,
    onLeave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF0141A29), Color(0xF50B0E17))))
            .border(
                1.dp,
                Color(0x2EFFFFFF),
                RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)
            )
            // Keeps taps on the panel from reaching the player underneath.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${tr("Xona", "Room", "Комната")} $roomCode",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                val hostName = members.firstOrNull { it.isHost }?.name.orEmpty()
                Text(
                    text = when {
                        isHost -> tr("Videoni siz boshqarasiz", "You control the video", "Видео управляете вы")
                        hostName.isNotBlank() -> tr(
                            "Videoni $hostName boshqaradi",
                            "$hostName controls the video",
                            "Видео управляет $hostName"
                        )
                        else -> tr("Xona egasi hozir yo'q", "The host is away", "Хозяин комнаты не в сети")
                    },
                    color = Color(0xB3FFFFFF),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PanelIcon(Icons.Default.Share, tr("Ulashish", "Share", "Поделиться"), onClick = onShare)
            PanelIcon(Icons.Default.Logout, tr("Xonadan chiqish", "Leave room", "Выйти"), tint = RedBadge, onClick = onLeave)
            PanelIcon(Icons.Default.Close, tr("Yopish", "Close", "Закрыть"), onClick = onClose)
        }

        if (members.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(members, key = { it.clientId }) { member ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x1AFFFFFF))
                            .padding(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PartyAvatar(member.name, member.avatar, member.clientId, 22)
                        Text(
                            text = (if (member.isHost) "👑 " else "") + member.name,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        MessageList(
            messages = messages,
            myId = myId,
            playingVoiceId = playingVoiceId,
            onVoiceClick = onVoiceClick,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PartyReactions.forEach { emoji ->
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .bounceClick(scaleDown = 0.8f) { onReaction(emoji) }
                        .clip(CircleShape)
                        .background(Color(0x1AFFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(emoji, fontSize = 16.sp)
                }
            }
        }

        if (isRecording) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PanelIcon(
                    Icons.Default.DeleteOutline,
                    tr("Bekor qilish", "Cancel", "Отмена"),
                    onClick = onCancelRecording
                )
                Text(
                    text = "● ${tr("Yozilmoqda", "Recording", "Запись")} ${recordSeconds}/15 ${tr("s", "s", "с")}",
                    color = RedBadge,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                RoundAction(Icons.Default.Send, tr("Yuborish", "Send", "Отправить"), onClick = onMicClick)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { onInputChange(it.take(220)) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(PrimaryGlow),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier.weight(1f)
                ) { field ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x1FFFFFFF))
                            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(50))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                tr("Xabar yozing", "Message", "Сообщение"),
                                color = Color(0x88FFFFFF),
                                fontSize = 14.sp
                            )
                        }
                        field()
                    }
                }
                if (input.isBlank()) {
                    RoundAction(Icons.Default.Mic, tr("Ovozli xabar", "Voice message", "Голосовое"), onClick = onMicClick)
                } else {
                    RoundAction(
                        Icons.Default.Send,
                        tr("Yuborish", "Send", "Отправить"),
                        enabled = !isSending,
                        onClick = onSend
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageList(
    messages: List<W2gMessageItem>,
    myId: String,
    playingVoiceId: Int?,
    onVoiceClick: (W2gMessageItem) -> Unit,
    modifier: Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var unseen by remember { mutableIntStateOf(0) }
    var shownLastId by remember { mutableIntStateOf(0) }

    // Follows the conversation, unless the reader has scrolled up to older messages.
    LaunchedEffect(messages.lastOrNull()?.id) {
        val last = messages.lastOrNull() ?: return@LaunchedEffect
        val added = messages.count { it.id > shownLastId }
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        val wasAtEnd = lastVisible >= messages.lastIndex - added - 1
        if (shownLastId == 0) {
            listState.scrollToItem(messages.lastIndex)
        } else if (wasAtEnd || last.clientId == myId) {
            listState.animateScrollToItem(messages.lastIndex)
            unseen = 0
        } else {
            unseen += added
        }
        shownLastId = last.id
    }

    LaunchedEffect(listState.canScrollForward) {
        if (!listState.canScrollForward) unseen = 0
    }

    Box(modifier = modifier) {
        if (messages.isEmpty()) {
            Text(
                text = tr(
                    "Hali xabar yo'q. Birinchi bo'lib yozing!",
                    "No messages yet. Say hello!",
                    "Сообщений пока нет. Напишите первым!"
                ),
                color = Color(0x99FFFFFF),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(messages, key = { _, m -> m.id }) { index, message ->
                    val previous = messages.getOrNull(index - 1)
                    val startsGroup = previous == null ||
                        previous.clientId != message.clientId ||
                        previous.isReaction == 1
                    if (message.msgType == "system") {
                        Text(
                            text = message.text,
                            color = Color(0x99FFFFFF),
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        )
                    } else if (message.isReaction == 1) {
                        ReactionLine(message)
                    } else {
                        MessageBubble(
                            message = message,
                            isMine = message.clientId == myId,
                            startsGroup = startsGroup,
                            isPlaying = playingVoiceId == message.id,
                            onVoiceClick = { onVoiceClick(message) }
                        )
                    }
                }
            }
        }

        if (unseen > 0) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PrimaryBlue)
                    .clickable {
                        unseen = 0
                        scope.launch { listState.animateScrollToItem(messages.lastIndex) }
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$unseen ${tr("ta yangi", "new", "новых")}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ReactionLine(message: W2gMessageItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message.name,
            color = Color(0x99FFFFFF),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = message.text, fontSize = 18.sp)
    }
}

@Composable
private fun MessageBubble(
    message: W2gMessageItem,
    isMine: Boolean,
    startsGroup: Boolean,
    isPlaying: Boolean,
    onVoiceClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (startsGroup) 5.dp else 0.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isMine) {
            if (startsGroup) {
                PartyAvatar(message.name, message.avatar, message.clientId, 26)
            } else {
                Spacer(modifier = Modifier.width(26.dp))
            }
            Spacer(modifier = Modifier.width(7.dp))
        }
        Column(
            modifier = Modifier
                .widthIn(max = 230.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = if (!isMine && startsGroup) 5.dp else 16.dp,
                        topEnd = if (isMine && startsGroup) 5.dp else 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp
                    )
                )
                .background(if (isMine) PrimaryBlue else Color(0x24FFFFFF))
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!isMine && startsGroup) {
                Text(
                    text = message.name,
                    color = toneFor(message.clientId),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (message.msgType == "voice" && message.audioUrl.isNotBlank()) {
                Row(
                    modifier = Modifier.clickable(onClick = onVoiceClick),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x33FFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = tr("Ovozli xabar", "Voice message", "Голосовое"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${tr("Ovozli xabar", "Voice message", "Голосовое")} · ${max(1, message.duration.toInt())} ${tr("s", "s", "с")}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Text(text = message.text, color = Color.White, fontSize = 13.5.sp, lineHeight = 18.sp)
            }
            val time = remember(message.createdAt) { clockOf(message.createdAt) }
            if (time.isNotEmpty()) {
                Text(
                    text = time,
                    color = Color(0x99FFFFFF),
                    fontSize = 9.5.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun PartyAvatar(name: String, avatar: String, clientId: String, size: Int) {
    if (avatar.isNotBlank()) {
        AsyncImage(
            model = avatar,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(toneFor(clientId)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.take(1).uppercase(),
                color = Color(0xFF0B0E17),
                fontSize = (size * 0.45f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PanelIcon(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .bounceClick(onClick = onClick)
            .clip(CircleShape)
            .background(Color(0x1FFFFFFF)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RoundAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .bounceClick { if (enabled) onClick() }
            .clip(CircleShape)
            .background(if (enabled) PrimaryBlue else PrimaryBlue.copy(alpha = 0.4f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(19.dp))
    }
}

/** One reaction flying up over the video. */
@Composable
internal fun FlyingReaction(emoji: String, lane: Int, onEnd: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 2200, easing = LinearOutSlowInEasing))
        onEnd()
    }
    Text(
        text = emoji,
        fontSize = 34.sp,
        modifier = Modifier
            .padding(start = (lane * 38).dp)
            .graphicsLayer {
                val p = progress.value
                translationY = -190.dp.toPx() * p
                translationX = 14.dp.toPx() * kotlin.math.sin(p * 7f + lane)
                val s = if (p < 0.15f) 0.4f + 4f * p else 1f
                scaleX = s
                scaleY = s
                alpha = if (p > 0.7f) (1f - p) / 0.3f else 1f
            }
    )
}
