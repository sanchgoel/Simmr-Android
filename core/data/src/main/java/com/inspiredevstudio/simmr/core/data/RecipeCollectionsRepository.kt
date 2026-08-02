package com.inspiredevstudio.simmr.core.data

import com.inspiredevstudio.simmr.core.model.LibraryRecipe
import com.inspiredevstudio.simmr.core.model.RecipeCollection
import com.inspiredevstudio.simmr.core.model.RecipeCollectionsResponse
import com.inspiredevstudio.simmr.core.model.RecipeFilterOptions
import org.json.JSONArray
import org.json.JSONObject

interface RecipeCollectionsRepository {
    suspend fun fetchRecipeCollections(): RecipeCollectionsResponse
}

class BackendRecipeCollectionsRepository(
    apiKey: String,
    private val client: BackendApiClient = BackendApiClient(apiKey),
) : RecipeCollectionsRepository {
    override suspend fun fetchRecipeCollections(): RecipeCollectionsResponse =
        RecipeCollectionsJson.decode(client.get("/v1/recipe-collections"))
}

internal object RecipeCollectionsJson {
    fun decode(root: JSONObject): RecipeCollectionsResponse {
        val collections = root.optJSONArray("collections").objects().map { collection ->
            RecipeCollection(
                id = collection.getString("id"),
                name = collection.getString("name"),
                description = collection.optString("description"),
                slug = collection.optString("slug"),
                displayOrder = collection.optInt("displayOrder"),
                isFeatured = collection.optBoolean("isFeatured"),
                recipes = collection.optJSONArray("recipes").objects().map { libraryRecipe ->
                    LibraryRecipe(
                        id = libraryRecipe.getString("id"),
                        filterIds = libraryRecipe.optJSONArray("filterIds").strings(),
                        recipe = RecipeJson.decode(libraryRecipe.getJSONObject("recipe").toString()),
                    )
                },
            )
        }
        val filters = root.optJSONObject("filters") ?: JSONObject()
        return RecipeCollectionsResponse(
            collections = collections,
            filters = RecipeFilterOptions(
                cuisines = filters.optJSONArray("cuisines").strings(),
                mealTypes = filters.optJSONArray("mealTypes").strings(),
                dietaryTags = filters.optJSONArray("dietaryTags").strings(),
                difficulties = filters.optJSONArray("difficulties").strings(),
                totalTimes = filters.optJSONArray("totalTimes").strings(),
                calorieRanges = filters.optJSONArray("calorieRanges").strings(),
                servingSizes = filters.optJSONArray("servingSizes").strings(),
            ),
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        this?.let { array -> List(array.length()) { array.getJSONObject(it) } }.orEmpty()

    private fun JSONArray?.strings(): List<String> =
        this?.let { array -> List(array.length()) { array.getString(it) } }.orEmpty()
}
