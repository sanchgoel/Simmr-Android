package com.inspiredevstudio.simmr.feature.home

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class OcrExtractionResult(
    val combinedText: String,
    val totalPageCount: Int,
    val unreadablePageCount: Int,
)

internal class NoReadableRecipeTextException :
    Exception("Couldn't read any recipe text. Try clearer, well-lit photos.")

internal interface RecipeTextExtractor {
    suspend fun extract(
        pages: List<Uri>,
        onProgress: (completed: Int, total: Int) -> Unit,
    ): OcrExtractionResult
}

internal class MlKitRecipeTextExtractor(
    private val context: Context,
) : RecipeTextExtractor {
    override suspend fun extract(
        pages: List<Uri>,
        onProgress: (completed: Int, total: Int) -> Unit,
    ): OcrExtractionResult {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val readablePages = mutableListOf<String>()
        var unreadablePages = 0

        try {
            pages.forEachIndexed { index, uri ->
                val pageText = runCatching {
                    val image = InputImage.fromFilePath(context, uri)
                    suspendCancellableCoroutine { continuation ->
                        recognizer.process(image)
                            .addOnSuccessListener { continuation.resume(it.text) }
                            .addOnFailureListener { continuation.resumeWithException(it) }
                    }
                }.getOrNull().orEmpty().trim()

                val lineCount = pageText.lineSequence().count(String::isNotBlank)
                if (lineCount >= MINIMUM_PAGE_LINE_COUNT) {
                    readablePages += "--- Page ${index + 1} ---\n$pageText"
                } else {
                    unreadablePages += 1
                }
                onProgress(index + 1, pages.size)
            }
        } finally {
            recognizer.close()
        }

        if (readablePages.isEmpty()) throw NoReadableRecipeTextException()
        return OcrExtractionResult(
            combinedText = readablePages.joinToString("\n\n"),
            totalPageCount = pages.size,
            unreadablePageCount = unreadablePages,
        )
    }

    private companion object {
        const val MINIMUM_PAGE_LINE_COUNT = 3
    }
}
