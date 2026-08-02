package com.inspiredevstudio.simmr.core.data

import android.content.Context
import com.inspiredevstudio.simmr.core.model.AppConstants
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeOptimization
import org.json.JSONArray
import org.json.JSONObject

interface RecipeRepository {
    suspend fun generate(input: String, optimizations: Set<RecipeOptimization>): Recipe
}

class BackendRecipeRepository(
    context: Context,
    apiKey: String,
    private val client: BackendApiClient = BackendApiClient(apiKey),
) : RecipeRepository {
    private val appContext = context.applicationContext

    override suspend fun generate(input: String, optimizations: Set<RecipeOptimization>): Recipe {
        val response = client.post(
            path = "/v1/recipes/generate",
            body = BackendRecipeRequest.create(
                input = input,
                optimizations = optimizations,
                userProfile = kitchenProfileJson(),
            ),
        )
        return runCatching { RecipeJson.decode(response.getJSONObject("recipe").toString()) }
            .getOrElse { throw BackendApiException.MalformedResponse(it) }
    }

    private fun kitchenProfileJson(): JSONObject? = runCatching {
        val raw = appContext.getSharedPreferences(
            AppConstants.Storage.KITCHEN_PROFILE_FILE,
            Context.MODE_PRIVATE,
        ).getString(AppConstants.Storage.KITCHEN_PROFILE_KEY, null) ?: return null
        val root = JSONObject(raw)
        if (!root.optBoolean("isComplete")) return null
        RecipeUserProfileJson.fromAnswers(root.optJSONObject("answers") ?: JSONObject())
    }.getOrNull()
}

internal object BackendRecipeRequest {
    fun create(
        input: String,
        optimizations: Set<RecipeOptimization>,
        userProfile: JSONObject?,
    ): JSONObject = JSONObject()
        .put("input", input)
        .put("optimizationOptions", JSONArray(optimizations.map { it.apiValue }))
        .put("userProfile", userProfile ?: JSONObject.NULL)
}

internal object RecipeUserProfileJson {
    fun fromAnswers(answers: JSONObject): JSONObject {
        fun values(questionId: String): JSONArray {
            val answer = answers.optJSONObject(questionId) ?: return JSONArray()
            val selected = answer.optJSONArray("selectedOptionIds") ?: JSONArray()
            val values = JSONArray(List(selected.length()) { selected.getString(it) })
            answer.optString("otherText").trim().takeIf(String::isNotEmpty)?.let(values::put)
            return values
        }
        fun single(questionId: String): String? = values(questionId).let {
            if (it.length() > 0) it.getString(0) else null
        }
        return JSONObject()
            .put("cooksFor", values("cook_for"))
            .put("cookingMotivations", values("why_cook"))
            .put("cookingFrustrations", values("frustration"))
            .put("availableAppliances", values("appliances"))
            .put("mealsCooked", values("meals_cooked"))
            .put("diet", values("diet"))
            .put("foodAllergies", values("allergies"))
            .put("medicalConditions", values("medical_conditions"))
            .put("foodsToAvoid", values("foods_avoided"))
            .put("nutritionGoals", values("nutrition_goals"))
            .put("preferredCuisines", values("cuisines"))
            .put("assistantPreferences", values("ai_help"))
            .apply {
                single("cook_frequency")?.let { put("cookingFrequency", it) }
                single("confidence")?.let { put("cookingSkill", it) }
                single("time_available")?.let { put("availableCookingTime", it) }
                single("spice_level")?.let { put("spicePreference", it) }
                single("measurement_units")?.let { put("measurementSystem", it) }
            }
    }
}

private val RecipeOptimization.apiValue: String
    get() = when (this) {
        RecipeOptimization.LOWER_CALORIES -> "lower_calories"
        RecipeOptimization.HIGHER_PROTEIN -> "higher_protein"
        RecipeOptimization.LOWER_SUGAR -> "lower_sugar"
        RecipeOptimization.LOW_CARB -> "low_carb"
        RecipeOptimization.DAIRY_FREE -> "dairy_free"
        RecipeOptimization.SPICIER -> "spicier"
        RecipeOptimization.KID_FRIENDLY -> "kid_friendly"
    }
