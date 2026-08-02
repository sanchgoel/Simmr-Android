package com.inspiredevstudio.simmr.core.model

data class RecipeCollection(
    val id: String,
    val name: String,
    val description: String,
    val slug: String,
    val displayOrder: Int,
    val isFeatured: Boolean,
    val recipes: List<LibraryRecipe>,
)

data class LibraryRecipe(
    val id: String,
    val filterIds: List<String>,
    val recipe: Recipe,
)

data class RecipeFilterOptions(
    val cuisines: List<String> = emptyList(),
    val mealTypes: List<String> = emptyList(),
    val dietaryTags: List<String> = emptyList(),
    val difficulties: List<String> = emptyList(),
    val totalTimes: List<String> = emptyList(),
    val calorieRanges: List<String> = emptyList(),
    val servingSizes: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = cuisines.isEmpty() && mealTypes.isEmpty() && dietaryTags.isEmpty() &&
            difficulties.isEmpty() && totalTimes.isEmpty() && calorieRanges.isEmpty() &&
            servingSizes.isEmpty()
}

data class RecipeCollectionsResponse(
    val collections: List<RecipeCollection>,
    val filters: RecipeFilterOptions,
)

enum class RecipeFoodPreference(val title: String) {
    ALL("All"),
    VEGETARIAN("Veg"),
    NON_VEGETARIAN("Non-Veg");

    fun matches(recipe: Recipe): Boolean = when (this) {
        ALL -> true
        VEGETARIAN -> recipe.dietaryTags.any(::isVegetarianTag)
        NON_VEGETARIAN -> recipe.dietaryTags.none(::isVegetarianTag)
    }

    companion object {
        fun isVegetarianTag(tag: String): Boolean {
            val normalized = tag.trim().lowercase().replace('-', ' ')
            if (normalized.startsWith("non ") && "vegetarian" in normalized) return false
            return normalized == "vegan" || normalized == "vegetarian" ||
                normalized.endsWith(" vegetarian")
        }
    }
}

data class RecipeFilterSelection(
    val foodPreference: RecipeFoodPreference = RecipeFoodPreference.ALL,
    val cuisines: Set<String> = emptySet(),
    val mealTypes: Set<String> = emptySet(),
    val dietaryTags: Set<String> = emptySet(),
    val difficulties: Set<String> = emptySet(),
    val totalTimes: Set<String> = emptySet(),
    val calorieRanges: Set<String> = emptySet(),
    val servingSizes: Set<String> = emptySet(),
) {
    val count: Int
        get() = (if (foodPreference == RecipeFoodPreference.ALL) 0 else 1) +
            cuisines.size + mealTypes.size + dietaryTags.size + difficulties.size +
            totalTimes.size + calorieRanges.size + servingSizes.size

    val isEmpty: Boolean get() = count == 0

    fun matches(recipe: Recipe): Boolean =
        foodPreference.matches(recipe) &&
            matchesSingle(recipe.cuisine, cuisines) &&
            matchesAny(recipe.mealType, mealTypes) &&
            matchesAny(recipe.dietaryTags, dietaryTags) &&
            matchesSingle(recipe.difficulty, difficulties) &&
            matchesTotalTime(recipe) &&
            matchesCalories(recipe) &&
            matchesServingSize(recipe)

    private fun matchesSingle(value: String?, selected: Set<String>): Boolean =
        selected.isEmpty() || value != null && selected.any { it.equals(value, ignoreCase = true) }

    private fun matchesAny(values: List<String>, selected: Set<String>): Boolean =
        selected.isEmpty() || values.any { value -> selected.any { it.equals(value, ignoreCase = true) } }

    private fun matchesTotalTime(recipe: Recipe): Boolean {
        if (totalTimes.isEmpty()) return true
        val parts = listOfNotNull(recipe.prepTimeMinutes, recipe.cookTimeMinutes)
        if (parts.isEmpty()) return false
        val total = parts.sum()
        return totalTimes.any { range ->
            when (range) {
                "Under 30 min" -> total < 30
                "30–60 min" -> total in 30..60
                "Over 60 min" -> total > 60
                else -> false
            }
        }
    }

    private fun matchesCalories(recipe: Recipe): Boolean {
        if (calorieRanges.isEmpty()) return true
        val calories = recipe.caloriesPerServing ?: return false
        return calorieRanges.any { range ->
            when (range) {
                "Under 400 kcal" -> calories < 400
                "400–600 kcal" -> calories in 400..600
                "Over 600 kcal" -> calories > 600
                else -> false
            }
        }
    }

    private fun matchesServingSize(recipe: Recipe): Boolean = servingSizes.isEmpty() ||
        servingSizes.any { range ->
            when (range) {
                "1–2 servings" -> recipe.servings <= 2
                "3–4 servings" -> recipe.servings in 3..4
                "5+ servings" -> recipe.servings >= 5
                else -> false
            }
        }
}
