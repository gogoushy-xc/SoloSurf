package com.xichen.yoru.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xichen.yoru.data.FavoriteFolder
import com.xichen.yoru.ui.components.CircleIconButton
import com.xichen.yoru.ui.components.Pressable
import com.xichen.yoru.ui.theme.Noir
import com.xichen.yoru.ui.theme.Rhythm
import com.xichen.yoru.ui.theme.YoruType

/** 首页「常去目录」：横向滑动胶囊条，压缩首页纵向占用，单手拇指一划即达。 */
@Composable
internal fun QuickAccessSection(
    favorites: List<FavoriteFolder>,
    invalidIds: Set<String>,
    openingId: String?,
    onOpen: (FavoriteFolder) -> Unit,
    onRemove: (FavoriteFolder) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        favorites.forEach { fav ->
            FavoritePill(
                favorite = fav,
                invalid = invalidIds.contains(fav.id),
                opening = openingId == fav.id,
                onOpen = { onOpen(fav) },
                onRemove = { onRemove(fav) }
            )
        }
    }
}

@Composable
private fun FavoritePill(
    favorite: FavoriteFolder,
    invalid: Boolean,
    opening: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(Rhythm.CornerMedium)
    Row(
        Modifier
            .widthIn(min = 160.dp, max = 240.dp)
            .clip(shape)
            .background(Noir.Surface)
            .border(
                Rhythm.Hairline,
                if (invalid) Noir.Danger.copy(alpha = 0.45f) else Noir.Hairline,
                shape
            )
            .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pressable(onClick = onOpen, modifier = Modifier.weight(1f, fill = false)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = if (invalid) Noir.Danger else Noir.Champagne,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        favorite.label,
                        style = YoruType.T4.copy(
                            color = if (invalid) Noir.Bone40 else Noir.Bone
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            opening -> "正在打开…"
                            invalid -> "不可访问 · 重试"
                            else -> favorite.sourceLabel
                        },
                        style = YoruType.T1.copy(
                            color = if (invalid) Noir.Danger else Noir.Bone40
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        CircleIconButton(
            icon = Icons.Outlined.Close,
            contentDescription = "取消收藏",
            onClick = onRemove,
            size = 26.dp,
            iconSize = 13.dp,
            tint = Noir.Bone40
        )
    }
}
