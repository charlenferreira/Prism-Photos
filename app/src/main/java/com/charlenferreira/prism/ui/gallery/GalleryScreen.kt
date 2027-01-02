package com.charlenferreira.prism.ui.gallery

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.size.Precision
import com.charlenferreira.prism.R
import com.charlenferreira.prism.data.model.PhotoItem
import com.charlenferreira.prism.data.repository.SettingsRepository
import com.charlenferreira.prism.ui.components.LiquidGlassSurface
import com.charlenferreira.prism.ui.components.PrismBackdropState
import com.charlenferreira.prism.ui.components.ProgressiveTopBlurScrim
import com.charlenferreira.prism.ui.theme.LocalPrismColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class MediaCategoryTab(val label: String) {
    ALL("Todas"),
    RAW_DNG("RAW / DNG"),
    VIDEOS("Vídeos"),
    PHOTOS("Fotos")
}

private sealed interface GalleryGridEntry {
    val key: String

    data class DayHeader(
        override val key: String,
        val title: String,
        val itemCount: Int
    ) : GalleryGridEntry

    data class PhotoEntry(
        override val key: String,
        val photo: PhotoItem,
        val dayTitle: String
    ) : GalleryGridEntry
}

@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    onPhotoClick: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") sharedBackdropState: PrismBackdropState? = null,
    @Suppress("UNUSED_PARAMETER") onScrollTick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridColumns by viewModel.gridColumns.collectAsStateWithLifecycle()
    val rawFilterActive by viewModel.rawFilterEnabled.collectAsStateWithLifecycle()

    var selectedCategory by rememberSaveable { mutableStateOf(MediaCategoryTab.ALL) }
    val gridState = rememberLazyGridState()

    LaunchedEffect(rawFilterActive) {
        if (rawFilterActive && selectedCategory != MediaCategoryTab.RAW_DNG) {
            selectedCategory = MediaCategoryTab.RAW_DNG
        }
    }

    fun syncPermissions() {
        val (full, partial) = checkMediaPermissions(context)
        viewModel.onPermissionStatusUpdated(hasFullAccess = full, hasPartialAccess = partial)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        syncPermissions()
    }

    LaunchedEffect(Unit) {
        syncPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val allPhotos = (uiState as? GalleryUiState.Success)?.photos.orEmpty()
    val filteredPhotos = remember(allPhotos, selectedCategory) {
        when (selectedCategory) {
            MediaCategoryTab.ALL -> allPhotos
            MediaCategoryTab.RAW_DNG -> allPhotos.filter { it.isRaw }
            MediaCategoryTab.VIDEOS -> allPhotos.filter { it.isVideo }
            MediaCategoryTab.PHOTOS -> allPhotos.filter { !it.isVideo && !it.isRaw }
        }
    }

    val groupedCache = remember(allPhotos) { mutableMapOf<MediaCategoryTab, List<GalleryGridEntry>>() }

    // Agrupa por dias ("17 de novembro" no ano atual; com ano apenas para anos anteriores)
    val gridEntries by produceState<List<GalleryGridEntry>>(
        initialValue = emptyList(),
        key1 = allPhotos,
        key2 = selectedCategory
    ) {
        val cached = groupedCache[selectedCategory]
        if (cached != null) {
            value = cached
        } else {
            val built = withContext(Dispatchers.Default) {
                buildDayGroupedEntries(filteredPhotos)
            }
            groupedCache[selectedCategory] = built
            value = built
        }
    }

    val currentDateLabelState = remember(gridEntries) {
        derivedStateOf {
            val idx = gridState.firstVisibleItemIndex.coerceIn(0, (gridEntries.size - 1).coerceAtLeast(0))
            when (val entry = gridEntries.getOrNull(idx)) {
                is GalleryGridEntry.DayHeader -> entry.title
                is GalleryGridEntry.PhotoEntry -> entry.dayTitle
                null -> ""
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = uiState) {
            GalleryUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                }
            }

            GalleryUiState.PermissionRequest -> {
                PermissionRequestCard(
                    onRequestPermission = {
                        permissionLauncher.launch(requiredMediaPermissions())
                    },
                    onOpenSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    }
                )
            }

            is GalleryUiState.Error -> {
                GalleryStatusCard(
                    icon = Icons.Rounded.BrokenImage,
                    title = stringResource(R.string.error_title),
                    subtitle = state.message,
                    actionLabel = stringResource(R.string.retry_button),
                    onAction = { viewModel.refreshMedia() }
                )
            }

            is GalleryUiState.Empty -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusBarTopPadding + 104.dp)
                ) {
                    if (state.isPartialAccess) {
                        PartialAccessBanner(
                            onManage = { permissionLauncher.launch(requiredMediaPermissions()) }
                        )
                    }
                    GalleryStatusCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = stringResource(
                            if (state.isRawFilterActive) R.string.empty_raw_title else R.string.empty_title
                        ),
                        subtitle = stringResource(
                            if (state.isRawFilterActive) {
                                R.string.empty_raw_description
                            } else {
                                R.string.empty_description
                            }
                        ),
                        actionLabel = if (state.isRawFilterActive) {
                            stringResource(R.string.filter_all_media)
                        } else {
                            stringResource(R.string.retry_button)
                        },
                        onAction = {
                            if (state.isRawFilterActive) {
                                viewModel.toggleRawFilter()
                            } else {
                                viewModel.refreshMedia()
                            }
                        }
                    )
                }
            }

            is GalleryUiState.Success -> {
                val topPadding = statusBarTopPadding + if (state.isPartialAccess) 142.dp else 94.dp
                val bottomPadding = navBarBottomPadding + 132.dp

                if (filteredPhotos.isEmpty()) {
                    GalleryStatusCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "Nenhum item em ${selectedCategory.label}",
                        subtitle = "Toque abaixo para voltar a exibir toda a sua Fototeca.",
                        actionLabel = "Ver todas",
                        onAction = {
                            selectedCategory = MediaCategoryTab.ALL
                            if (rawFilterActive) viewModel.toggleRawFilter()
                        }
                    )
                } else {
                    PinchablePhotoGrid(
                        entries = gridEntries,
                        gridState = gridState,
                        gridColumns = gridColumns,
                        topInsetPadding = topPadding,
                        bottomInsetPadding = bottomPadding,
                        onGridColumnsChanged = { newColumns ->
                            viewModel.setGridColumns(newColumns)
                        },
                        onPhotoClick = onPhotoClick
                    )
                }
            }
        }

        val successState = uiState as? GalleryUiState.Success
        if (successState?.isPartialAccess == true) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusBarTopPadding + 90.dp)
            ) {
                PartialAccessBanner(
                    onManage = { permissionLauncher.launch(requiredMediaPermissions()) }
                )
            }
        }

        ProgressiveTopBlurScrim(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTopPadding + 104.dp)
        )

        IosFototecaHeader(
            displayedCount = filteredPhotos.size,
            dateLabelProvider = { currentDateLabelState.value },
            selectedCategory = selectedCategory,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
        )

        if (uiState is GalleryUiState.Success) {
            FloatingCategoryPill(
                selectedCategory = selectedCategory,
                onSelectCategory = { clicked ->
                    selectedCategory = clicked
                    if (clicked != MediaCategoryTab.RAW_DNG && rawFilterActive) {
                        viewModel.toggleRawFilter()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 76.dp)
            )
        }
    }
}

private fun buildDayGroupedEntries(
    photos: List<PhotoItem>
): List<GalleryGridEntry> {
    if (photos.isEmpty()) return emptyList()

    val ptBr = Locale("pt", "BR")
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val sameYearFmt = SimpleDateFormat("d 'de' MMMM", ptBr)
    val otherYearFmt = SimpleDateFormat("d 'de' MMMM 'de' yyyy", ptBr)

    val cal = Calendar.getInstance()
    val groups = ArrayList<Pair<String, MutableList<PhotoItem>>>()
    var lastDayKey = ""

    for (photo in photos) {
        val millis = if (photo.dateAddedSeconds > 0L) {
            photo.dateAddedSeconds * 1000L
        } else {
            System.currentTimeMillis()
        }
        cal.timeInMillis = millis
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val dayKey = "$year-$dayOfYear"

        if (dayKey != lastDayKey) {
            val rawLabel = if (year == currentYear) {
                sameYearFmt.format(Date(millis))
            } else {
                otherYearFmt.format(Date(millis))
            }
            groups.add(rawLabel.lowercase(ptBr) to mutableListOf(photo))
            lastDayKey = dayKey
        } else {
            groups.last().second.add(photo)
        }
    }

    val result = ArrayList<GalleryGridEntry>(photos.size + groups.size)
    groups.forEachIndexed { groupIdx, (title, dayPhotos) ->
        result.add(
            GalleryGridEntry.DayHeader(
                key = "header_${groupIdx}_$title",
                title = title,
                itemCount = dayPhotos.size
            )
        )
        for (photo in dayPhotos) {
            result.add(
                GalleryGridEntry.PhotoEntry(
                    key = "photo_${photo.id}",
                    photo = photo,
                    dayTitle = title
                )
            )
        }
    }

    return result
}

@Composable
private fun IosFototecaHeader(
    displayedCount: Int,
    dateLabelProvider: () -> String,
    selectedCategory: MediaCategoryTab,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Fototeca",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (displayedCount > 0) {
                GalleryHeaderSubtitle(
                    displayedCount = displayedCount,
                    dateLabelProvider = dateLabelProvider
                )
            }
        }

        if (selectedCategory != MediaCategoryTab.ALL) {
            LiquidGlassSurface(
                shape = CircleShape,
                tintOverride = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(32.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedCategory.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryHeaderSubtitle(
    displayedCount: Int,
    dateLabelProvider: () -> String
) {
    val dateLabel = dateLabelProvider()
    val infoLine = buildString {
        if (dateLabel.isNotEmpty()) {
            append(dateLabel)
            append("  •  ")
        }
        append("$displayedCount itens")
    }
    Text(
        text = infoLine,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun FloatingCategoryPill(
    selectedCategory: MediaCategoryTab,
    onSelectCategory: (MediaCategoryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val prismColors = LocalPrismColors.current
    val activeChipBg = if (prismColors.isDarkSurface) {
        Color.White.copy(alpha = 0.15f)
    } else {
        Color.White.copy(alpha = 0.94f)
    }
    val activeChipBorder = if (prismColors.isDarkSurface) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    LiquidGlassSurface(
        shape = CircleShape,
        contentPadding = 4.dp,
        modifier = modifier.height(40.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MediaCategoryTab.entries.forEach { tab ->
                val isSelected = selectedCategory == tab
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(130),
                    label = "categoryChipText"
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) activeChipBg else Color.Transparent)
                        .then(
                            if (isSelected) {
                                Modifier.border(0.6.dp, activeChipBorder, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectCategory(tab) }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = (-0.15).sp,
                        color = labelColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PartialAccessBanner(onManage: () -> Unit) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(18.dp),
        onClick = onManage,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("partial_access_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.partial_access_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.partial_access_manage),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PinchablePhotoGrid(
    entries: List<GalleryGridEntry>,
    gridState: LazyGridState,
    gridColumns: Int,
    topInsetPadding: Dp,
    bottomInsetPadding: Dp,
    onGridColumnsChanged: (Int) -> Unit,
    onPhotoClick: (Long) -> Unit
) {
    var currentColumnsState by remember { mutableStateOf(gridColumns) }
    LaunchedEffect(gridColumns) {
        currentColumnsState = gridColumns
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridColumns),
        contentPadding = PaddingValues(
            start = 0.dp,
            end = 0.dp,
            top = topInsetPadding,
            bottom = bottomInsetPadding
        ),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("photo_grid")
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var cumulativeZoom = 1f
                    var switchedInGesture = false
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoom = event.calculateZoom()
                            cumulativeZoom *= zoom
                            if (!switchedInGesture) {
                                if (cumulativeZoom >= 1.24f &&
                                    currentColumnsState > SettingsRepository.MIN_COLUMNS
                                ) {
                                    val next = currentColumnsState - 1
                                    currentColumnsState = next
                                    onGridColumnsChanged(next)
                                    switchedInGesture = true
                                } else if (cumulativeZoom <= 0.80f &&
                                    currentColumnsState < SettingsRepository.MAX_COLUMNS
                                ) {
                                    val next = currentColumnsState + 1
                                    currentColumnsState = next
                                    onGridColumnsChanged(next)
                                    switchedInGesture = true
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else {
                            cumulativeZoom = 1f
                            switchedInGesture = false
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        items(
            items = entries,
            key = { it.key },
            span = { entry ->
                when (entry) {
                    is GalleryGridEntry.DayHeader -> GridItemSpan(maxLineSpan)
                    is GalleryGridEntry.PhotoEntry -> GridItemSpan(1)
                }
            },
            contentType = { entry ->
                when (entry) {
                    is GalleryGridEntry.DayHeader -> "day_header"
                    is GalleryGridEntry.PhotoEntry -> "photo_tile"
                }
            }
        ) { entry ->
            when (entry) {
                is GalleryGridEntry.DayHeader -> {
                    DaySectionHeader(
                        title = entry.title,
                        itemCount = entry.itemCount
                    )
                }
                is GalleryGridEntry.PhotoEntry -> {
                    PhotoGridTile(
                        photo = entry.photo,
                        onClick = { onPhotoClick(entry.photo.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DaySectionHeader(
    title: String,
    itemCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = if (itemCount == 1) "1 item" else "$itemCount itens",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PhotoGridTile(
    photo: PhotoItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val prismColors = LocalPrismColors.current
    val imageRequest = remember(photo.id) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(256)
            .precision(Precision.INEXACT)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .allowHardware(true)
            .memoryCacheKey("g256_${photo.id}")
            .diskCacheKey("g256_${photo.id}")
            .build()
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick
            )
            .testTag("photo_tile_${photo.id}")
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (photo.isRaw) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(prismColors.rawBadgeContainer, RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = "RAW",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = prismColors.rawBadgeContent
                )
            }
        }

        if (photo.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = formatDuration(photo.durationMs),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PermissionRequestCard(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.permission_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onRequestPermission,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_permission_button")
                ) {
                    Text(
                        text = stringResource(R.string.permission_grant),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_app_settings_button")
                ) {
                    Text(text = stringResource(R.string.permission_open_settings))
                }
            }
        }
    }
}

@Composable
private fun GalleryStatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .padding(bottom = 72.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onAction,
                    shape = CircleShape,
                    modifier = Modifier.testTag("status_action_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = actionLabel,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun requiredMediaPermissions(): Array<String> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

fun checkMediaPermissions(context: Context): Pair<Boolean, Boolean> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            val imagesGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val videoGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val partialGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
            Pair(imagesGranted || videoGranted, partialGranted)
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            val imagesGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val videoGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            Pair(imagesGranted || videoGranted, false)
        }
        else -> {
            val storageGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            Pair(storageGranted, false)
        }
    }
}
