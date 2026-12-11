package dev.confusionengine.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.confusionengine.app.output.GalleryItem
import dev.confusionengine.app.output.GalleryStore
import dev.confusionengine.app.output.GenerationRecord
import dev.confusionengine.app.output.galleryPermissions
import dev.confusionengine.app.output.hasGalleryPermission
import dev.confusionengine.app.style.StylePresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun GalleryPane(state: UiState, viewModel: ConfusionEngineViewModel) {
    val context = LocalContext.current
    val store = remember(context) { GalleryStore(context) }
    var granted by remember { mutableStateOf(hasGalleryPermission(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        granted = hasGalleryPermission(context)
        if (granted) viewModel.refreshGallery()
    }

    LaunchedEffect(granted) {
        if (granted) viewModel.refreshGallery()
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(galleryPermissions())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                SectionLabel("Gallery")
                Text(
                    "Pictures/ConfusionEngine · ${state.gallery.size} image(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { viewModel.refreshGallery() },
                enabled = granted && !state.galleryLoading,
            ) { Text("Refresh") }
        }

        when {
            !granted -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Confusion Engine needs read access to show the images it saved to " +
                        "Pictures/ConfusionEngine.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { launcher.launch(galleryPermissions()) }) {
                    Text("Allow access")
                }
            }

            state.galleryLoading && state.gallery.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.gallery.isEmpty() -> Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OnixMascot(mood = OnixMood.CURIOUS, modifier = Modifier.fillMaxWidth(0.45f).aspectRatio(1f), decorative = true)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Generated images are saved to Pictures/ConfusionEngine when auto-save is on, " +
                            "or with the Save button on a result.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.gallery, key = { it.uri.toString() }) { item ->
                    GalleryTile(
                        item = item,
                        store = store,
                        onClick = { viewModel.openGalleryItem(item) },
                    )
                }
            }
        }
    }

    state.viewerItem?.let { item ->
        GalleryViewer(
            item = item,
            record = state.galleryRecords[item.uri.toString()],
            store = store,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun GalleryTile(item: GalleryItem, store: GalleryStore, onClick: () -> Unit) {
    val bitmap = rememberImage(item.uri, THUMBNAIL_PX, store)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GalleryViewer(
    item: GalleryItem,
    record: GenerationRecord?,
    store: GalleryStore,
    viewModel: ConfusionEngineViewModel,
) {
    val bitmap = rememberImage(item.uri, VIEWER_PX, store)
    Dialog(
        onDismissRequest = { viewModel.closeGalleryItem() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.name, style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { viewModel.closeGalleryItem() }) { Text("Close") }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }

                if (record != null) {
                    Text(
                        record.composedPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                    )
                    Text(
                        "Seed ${record.seed} · ${record.steps} steps · CFG ${record.guidance} · " +
                            StylePresets.byId(record.styleId).label +
                            " · " + StylePresets.sizes
                            .getOrNull(record.sizeIndex)?.label.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "No saved generation settings for this image.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.shareGalleryItem(item) }) { Text("Share") }
                    OutlinedButton(
                        onClick = { viewModel.regenerateFromGallery(item) },
                        enabled = record != null,
                    ) { Text("Regenerate") }
                    OutlinedButton(onClick = { viewModel.deleteGalleryItem(item) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun rememberImage(uri: Uri, sizePx: Int, store: GalleryStore): ImageBitmap? {
    var bitmap by remember(uri, sizePx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri, sizePx) {
        bitmap = withContext(Dispatchers.IO) {
            store.loadThumbnail(uri, sizePx)?.asImageBitmap()
        }
    }
    return bitmap
}

private const val THUMBNAIL_PX = 360
private const val VIEWER_PX = 1600
