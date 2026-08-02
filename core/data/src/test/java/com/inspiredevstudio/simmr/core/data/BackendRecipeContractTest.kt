package com.inspiredevstudio.simmr.core.data

import com.inspiredevstudio.simmr.core.model.Ingredient
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeOptimization
import com.inspiredevstudio.simmr.core.model.RecipeStep
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendRecipeContractTest {
    @Test
    fun generationRequestMatchesBackendContract() {
        val request = BackendRecipeRequest.create(
            input = "tomato pasta",
            optimizations = setOf(RecipeOptimization.HIGHER_PROTEIN, RecipeOptimization.KID_FRIENDLY),
            userProfile = null,
        )

        assertEquals("tomato pasta", request.getString("input"))
        assertEquals(
            setOf("higher_protein", "kid_friendly"),
            request.getJSONArray("optimizationOptions").strings().toSet(),
        )
        assertTrue(request.isNull("userProfile"))
        assertEquals(setOf("input", "optimizationOptions", "userProfile"), request.keys().asSequence().toSet())
    }

    @Test
    fun userProfileKeepsSkippedAnswersEmpty() {
        val answers = JSONObject().put(
            "diet",
            JSONObject()
                .put("selectedOptionIds", JSONArray(listOf("vegetarian")))
                .put("otherText", "Low sodium"),
        )

        val profile = RecipeUserProfileJson.fromAnswers(answers)

        assertEquals(listOf("vegetarian", "Low sodium"), profile.getJSONArray("diet").strings())
        assertFalse(profile.has("cookingFrequency"))
        assertFalse(profile.has("cookingSkill"))
        assertFalse(profile.has("availableCookingTime"))
        assertFalse(profile.has("spicePreference"))
        assertFalse(profile.has("measurementSystem"))
        assertEquals(0, profile.getJSONArray("preferredCuisines").length())
    }

    @Test
    fun collectionsResponseDecodesRecipeAndServerFilters() {
        val recipe = Recipe(
            title = "Tomato Pasta",
            servings = 2,
            cuisine = "Italian",
            ingredients = listOf(Ingredient("Tomato")),
            steps = listOf(RecipeStep(1, "Cook", "Cook it")),
        )
        val response = JSONObject()
            .put("collections", JSONArray().put(
                JSONObject()
                    .put("id", "weeknight")
                    .put("name", "Weeknight")
                    .put("description", "Fast favourites")
                    .put("slug", "weeknight")
                    .put("displayOrder", 1)
                    .put("isFeatured", true)
                    .put("recipes", JSONArray().put(
                        JSONObject()
                            .put("id", "pasta")
                            .put("filterIds", JSONArray(listOf("italian")))
                            .put("recipe", JSONObject(RecipeJson.encode(recipe))),
                    )),
            ))
            .put("filters", JSONObject().put("cuisines", JSONArray(listOf("Italian"))))

        val decoded = RecipeCollectionsJson.decode(response)

        assertEquals("Weeknight", decoded.collections.single().name)
        assertEquals(recipe, decoded.collections.single().recipes.single().recipe)
        assertEquals(listOf("Italian"), decoded.filters.cuisines)
        assertTrue(decoded.filters.mealTypes.isEmpty())
    }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }
}
