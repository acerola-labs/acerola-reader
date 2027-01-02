package br.acerola.comic.module.main.remotelibrary.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import br.acerola.comic.common.state.SyncActionVisualState
import br.acerola.comic.common.ux.Acerola
import br.acerola.comic.common.ux.component.ImageCard
import br.acerola.comic.common.ux.component.action.SyncActionIcon
import br.acerola.comic.common.ux.theme.AcerolaExtendedTheme
import br.acerola.comic.common.ux.theme.AcerolaTheme
import br.acerola.comic.common.ux.tokens.SizeTokens
import br.acerola.comic.common.ux.tokens.SpacingTokens
import br.acerola.comic.module.main.Main
import br.acerola.comic.ui.R
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Size
import coil3.size.SizeResolver

/**
 * Grid item for a remote library comic — same visual composition as
 * [br.acerola.comic.module.main.home.component.ComicGridItem] (large 2:3 cover +
 * title/chapter count below), but without anything from [br.acerola.comic.dto.ComicDto]
 * (category, bookmark, rating, history) since a remote [br.acerola.comic.service.network.event.ComicSummary]
 * carries none of those fields. The whole card is the click target — requests the comic's pull
 * (`acerola/sync-comic/1`), with no separate action.
 */
@Composable
fun Main.RemoteLibrary.Component.RemoteComicGridItem(
    comicName: String,
    chapterCount: Int,
    coverPath: String?,
    syncState: SyncActionVisualState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val imageSize =
        with(density) {
            Size(
                width = SizeTokens.ComicCardWidth.toPx().toInt(),
                height = SizeTokens.ComicCardHeight.toPx().toInt(),
            )
        }

    val placeholderPainter =
        rememberAsyncImagePainter(
            model =
                ImageRequest
                    .Builder(context)
                    .data(data = R.raw.placeholder_comic)
                    .size(resolver = SizeResolver(imageSize))
                    .build(),
        )

    val coverPainter =
        rememberAsyncImagePainter(
            placeholder = placeholderPainter,
            fallback = placeholderPainter,
            error = placeholderPainter,
            model =
                ImageRequest
                    .Builder(context)
                    .data(data = coverPath)
                    .memoryCacheKey(coverPath)
                    .diskCacheKey(coverPath)
                    .size(resolver = SizeResolver(imageSize))
                    .build(),
        )

    Column(
        modifier = modifier.width(SizeTokens.ComicCardWidth),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio = 2f / 3f),
        ) {
            Acerola.Component.ImageCard(
                onClick = onClick,
                image = coverPainter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Small))

        Text(
            text = comicName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = SpacingTokens.ExtraSmall),
            color = AcerolaExtendedTheme.colors.foreground,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Black),
        )

        Spacer(modifier = Modifier.height(SpacingTokens.ExtraSmall))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.ExtraSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = AcerolaExtendedTheme.colors.mutedForeground,
                    modifier = Modifier.size(SizeTokens.IconExtraSmall),
                )
                Text(
                    text = chapterCount.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = AcerolaExtendedTheme.colors.mutedForeground,
                )
            }

            Acerola.Component.SyncActionIcon(
                state = syncState,
                containerSize = SizeTokens.ClickTargetSmall,
                iconSize = SizeTokens.IconSmall,
            ) {
                Icon(
                    imageVector = Icons.Default.Sync,
                    contentDescription = stringResource(id = R.string.action_sync_comic_with_peer),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SizeTokens.IconSmall),
                )
            }
        }
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RemoteComicGridItemPreview() {
    AcerolaTheme {
        Row {
            Main.RemoteLibrary.Component.RemoteComicGridItem(
                comicName = "Berserk",
                chapterCount = 42,
                coverPath = null,
                syncState = SyncActionVisualState.IDLE,
                onClick = {},
            )
            Main.RemoteLibrary.Component.RemoteComicGridItem(
                comicName = "Vinland Saga",
                chapterCount = 24,
                coverPath = null,
                syncState = SyncActionVisualState.LOADING,
                onClick = {},
            )
        }
    }
}
