package com.inspiredevstudio.simmr.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeFilterSelectionTest {
    private val vegetarianRecipe = Recipe(
        title = "Paneer Bowl",
        servings = 4,
        prepTimeMinutes = 15,
        cookTimeMinutes = 30,
        caloriesPerServing = 520,
        difficulty = "medium",
        cuisine = "Indian",
        mealType = listOf("Dinner"),
        dietaryTags = listOf("Indian Vegetarian", "High Protein"),
        ingredients = listOf(Ingredient("Paneer")),
        steps = listOf(RecipeStep(1, "Cook", "Cook paneer")),
    )

    @Test
    fun allSelectedCategoriesAreAndedWhileValuesWithinCategoryAreOr() {
        val matching = RecipeFilterSelection(
            cuisines = setOf("Italian", "indian"),
            mealTypes = setOf("Dinner"),
            totalTimes = setOf("30–60 min"),
            calorieRanges = setOf("400–600 kcal"),
            servingSizes = setOf("3–4 servings"),
        )
        assertTrue(matching.matches(vegetarianRecipe))
        assertFalse(matching.copy(difficulties = setOf("hard")).matches(vegetarianRecipe))
    }

    @Test
    fun foodPreferenceMatchesIosVegetarianRules() {
        assertTrue(RecipeFoodPreference.VEGETARIAN.matches(vegetarianRecipe))
        assertFalse(RecipeFoodPreference.NON_VEGETARIAN.matches(vegetarianRecipe))
        assertFalse(RecipeFoodPreference.isVegetarianTag("Non Vegetarian"))
        assertTrue(RecipeFoodPreference.isVegetarianTag("Vegan"))
    }
}
