@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspiredevstudio.simmr.feature.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inspiredevstudio.simmr.core.data.BackendRecipeCollectionsRepository
import com.inspiredevstudio.simmr.core.data.RecipeCollectionsRepository
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrPrimaryButton
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrColors
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrLayout
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrRadius
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrSpacing
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrStroke
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTextStyles
import com.inspiredevstudio.simmr.core.model.LibraryRecipe
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeCollection
import com.inspiredevstudio.simmr.core.model.RecipeFilterOptions
import com.inspiredevstudio.simmr.core.model.RecipeFilterSelection
import com.inspiredevstudio.simmr.core.model.RecipeFoodPreference

@Composable
fun ExploreRoute(
    backendApiKey: String,
    onOpenRecipe: (Recipe) -> Unit,
    repository: RecipeCollectionsRepository? = null,
) {
    val resolvedRepository = remember(repository, backendApiKey) {
        repository ?: BackendRecipeCollectionsRepository(backendApiKey)
    }
    val factory = remember(resolvedRepository) { ExploreViewModelFactory(resolvedRepository) }
    val viewModel: ExploreViewModel = viewModel(key = "simmr-explore", factory = factory)

    LaunchedEffect(Unit) { viewModel.loadIfNeeded() }
    ExploreScreen(
        state = viewModel.state,
        onRefresh = viewModel::refresh,
        onSelectFilters = viewModel::selectFilters,
        onClearFilters = viewModel::clearFilters,
        onOpenRecipe = onOpenRecipe,
    )
}

@Composable
private fun ExploreScreen(
    state: ExploreUiState,
    onRefresh: () -> Unit,
    onSelectFilters: (RecipeFilterSelection) -> Unit,
    onClearFilters: () -> Unit,
    onOpenRecipe: (Recipe) -> Unit,
) {
    var showFilters by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(SimmrColors.CreamBackground).safeDrawingPadding(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).widthIn(max = SimmrLayout.ContentMaxWidth)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(SimmrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Lg),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Explore", Modifier.weight(1f), style = SimmrTextStyles.LargeTitle, color = SimmrColors.TextDark)
                        FoodPreferenceSelector(state.selectedFilters.foodPreference) { preference ->
                            onSelectFilters(state.selectedFilters.copy(foodPreference = preference))
                        }
                    }
                    Text(
                        "Discover recipes picked for every kind of craving.",
                        style = SimmrTextStyles.Subheadline,
                        color = SimmrColors.TextMuted,
                    )
                    if (!state.filterOptions.isEmpty) {
                        FilterControls(
                            options = state.filterOptions,
                            selection = state.selectedFilters,
                            onOpenFilters = { showFilters = true },
                            onSelectionChange = onSelectFilters,
                            onClear = onClearFilters,
                        )
                    }
                }
            }

            when {
                state.isLoading && state.collections.isEmpty() -> item { LoadingCard() }
                state.error != null && state.collections.isEmpty() -> item { ErrorCard(state.error, onRefresh) }
                state.visibleCollections.isEmpty() && state.collections.isNotEmpty() -> item { NoMatchesCard(onClearFilters) }
                else -> items(state.visibleCollections, key = { it.id }) { collection ->
                    CollectionSection(collection, onOpenRecipe)
                }
            }
        }
    }

    if (showFilters) {
        FiltersSheet(
            options = state.filterOptions,
            selection = state.selectedFilters,
            onApply = {
                onSelectFilters(it)
                showFilters = false
            },
            onDismiss = { showFilters = false },
        )
    }
}

@Composable
private fun FoodPreferenceSelector(selected: RecipeFoodPreference, onSelect: (RecipeFoodPreference) -> Unit) {
    Row(
        modifier = Modifier.background(SimmrColors.CreamCard, RoundedCornerShape(SimmrRadius.Pill))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RecipeFoodPreference.entries.forEach { preference ->
            val isSelected = preference == selected
            Surface(
                onClick = { onSelect(preference) },
                shape = RoundedCornerShape(SimmrRadius.Pill),
                color = if (isSelected) SimmrColors.Coral else Color.Transparent,
                contentColor = if (isSelected) Color.White else SimmrColors.TextMuted,
            ) {
                Text(
                    preference.title,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    style = SimmrTextStyles.Caption,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class QuickFilter(val category: FilterCategory, val value: String) {
    val id: String get() = "${category.name}:$value"
}

@Composable
private fun FilterControls(
    options: RecipeFilterOptions,
    selection: RecipeFilterSelection,
    onOpenFilters: () -> Unit,
    onSelectionChange: (RecipeFilterSelection) -> Unit,
    onClear: () -> Unit,
) {
    val filters = remember(options) { options.quickFilters() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilterPill(
            title = if (selection.count == 0) "Filter" else "Filter · ${selection.count}",
            selected = selection.count > 0,
            onClick = onOpenFilters,
            leadingIcon = true,
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = SimmrSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
        ) {
            item {
                FilterPill("All", selection.isEmpty, onClear)
            }
            items(filters, key = { it.id }) { filter ->
                val selected = selection.values(filter.category).contains(filter.value)
                FilterPill(filter.value.displayLabel(filter.category), selected, onClick = {
                    onSelectionChange(selection.toggle(filter.category, filter.value))
                })
            }
        }
    }
}

@Composable
private fun FilterPill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(SimmrRadius.Pill),
        color = if (selected) SimmrColors.Coral else SimmrColors.CreamCard,
        contentColor = if (selected) Color.White else SimmrColors.TextDark,
        border = BorderStroke(SimmrStroke.Hairline, if (selected) SimmrColors.Coral else SimmrColors.Border),
    ) {
        Row(
            Modifier.height(38.dp).padding(horizontal = SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon) Icon(Icons.Rounded.FilterList, null, Modifier.size(17.dp))
            Text(title, style = SimmrTextStyles.Caption, maxLines = 1)
        }
    }
}

@Composable
private fun CollectionSection(collection: RecipeCollection, onOpenRecipe: (Recipe) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
        Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xxs)) {
            Text(collection.name, style = SimmrTextStyles.Title3, color = SimmrColors.TextDark)
            if (collection.description.isNotBlank()) {
                Text(collection.description, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
            items(collection.recipes, key = { it.id }) { recipe -> RecipeCard(recipe, onOpenRecipe) }
        }
    }
}

@Composable
private fun RecipeCard(item: LibraryRecipe, onOpenRecipe: (Recipe) -> Unit) {
    val recipe = item.recipe
    Surface(
        onClick = { onOpenRecipe(recipe) },
        modifier = Modifier.width(252.dp).height(176.dp),
        shape = RoundedCornerShape(SimmrRadius.Lg),
        color = SimmrColors.CreamCard,
        border = BorderStroke(SimmrStroke.Hairline, SimmrColors.Border),
    ) {
        Column(Modifier.padding(SimmrSpacing.Md)) {
            Text(recipe.title, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark, maxLines = 1)
            Text(
                recipe.description.orEmpty(),
                modifier = Modifier.height(42.dp),
                style = SimmrTextStyles.Footnote,
                color = SimmrColors.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider(color = SimmrColors.Border)
            Spacer(Modifier.height(SimmrSpacing.Xs))
            Row(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
                val total = listOfNotNull(recipe.prepTimeMinutes, recipe.cookTimeMinutes).takeIf { it.isNotEmpty() }?.sum()
                total?.let { Metadata(Icons.Rounded.Schedule, "$it min") }
                Metadata(Icons.Rounded.People, recipe.servings.toString())
                recipe.caloriesPerServing?.let { Metadata(Icons.Rounded.LocalFireDepartment, "$it kcal") }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                recipe.cuisine?.takeIf(String::isNotBlank)?.let { Tag(it) }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.ChevronRight, "Open recipe", Modifier.size(18.dp), tint = SimmrColors.Coral)
            }
        }
    }
}

@Composable
private fun Metadata(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(14.dp), tint = SimmrColors.TextMuted)
        Text(text, style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted)
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        modifier = Modifier.background(SimmrColors.Tint, RoundedCornerShape(SimmrRadius.Pill))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = SimmrTextStyles.Caption,
        color = SimmrColors.Coral,
        maxLines = 1,
    )
}

@Composable
private fun LoadingCard() = MessageCard {
    CircularProgressIndicator(Modifier.size(22.dp), color = SimmrColors.Coral, strokeWidth = 2.dp)
    Text("Loading recipe collections…", style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) = MessageCard {
    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
        Text(message, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
        Surface(onClick = onRetry, color = Color.Transparent) {
            Text("Try Again", style = SimmrTextStyles.Subheadline.copy(fontWeight = FontWeight.SemiBold), color = SimmrColors.Coral)
        }
    }
}

@Composable
private fun NoMatchesCard(onClear: () -> Unit) = MessageCard {
    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
        Text("No recipes match those filters.", style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
        Surface(onClick = onClear, color = Color.Transparent) {
            Text("Clear Filters", style = SimmrTextStyles.Subheadline.copy(fontWeight = FontWeight.SemiBold), color = SimmrColors.Coral)
        }
    }
}

@Composable
private fun MessageCard(content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(SimmrRadius.Lg),
        color = SimmrColors.CreamCard,
        border = BorderStroke(SimmrStroke.Hairline, SimmrColors.Border),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun FiltersSheet(
    options: RecipeFilterOptions,
    selection: RecipeFilterSelection,
    onApply: (RecipeFilterSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(selection) { mutableStateOf(selection) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SimmrColors.CreamBackground) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SimmrSpacing.Lg)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", Modifier.weight(1f), style = SimmrTextStyles.Title, color = SimmrColors.TextDark)
                Surface(onClick = { draft = RecipeFilterSelection() }, color = Color.Transparent) {
                    Text("Clear All", Modifier.padding(SimmrSpacing.Xs), style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(vertical = SimmrSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Lg),
            ) {
                items(FilterCategory.entries.filter { options.values(it).isNotEmpty() }) { category ->
                    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                        Text(category.title, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                            options.values(category).forEach { value ->
                                FilterPill(value.displayLabel(category), value in draft.values(category), onClick = {
                                    draft = draft.toggle(category, value)
                                })
                            }
                        }
                    }
                }
            }
            SimmrPrimaryButton(onClick = { onApply(draft) }, modifier = Modifier.padding(vertical = SimmrSpacing.Lg)) {
                Text(if (draft.count == 0) "Show All Recipes" else "Apply ${draft.count} Filter${if (draft.count == 1) "" else "s"}")
            }
        }
    }
}

private enum class FilterCategory(val title: String) {
    CUISINE("Cuisine"), MEAL("Meal"), DIETARY("Dietary"), DIFFICULTY("Difficulty"),
    TOTAL_TIME("Total Time"), CALORIES("Calories"), SERVINGS("Servings"),
}

private fun RecipeFilterOptions.quickFilters(): List<QuickFilter> = FilterCategory.entries.flatMap { category ->
    values(category)
        .filterNot { category == FilterCategory.DIETARY && RecipeFoodPreference.isVegetarianTag(it) }
        .map { QuickFilter(category, it) }
}

private fun RecipeFilterOptions.values(category: FilterCategory): List<String> = when (category) {
    FilterCategory.CUISINE -> cuisines
    FilterCategory.MEAL -> mealTypes
    FilterCategory.DIETARY -> dietaryTags
    FilterCategory.DIFFICULTY -> difficulties
    FilterCategory.TOTAL_TIME -> totalTimes
    FilterCategory.CALORIES -> calorieRanges
    FilterCategory.SERVINGS -> servingSizes
}

private fun RecipeFilterSelection.values(category: FilterCategory): Set<String> = when (category) {
    FilterCategory.CUISINE -> cuisines
    FilterCategory.MEAL -> mealTypes
    FilterCategory.DIETARY -> dietaryTags
    FilterCategory.DIFFICULTY -> difficulties
    FilterCategory.TOTAL_TIME -> totalTimes
    FilterCategory.CALORIES -> calorieRanges
    FilterCategory.SERVINGS -> servingSizes
}

private fun RecipeFilterSelection.toggle(category: FilterCategory, value: String): RecipeFilterSelection {
    val updated = values(category).toMutableSet().apply { if (!add(value)) remove(value) }
    return when (category) {
        FilterCategory.CUISINE -> copy(cuisines = updated)
        FilterCategory.MEAL -> copy(mealTypes = updated)
        FilterCategory.DIETARY -> copy(dietaryTags = updated)
        FilterCategory.DIFFICULTY -> copy(difficulties = updated)
        FilterCategory.TOTAL_TIME -> copy(totalTimes = updated)
        FilterCategory.CALORIES -> copy(calorieRanges = updated)
        FilterCategory.SERVINGS -> copy(servingSizes = updated)
    }
}

private fun String.displayLabel(category: FilterCategory): String = when (category) {
    FilterCategory.TOTAL_TIME, FilterCategory.CALORIES, FilterCategory.SERVINGS -> this
    else -> lowercase().replaceFirstChar(Char::titlecase)
}
