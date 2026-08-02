package com.inspiredevstudio.simmr.feature.explore

import com.inspiredevstudio.simmr.core.model.Ingredient
import com.inspiredevstudio.simmr.core.model.LibraryRecipe
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeCollection
import com.inspiredevstudio.simmr.core.model.RecipeFilterSelection
import com.inspiredevstudio.simmr.core.model.RecipeStep
import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreUiStateTest {
    @Test
    fun filteringRemovesNonMatchingRecipesAndEmptyCollections() {
        val indian = recipe("Paneer", "Indian")
        val italian = recipe("Pasta", "Italian")
        val state = ExploreUiState(
            collections = listOf(
                collection("mixed", indian, italian),
                collection("italian-only", italian),
            ),
            selectedFilters = RecipeFilterSelection(cuisines = setOf("Indian")),
        )

        assertEquals(listOf("mixed"), state.visibleCollections.map { it.id })
        assertEquals(listOf("Paneer"), state.visibleCollections.single().recipes.map { it.recipe.title })
    }

    private fun recipe(title: String, cuisine: String) = Recipe(
        title = title,
        servings = 2,
        cuisine = cuisine,
        ingredients = listOf(Ingredient("Ingredient")),
        steps = listOf(RecipeStep(1, "Cook", "Cook it")),
    )

    private fun collection(id: String, vararg recipes: Recipe) = RecipeCollection(
        id = id,
        name = id,
        description = "",
        slug = id,
        displayOrder = 0,
        isFeatured = false,
        recipes = recipes.mapIndexed { index, recipe -> LibraryRecipe("$id-$index", emptyList(), recipe) },
    )
}
