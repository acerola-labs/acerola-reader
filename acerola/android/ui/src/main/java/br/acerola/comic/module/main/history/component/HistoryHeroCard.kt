package br.acerola.comic.module.main.history.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.acerola.comic.common.ux.Acerola
import br.acerola.comic.common.ux.component.Button
import br.acerola.comic.common.ux.modifier.lift
import br.acerola.comic.common.ux.theme.AcerolaExtendedTheme
import br.acerola.comic.common.ux.theme.AcerolaShapes
import br.acerola.comic.common.ux.theme.AcerolaTheme
import br.acerola.comic.common.ux.tokens.SizeTokens
import br.acerola.comic.common.ux.tokens.SpacingTokens
import br.acerola.comic.dto.ComicDto
import br.acerola.comic.dto.archive.ComicDirectoryDto
import br.acerola.comic.module.main.Main
import br.acerola.comic.ui.R
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

@Composable
fun Main.History.Component.HistoryHeroCard(
    comic: ComicDto,
    onClick: () -> Unit,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bannerUri = comic.directory.bannerUri ?: comic.directory.coverUri ?: comic.remoteInfo?.banner?.url
    val title = comic.remoteInfo?.title ?: comic.directory.name

    // Brand hero card: `rounded-card` art with a "most recent" pill, and a solid panel with the title and the primary action.
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = AcerolaShapes.Card,
        color = AcerolaExtendedTheme.colors.surface,
        modifier =
            modifier
                .fillMaxWidth()
                .height(SizeTokens.HistoryHeroHeight)
                .lift(AcerolaShapes.Card),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(context)
                            .data(bannerUri)
                            .memoryCacheKey("${bannerUri}_${comic.directory.lastModified}")
                            .diskCacheKey("${bannerUri}_${comic.directory.lastModified}")
                            .crossfade(true)
                            .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                Text(
                    text = stringResource(id = R.string.label_history_hero_most_recent),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AcerolaExtendedTheme.colors.foreground,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(SpacingTokens.Medium)
                            .background(color = AcerolaExtendedTheme.colors.card, shape = AcerolaShapes.Full)
                            .padding(horizontal = 10.dp, vertical = SpacingTokens.ExtraSmall),
                )
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(AcerolaExtendedTheme.colors.card)
                        .padding(SpacingTokens.Large),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Medium),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(color = AcerolaExtendedTheme.colors.foreground),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Acerola.Component.Button(
                    text = stringResource(id = R.string.label_history_hero_continue),
                    onClick = onContinueClick,
                    trailingIcon = Icons.Filled.PlayArrow,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                )
            }
        }
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryHeroCardPreview() {
    AcerolaTheme {
        Main.History.Component.HistoryHeroCard(
            comic =
                ComicDto(
                    directory =
                        ComicDirectoryDto(
                            id = 1L,
                            name = "Sample Comic",
                            path = "/path",
                            coverUri = null,
                            bannerUri = null,
                            lastModified = 0L,
                            archiveTemplateFk = null,
                        ),
                    category = null,
                    remoteInfo = null,
                ),
            onClick = {},
            onContinueClick = {},
        )
    }
}
