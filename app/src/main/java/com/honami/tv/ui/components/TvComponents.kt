package com.honami.tv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.honami.tv.data.model.MediaItem
import com.honami.tv.server.NetworkUtils
import com.honami.tv.ui.theme.CinemaColors

/**
 * Hardware-accelerated D-pad focusable poster card for 10-Foot TV UI.
 * Scales smoothly via graphicsLayer on RenderThread without triggering expensive recompositions.
 */
@Composable
fun TvPosterCard(
    title: String,
    posterUrl: String,
    badgeText: String = "",
    badgeColor: Color = CinemaColors.Accent,
    subtitle: String = "",
    rating: String = "",
    cardWidth: Dp = 152.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        label = "posterScale"
    )
    val shape = RoundedCornerShape(12.dp)
    val context = LocalContext.current

    Column(
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (isFocused) CinemaColors.SurfaceFocused else CinemaColors.Surface)
            .border(
                border = BorderStroke(
                    width = if (isFocused) 2.5.dp else 1.dp,
                    color = if (isFocused) CinemaColors.Accent else CinemaColors.Divider
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .background(Color(0xFF1B2436))
        ) {
            if (posterUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(posterUrl)
                        .size(300, 420) // Downsample strictly for Android 9.0 low-RAM safety
                        .crossfade(true)
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title.take(2),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = CinemaColors.TextSecondary
                    )
                }
            }

            // Bottom subtle gradient for badge legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC0B0F17))
                        )
                    )
            )

            if (rating.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC0B0F17))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = rating,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CinemaColors.Gold
                    )
                }
            }

            if (badgeText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.90f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF06121F),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 8.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                color = if (isFocused) Color.White else CinemaColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = CinemaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TvActionButton(
    text: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    selected: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 10.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        label = "btnScale"
    )
    val shape = RoundedCornerShape(10.dp)

    val bgColor = when {
        isFocused -> CinemaColors.Accent
        primary -> Color(0xFF0EA5E9)
        selected -> CinemaColors.AccentSoft
        else -> CinemaColors.Surface
    }
    val textColor = when {
        isFocused || primary -> Color(0xFF06121F)
        selected -> CinemaColors.Accent
        else -> CinemaColors.TextPrimary
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else if (selected) CinemaColors.Accent else CinemaColors.Divider,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TvNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)

    val bgColor = when {
        isFocused -> CinemaColors.Accent
        selected -> CinemaColors.AccentSoft
        else -> Color.Transparent
    }
    val contentColor = when {
        isFocused -> Color(0xFF06121F)
        selected -> CinemaColors.Accent
        else -> CinemaColors.TextSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(CinemaColors.NewGreen)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "$badgeCount",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF06121F)
                )
            }
        }
    }
}

@Composable
fun MediaHorizontalRow(
    title: String,
    subtitle: String = "",
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit
) {
    if (items.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(bottom = 12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)
        ) {
            items(items, key = { it.key }) { item ->
                TvPosterCard(
                    title = item.title,
                    posterUrl = item.posterUrl,
                    badgeText = item.remarks.ifBlank { item.typeName },
                    badgeColor = if (item.isDiscoveryOnly) CinemaColors.Gold else CinemaColors.Accent,
                    subtitle = item.sourceName,
                    rating = item.rating,
                    onClick = { onItemClick(item) }
                )
            }
        }
    }
}

@Composable
fun MediaPosterGrid(
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 152.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp, start = 4.dp, end = 4.dp),
        modifier = modifier
    ) {
        items(items, key = { it.key }) { item ->
            TvPosterCard(
                title = item.title,
                posterUrl = item.posterUrl,
                badgeText = item.remarks.ifBlank { item.typeName },
                badgeColor = if (item.isDiscoveryOnly) CinemaColors.Gold else CinemaColors.Accent,
                subtitle = listOf(item.year, item.area, item.sourceName)
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString(" · "),
                rating = item.rating,
                onClick = { onItemClick(item) }
            )
        }
    }
}

@Composable
fun QrCodeCard(
    url: String,
    title: String,
    hint: String,
    qrSize: Dp = 180.dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(url) { NetworkUtils.generateQrBitmap(url, 420) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CinemaColors.Surface)
            .border(1.dp, CinemaColors.Divider, RoundedCornerShape(14.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))
        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .padding(10.dp)
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "扫码连接手机助手",
                    modifier = Modifier.size(qrSize)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = url,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = CinemaColors.Accent
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = hint,
            fontSize = 13.sp,
            color = CinemaColors.TextSecondary
        )
    }
}

@Composable
fun EmptyStateHint(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = description, style = MaterialTheme.typography.bodyMedium)
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            TvActionButton(text = actionLabel, primary = true, onClick = onAction)
        }
    }
}
