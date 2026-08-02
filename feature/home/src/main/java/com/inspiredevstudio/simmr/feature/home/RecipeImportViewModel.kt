package com.inspiredevstudio.simmr.feature.home

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inspiredevstudio.simmr.core.data.RecipeRepository
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeOptimization
import kotlinx.coroutines.launch

internal sealed interface ImportPhase {
    data class ReadingImages(val completed: Int, val total: Int) : ImportPhase
    data object ParsingRecipe : ImportPhase
}

internal data class RecipeImportUiState(
    val phase: ImportPhase? = null,
    val error: String? = null,
    val skippedPageWarning: String? = null,
) {
    val isProcessing: Boolean get() = phase != null
}

internal class RecipeImportViewModel(
    private val repository: RecipeRepository,
) : ViewModel() {
    var state by mutableStateOf(RecipeImportUiState())
        private set

    fun clearError() {
        state = state.copy(error = null)
    }

    fun import(
        pages: List<Uri>,
        optimizations: Set<RecipeOptimization>,
        extractor: RecipeTextExtractor,
        onRecipe: (Recipe) -> Unit,
    ) {
        if (pages.isEmpty() || state.isProcessing) return
        state = RecipeImportUiState(phase = ImportPhase.ReadingImages(0, pages.size))
        viewModelScope.launch {
            val extraction = runCatching {
                extractor.extract(pages) { completed, total ->
                    state = state.copy(phase = ImportPhase.ReadingImages(completed, total))
                }
            }.getOrElse {
                state = RecipeImportUiState(
                    error = it.message ?: "Couldn't read this recipe. Please try again.",
                )
                return@launch
            }

            val warning = extraction.unreadablePageCount.takeIf { it > 0 }?.let {
                "$it of ${extraction.totalPageCount} pages couldn't be read and were skipped."
            }
            state = state.copy(
                phase = ImportPhase.ParsingRecipe,
                skippedPageWarning = warning,
            )
            runCatching { repository.generate(extraction.combinedText, optimizations) }
                .onSuccess {
                    state = RecipeImportUiState()
                    onRecipe(it)
                }
                .onFailure {
                    state = RecipeImportUiState(
                        error = it.message ?: "Couldn't generate a recipe. Please try again.",
                        skippedPageWarning = warning,
                    )
                }
        }
    }
}

internal class RecipeImportViewModelFactory(
    private val repository: RecipeRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        RecipeImportViewModel(repository) as T
}
