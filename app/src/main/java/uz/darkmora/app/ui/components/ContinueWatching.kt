package uz.darkmora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import uz.darkmora.app.data.WatchEntry
import uz.darkmora.app.ui.theme.*

/** Unfinished episodes, newest first. A tap goes straight back into the video. */
@Composable
fun ContinueWatchingRow(
    entries: List<WatchEntry>,
    onPlay: (WatchEntry) -> Unit,
    onRemove: (WatchEntry) -> Unit
) {
    Column {
        SectionHeader(title = tr("Ko'rishni davom ettirish", "Continue watching", "Продолжить просмотр"))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.slug }) { index, entry ->
                ContinueCard(
                    entry = entry,
                    onPlay = { onPlay(entry) },
                    onRemove = { onRemove(entry) },
                    modifier = Modifier
                        .animateItem()
                        .appear(index)
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(
    entry: WatchEntry,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .width(236.dp)
            .height(134.dp)
            .bounceClick(onClick = onPlay)
            .clip(shape)
            .background(BgCard)
            .border(0.8.dp, CardBorder, shape)
    ) {
        AsyncImage(
            model = entry.poster,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x330A0B10), Color(0xE60A0B10))))
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(42.dp)
                .clip(CircleShape)
                .background(Color(0x66000000))
                .border(1.dp, Color(0x59FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = tr("Ro'yxatdan olib tashlash", "Remove", "Убрать"),
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(38.dp)
                .bounceClick(onClick = onRemove)
                .padding(10.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = entry.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val minutesLeft = ((entry.durationMs - entry.positionMs) / 60_000L).coerceAtLeast(1L)
            Text(
                text = "${entry.ep}-${tr("qism", "ep", "сер.")} · $minutesLeft ${tr("daqiqa qoldi", "min left", "мин осталось")}",
                color = Color(0xCCFFFFFF),
                fontSize = 11.sp,
                maxLines = 1
            )
            WatchBar(fraction = entry.fraction, track = Color(0x40FFFFFF))
        }
    }
}

@Composable
fun WatchBar(fraction: Float, track: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(50))
            .background(track)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(PrimaryBlue)
        )
    }
}
