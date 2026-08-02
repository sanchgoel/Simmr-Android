@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspiredevstudio.simmr.feature.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inspiredevstudio.simmr.core.data.RecipeRepository
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrPrimaryButton
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrColors
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrRadius
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrSpacing
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrStroke
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTextStyles
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeOptimization
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

internal enum class RecipeImportSource { CAMERA, PHOTOS }

private data class CapturedPage(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
)

@Composable
internal fun RecipeImportFlow(
    initialSource: RecipeImportSource,
    optimizations: Set<RecipeOptimization>,
    repository: RecipeRepository,
    onRecipeReady: (Recipe) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val pages = remember { mutableStateListOf<CapturedPage>() }
    var source by remember { mutableStateOf(initialSource) }
    var retakePageId by remember { mutableStateOf<String?>(null) }
    var launchError by remember { mutableStateOf<String?>(null) }
    var hasLaunchedInitialPicker by remember { mutableStateOf(false) }
    val factory = remember(repository) { RecipeImportViewModelFactory(repository) }
    val importViewModel: RecipeImportViewModel = viewModel(factory = factory)
    val state = importViewModel.state

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            retakePageId = null
            if (pages.isEmpty()) onCancel()
            return@rememberLauncherForActivityResult
        }
        val scannedUris = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            ?.pages.orEmpty().map { it.imageUri }
        val retakeId = retakePageId
        if (retakeId != null && scannedUris.isNotEmpty()) {
            val index = pages.indexOfFirst { it.id == retakeId }
            if (index >= 0) pages[index] = CapturedPage(id = retakeId, uri = scannedUris.first())
        } else {
            pages += scannedUris.map { CapturedPage(uri = it) }
        }
        retakePageId = null
    }
    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.take(MAX_PAGE_COUNT).forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            pages += uris.take(MAX_PAGE_COUNT).map { CapturedPage(uri = it) }
        } else if (pages.isEmpty()) {
            onCancel()
        }
    }

    fun launchScanner(pageLimit: Int = MAX_PAGE_COUNT) {
        if (activity == null) {
            launchError = "The camera scanner isn't available right now."
            return
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(false)
            .setPageLimit(pageLimit)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener {
                scannerLauncher.launch(IntentSenderRequest.Builder(it).build())
            }
            .addOnFailureListener {
                retakePageId = null
                launchError = "Couldn't open the document scanner. Please try again."
            }
    }

    LaunchedEffect(initialSource) {
        if (hasLaunchedInitialPicker) return@LaunchedEffect
        hasLaunchedInitialPicker = true
        when (initialSource) {
            RecipeImportSource.CAMERA -> launchScanner()
            RecipeImportSource.PHOTOS -> photoLauncher.launch(arrayOf("image/*"))
        }
    }

    BackHandler(enabled = !state.isProcessing, onBack = onCancel)
    Box(
        Modifier.fillMaxSize().background(SimmrColors.CreamBackground).safeDrawingPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().height(64.dp)
                    .padding(horizontal = SimmrSpacing.Sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Review Pages",
                    style = SimmrTextStyles.Headline,
                    color = SimmrColors.TextDark,
                )
                TextButton(
                    onClick = onCancel,
                    enabled = !state.isProcessing,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Text("Cancel", color = SimmrColors.TextMuted)
                }
                TextButton(
                    onClick = {
                        when (source) {
                            RecipeImportSource.CAMERA -> launchScanner()
                            RecipeImportSource.PHOTOS ->
                                photoLauncher.launch(arrayOf("image/*"))
                        }
                    },
                    enabled = !state.isProcessing,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Text(
                        if (source == RecipeImportSource.CAMERA) "Take More" else "Add More",
                        color = SimmrColors.TextDark,
                    )
                }
            }
            HorizontalDivider(color = SimmrColors.Border)
            if (pages.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Choose one or more recipe pages.", color = SimmrColors.TextMuted)
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                ) {
                    itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                        PageReviewRow(
                            page = page,
                            pageNumber = index + 1,
                            allowsRetake = source == RecipeImportSource.CAMERA,
                            onMove = { direction ->
                                val currentIndex = pages.indexOfFirst { it.id == page.id }
                                val newIndex = currentIndex + direction
                                if (currentIndex >= 0 && newIndex in pages.indices) {
                                    val moved = pages.removeAt(currentIndex)
                                    pages.add(newIndex, moved)
                                    true
                                } else {
                                    false
                                }
                            },
                            onRetake = {
                                retakePageId = page.id
                                launchScanner(pageLimit = 1)
                            },
                            onDelete = { pages.remove(page) },
                        )
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().background(SimmrColors.CreamBackground)
                    .padding(SimmrSpacing.Lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
            ) {
                Text(
                    "${pages.size} ${if (pages.size == 1) "page" else "pages"}",
                    style = SimmrTextStyles.Footnote,
                    color = SimmrColors.TextMuted,
                )
                SimmrPrimaryButton(
                    onClick = {
                        importViewModel.import(
                            pages = pages.map { it.uri },
                            optimizations = optimizations,
                            extractor = MlKitRecipeTextExtractor(context.applicationContext),
                            onRecipe = onRecipeReady,
                        )
                    },
                    enabled = pages.isNotEmpty() && !state.isProcessing,
                ) {
                    Text("Done", style = SimmrTextStyles.Headline)
                }
            }
        }

        if (state.isProcessing) {
            RecipeGeneratingOverlay(
                progress = state.phase,
                messages = IMPORT_GENERATING_MESSAGES,
            )
        }
    }

    val error = state.error ?: launchError
    if (error != null) {
        AlertDialog(
            onDismissRequest = {
                launchError = null
                importViewModel.clearError()
            },
            title = { Text("Couldn't Import Recipe") },
            text = {
                Text(
                    listOfNotNull(error, state.skippedPageWarning).joinToString("\n\n"),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    launchError = null
                    importViewModel.clearError()
                }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun PageReviewRow(
    page: CapturedPage,
    pageNumber: Int,
    allowsRetake: Boolean,
    onMove: (direction: Int) -> Boolean,
    onRetake: () -> Unit,
    onDelete: () -> Unit,
) {
    var dragDistance by remember(page.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(page.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth()
            .background(if (isDragging) SimmrColors.Tint else SimmrColors.CreamBackground),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 88.dp)
                .padding(horizontal = SimmrSpacing.Lg, vertical = SimmrSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.RemoveCircle,
                    "Delete page $pageNumber",
                    tint = SimmrColors.Coral,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(SimmrSpacing.Sm))
            PageThumbnail(page.uri)
            Spacer(Modifier.width(SimmrSpacing.Sm))
            Text(
                "Page $pageNumber",
                Modifier.weight(1f),
                style = SimmrTextStyles.Subheadline,
                color = SimmrColors.TextDark,
            )
            if (allowsRetake) {
                IconButton(onClick = onRetake, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        "Retake page $pageNumber",
                        tint = SimmrColors.Coral,
                    )
                }
            }
            Icon(
                Icons.Rounded.DragHandle,
                "Reorder page $pageNumber",
                tint = SimmrColors.TextMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(40.dp).pointerInput(page.id) {
                    val reorderThreshold = 56.dp.toPx()
                    detectDragGestures(
                        onDragStart = {
                            dragDistance = 0f
                            isDragging = true
                        },
                        onDragCancel = {
                            dragDistance = 0f
                            isDragging = false
                        },
                        onDragEnd = {
                            dragDistance = 0f
                            isDragging = false
                        },
                    ) { change, amount ->
                        change.consume()
                        dragDistance += amount.y
                        val direction = when {
                            dragDistance >= reorderThreshold -> 1
                            dragDistance <= -reorderThreshold -> -1
                            else -> 0
                        }
                        if (direction != 0 && onMove(direction)) {
                            dragDistance -= direction * reorderThreshold
                        }
                    }
                },
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 128.dp, end = SimmrSpacing.Lg),
            color = SimmrColors.Border,
        )
    }
}

@Composable
private fun PageThumbnail(uri: Uri) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { context.decodeThumbnail(uri) }
    }
    Box(
        Modifier.size(width = 56.dp, height = 72.dp)
            .background(SimmrColors.CreamCard, RoundedCornerShape(SimmrRadius.Sm))
            .border(
                SimmrStroke.Regular,
                SimmrColors.Border,
                RoundedCornerShape(SimmrRadius.Sm),
            ),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

private fun Context.decodeThumbnail(uri: Uri): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}.getOrNull()

private const val MAX_PAGE_COUNT = 20
private val IMPORT_GENERATING_MESSAGES = listOf(
    "Cleaning recipe…",
    "Organizing ingredients…",
    "Creating grocery list…",
    "Building cooking steps…",
)
