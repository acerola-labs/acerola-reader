package br.acerola.comic.module.main.common.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.acerola.comic.common.ux.Acerola
import br.acerola.comic.common.ux.component.AdaptiveSheet
import br.acerola.comic.common.ux.component.Badge
import br.acerola.comic.common.ux.component.ButtonVariant
import br.acerola.comic.common.ux.component.Dialog
import br.acerola.comic.common.ux.component.DialogButton
import br.acerola.comic.common.ux.component.OptionRow
import br.acerola.comic.common.ux.component.SheetHeader
import br.acerola.comic.common.ux.component.Tone
import br.acerola.comic.common.ux.component.action.ActionListItem
import br.acerola.comic.common.ux.theme.AcerolaExtendedTheme
import br.acerola.comic.common.ux.theme.AcerolaShapes
import br.acerola.comic.common.ux.theme.AcerolaTheme
import br.acerola.comic.common.ux.tokens.SpacingTokens
import br.acerola.comic.dto.ComicDto
import br.acerola.comic.dto.archive.ComicDirectoryDto
import br.acerola.comic.dto.metadata.category.CategoryDto
import br.acerola.comic.module.main.Main
import br.acerola.comic.module.main.sync.state.PairedPeer
import br.acerola.comic.pattern.metadata.ComicStatus
import br.acerola.comic.service.SyncDirection
import br.acerola.comic.ui.R
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

@Composable
fun Main.Common.Component.ComicActionsSheet(
    comic: ComicDto,
    categories: List<CategoryDto>,
    onHide: () -> Unit,
    onDelete: () -> Unit,
    onClearMetadata: () -> Unit,
    onBookmark: (categoryId: Long?) -> Unit,
    onDismiss: () -> Unit,
    pairedPeers: List<PairedPeer> = emptyList(),
    onLoadPairedPeers: () -> Unit = {},
    onSyncWithPeer: (peerId: String, direction: SyncDirection) -> Unit = { _, _ -> },
) {
    var showCategorySheet by remember { mutableStateOf(false) }
    var showHideDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showClearMetadataDialog by remember { mutableStateOf(false) }
    var showPeerPicker by remember { mutableStateOf(false) }
    var pendingDirection by remember { mutableStateOf(SyncDirection.PUSH) }

    val title = comic.remoteInfo?.title ?: comic.directory.name
    val currentCategoryName = comic.category?.name

    val context = LocalContext.current
    val coverUri = comic.directory.coverUri ?: comic.directory.bannerUri

    val metaLine =
        listOfNotNull(
            comic.remoteInfo
                ?.authors
                ?.name
                ?.takeIf { it.isNotBlank() },
            comic.remoteInfo
                ?.year
                ?.takeIf { it > 0 }
                ?.toString(),
            comic.remoteInfo?.status?.takeIf { it.isNotBlank() }?.let {
                stringResource(id = ComicStatus.fromRawValue(it).stringRes)
            },
        ).joinToString(separator = " • ")
    val genres = comic.remoteInfo?.genre.orEmpty()

    Acerola.Component.AdaptiveSheet(
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.Huge, vertical = SpacingTokens.Small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Large),
        ) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(context)
                        .data(data = coverUri)
                        .memoryCacheKey("${coverUri}_${comic.directory.lastModified}")
                        .diskCacheKey("${coverUri}_${comic.directory.lastModified}")
                        .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .width(56.dp)
                        .height(84.dp)
                        .clip(AcerolaShapes.Inner)
                        .background(AcerolaExtendedTheme.colors.surface),
            )

            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AcerolaExtendedTheme.colors.foreground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = AcerolaExtendedTheme.colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (currentCategoryName != null || genres.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        if (currentCategoryName != null) {
                            Acerola.Component.Badge(text = currentCategoryName, tone = Tone.Primary)
                        }
                        genres.forEach { genre -> Acerola.Component.Badge(text = genre.name) }
                    }
                }
            }
        }

        // Same menu as the desktop's comic action dialog: plain rows on the sheet, the risky
        // ones in `destructive`.
        Column(
            modifier = Modifier.padding(horizontal = SpacingTokens.Medium, vertical = SpacingTokens.Medium),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall),
        ) {
            Acerola.Component.ActionListItem(
                icon = if (comic.category != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                title = stringResource(id = R.string.action_bookmark),
                subtitle = currentCategoryName ?: stringResource(id = R.string.label_no_bookmark),
                onClick = { showCategorySheet = true },
            )
            Acerola.Component.ActionListItem(
                icon = if (comic.directory.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                title = stringResource(id = if (comic.directory.hidden) R.string.action_unhide else R.string.action_hide),
                subtitle = stringResource(id = if (comic.directory.hidden) R.string.description_unhide else R.string.description_hide),
                onClick = { showHideDialog = true },
            )
            Acerola.Component.ActionListItem(
                icon = Icons.Rounded.CloudUpload,
                title = stringResource(id = R.string.action_sync_comic_push_title),
                subtitle = stringResource(id = R.string.description_sync_comic_with_peer),
                onClick = {
                    onLoadPairedPeers()
                    pendingDirection = SyncDirection.PUSH
                    showPeerPicker = true
                },
            )
            Acerola.Component.ActionListItem(
                icon = Icons.Rounded.CloudDownload,
                title = stringResource(id = R.string.action_sync_comic_pull_title),
                subtitle = stringResource(id = R.string.description_sync_comic_with_peer),
                onClick = {
                    onLoadPairedPeers()
                    pendingDirection = SyncDirection.PULL
                    showPeerPicker = true
                },
            )
            Acerola.Component.ActionListItem(
                icon = Icons.Rounded.LayersClear,
                title = stringResource(id = R.string.action_clear_metadata),
                subtitle = stringResource(id = R.string.description_clear_metadata),
                onClick = { showClearMetadataDialog = true },
                tone = Tone.Destructive,
            )
            Acerola.Component.ActionListItem(
                icon = Icons.Rounded.Delete,
                title = stringResource(id = R.string.action_delete),
                subtitle = stringResource(id = R.string.description_delete),
                onClick = { showDeleteDialog = true },
                tone = Tone.Destructive,
            )
        }

        Spacer(modifier = Modifier.navigationBarsPadding())
    }

    if (showCategorySheet) {
        ComicCategorySheet(
            categories = categories,
            selectedCategoryId = comic.category?.id,
            onSelect = { categoryId ->
                onBookmark(categoryId)
                showCategorySheet = false
                onDismiss()
            },
            onDismiss = { showCategorySheet = false },
        )
    }

    if (showHideDialog) {
        Acerola.Component.Dialog(
            show = true,
            onDismiss = { showHideDialog = false },
            title =
                stringResource(
                    id = if (comic.directory.hidden) R.string.dialog_unhide_title else R.string.dialog_hide_title,
                ),
            confirmButtonContent = {
                Acerola.Component.DialogButton(
                    text =
                        stringResource(
                            id = if (comic.directory.hidden) R.string.action_unhide else R.string.action_hide,
                        ),
                    onClick = {
                        showHideDialog = false
                        onHide()
                        onDismiss()
                    },
                )
            },
            dismissButtonContent = {
                Acerola.Component.DialogButton(
                    text = stringResource(id = R.string.action_cancel),
                    onClick = { showHideDialog = false },
                )
            },
            content = {
                Text(
                    text =
                        stringResource(
                            id = if (comic.directory.hidden) R.string.dialog_unhide_message else R.string.dialog_hide_message,
                        ),
                )
            },
        )
    }

    if (showDeleteDialog) {
        Acerola.Component.Dialog(
            show = true,
            onDismiss = { showDeleteDialog = false },
            title = stringResource(id = R.string.dialog_delete_title),
            confirmButtonContent = {
                Acerola.Component.DialogButton(
                    text = stringResource(id = R.string.action_delete),
                    onClick = {
                        onDelete()
                        showDeleteDialog = false
                        onDismiss()
                    },
                    variant = ButtonVariant.Destructive,
                )
            },
            dismissButtonContent = {
                Acerola.Component.DialogButton(
                    text = stringResource(id = R.string.action_cancel),
                    onClick = { showDeleteDialog = false },
                )
            },
            content = { Text(text = stringResource(id = R.string.dialog_delete_message)) },
        )
    }

    if (showClearMetadataDialog) {
        Acerola.Component.Dialog(
            show = true,
            onDismiss = { showClearMetadataDialog = false },
            title = stringResource(id = R.string.dialog_clear_metadata_title),
            confirmButtonContent = {
                Acerola.Component.DialogButton(
                    text = stringResource(id = R.string.action_comic_preferences_clear),
                    onClick = {
                        onClearMetadata()
                        showClearMetadataDialog = false
                        onDismiss()
                    },
                    variant = ButtonVariant.Destructive,
                )
            },
            dismissButtonContent = {
                Acerola.Component.DialogButton(
                    text = stringResource(id = R.string.action_cancel),
                    onClick = { showClearMetadataDialog = false },
                )
            },
            content = { Text(text = stringResource(id = R.string.dialog_clear_metadata_message)) },
        )
    }

    if (showPeerPicker) {
        Main.Common.Component.PeerPickerSheet(
            peers = pairedPeers,
            onSelect = { peerId ->
                showPeerPicker = false
                onSyncWithPeer(peerId, pendingDirection)
                onDismiss()
            },
            onDismiss = { showPeerPicker = false },
        )
    }
}

@Composable
fun Main.Common.Component.ComicCategorySheet(
    categories: List<CategoryDto>,
    selectedCategoryId: Long?,
    onSelect: (categoryId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    Acerola.Component.AdaptiveSheet(
        onDismissRequest = onDismiss,
        isScrollable = false,
    ) {
        Acerola.Component.SheetHeader(title = stringResource(id = R.string.title_comic_category))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = SpacingTokens.Large, vertical = SpacingTokens.Small),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall),
        ) {
            item {
                Acerola.Component.OptionRow(
                    label = stringResource(id = R.string.label_category_none_selected),
                    selected = selectedCategoryId == null,
                    onClick = { onSelect(null) },
                    icon = Icons.Rounded.BookmarkBorder,
                )
            }

            items(items = categories) { category ->
                CategoryOption(
                    name = category.name,
                    color = Color(category.color),
                    selected = selectedCategoryId == category.id,
                    onClick = { onSelect(category.id) },
                )
            }
        }

        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
fun Main.Common.Component.BatchComicCategorySheet(
    categories: List<CategoryDto>,
    categoryCounts: Map<Long, Int>,
    totalSelectedCount: Int,
    onSelectCategory: (categoryId: Long) -> Unit,
    onRemoveCategory: () -> Unit,
    onDismiss: () -> Unit,
) {
    Acerola.Component.AdaptiveSheet(
        onDismissRequest = onDismiss,
        isScrollable = false,
    ) {
        Acerola.Component.SheetHeader(title = stringResource(id = R.string.title_comic_category))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = SpacingTokens.Large, vertical = SpacingTokens.Small),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.ExtraSmall),
        ) {
            item {
                Acerola.Component.OptionRow(
                    label = stringResource(id = R.string.action_remove_bookmark),
                    selected = false,
                    onClick = onRemoveCategory,
                    icon = Icons.Rounded.BookmarkBorder,
                )
            }

            items(items = categories) { category ->
                val count = categoryCounts[category.id] ?: 0
                val state =
                    when {
                        totalSelectedCount > 0 && count == totalSelectedCount -> ToggleableState.On
                        count > 0 -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    }

                val stateDescription =
                    when (state) {
                        ToggleableState.On -> stringResource(id = R.string.description_batch_category_all)
                        ToggleableState.Indeterminate -> stringResource(id = R.string.description_batch_category_mixed)
                        ToggleableState.Off -> stringResource(id = R.string.description_batch_category_none)
                    }

                CategoryOption(
                    name = category.name,
                    color = Color(category.color),
                    selected = state == ToggleableState.On,
                    description = if (state == ToggleableState.Indeterminate) stateDescription else null,
                    modifier = Modifier.semantics { this.stateDescription = stateDescription },
                    onClick = {
                        if (state == ToggleableState.On) {
                            onRemoveCategory()
                        } else {
                            onSelectCategory(category.id)
                        }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}

// A bookmark choice: the brand option row with the bookmark's own color as a dot in front.
@Composable
private fun CategoryOption(
    name: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Acerola.Component.OptionRow(
        label = name,
        selected = selected,
        onClick = onClick,
        description = description,
        dotColor = color,
        modifier = modifier,
    )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComicActionsSheetPreview() {
    AcerolaTheme {
        Main.Common.Component.ComicActionsSheet(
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
            categories = emptyList(),
            onHide = {},
            onDelete = {},
            onClearMetadata = {},
            onBookmark = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComicCategorySheetPreview() {
    AcerolaTheme {
        Main.Common.Component.ComicCategorySheet(
            categories = emptyList(),
            selectedCategoryId = null,
            onSelect = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BatchComicCategorySheetPreview() {
    AcerolaTheme {
        Main.Common.Component.BatchComicCategorySheet(
            categories = emptyList(),
            categoryCounts = emptyMap(),
            totalSelectedCount = 0,
            onSelectCategory = {},
            onRemoveCategory = {},
            onDismiss = {},
        )
    }
}
