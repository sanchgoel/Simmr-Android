package com.inspiredevstudio.simmr.feature.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.inspiredevstudio.simmr.core.data.RecipeCollectionsRepository
import com.inspiredevstudio.simmr.core.model.RecipeCollection
import com.inspiredevstudio.simmr.core.model.RecipeFilterOptions
import com.inspiredevstudio.simmr.core.model.RecipeFilterSelection
import kotlinx.coroutines.launch

internal data class ExploreUiState(
    val collections: List<RecipeCollection> = emptyList(),
    val filterOptions: RecipeFilterOptions = RecipeFilterOptions(),
    val selectedFilters: RecipeFilterSelection = RecipeFilterSelection(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val error: String? = null,
) {
    val visibleCollections: List<RecipeCollection>
        get() = if (selectedFilters.isEmpty) collections else collections.mapNotNull { collection ->
            val recipes = collection.recipes.filter { selectedFilters.matches(it.recipe) }
            collection.copy(recipes = recipes).takeIf { recipes.isNotEmpty() }
        }
}

internal class ExploreViewModel(
    private val repository: RecipeCollectionsRepository,
) : ViewModel() {
    var state by mutableStateOf(ExploreUiState())
        private set

    fun loadIfNeeded() {
        if (!state.hasLoaded) refresh()
    }

    fun refresh() {
        if (state.isLoading) return
        state = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            runCatching { repository.fetchRecipeCollections() }
                .onSuccess { response ->
                    state = state.copy(
                        collections = response.collections,
                        filterOptions = response.filters,
                        selectedFilters = state.selectedFilters.onlyAvailableIn(response.filters),
                        isLoading = false,
                        hasLoaded = true,
                    )
                }
                .onFailure { error ->
                    state = state.copy(
                        isLoading = false,
                        hasLoaded = true,
                        error = error.message ?: "Couldn't load recipes.",
                    )
                }
        }
    }

    fun selectFilters(selection: RecipeFilterSelection) {
        state = state.copy(selectedFilters = selection)
    }

    fun clearFilters() = selectFilters(RecipeFilterSelection())
}

private fun RecipeFilterSelection.onlyAvailableIn(options: RecipeFilterOptions) = copy(
    cuisines = cuisines intersect options.cuisines.toSet(),
    mealTypes = mealTypes intersect options.mealTypes.toSet(),
    dietaryTags = dietaryTags intersect options.dietaryTags.toSet(),
    difficulties = difficulties intersect options.difficulties.toSet(),
    totalTimes = totalTimes intersect options.totalTimes.toSet(),
    calorieRanges = calorieRanges intersect options.calorieRanges.toSet(),
    servingSizes = servingSizes intersect options.servingSizes.toSet(),
)

internal class ExploreViewModelFactory(
    private val repository: RecipeCollectionsRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = ExploreViewModel(repository) as T
}
