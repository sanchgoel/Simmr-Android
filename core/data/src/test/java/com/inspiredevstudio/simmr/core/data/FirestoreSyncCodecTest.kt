package com.inspiredevstudio.simmr.core.data

import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.core.model.CookingSessionStatus
import com.inspiredevstudio.simmr.core.model.Ingredient
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeStep
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Date

class FirestoreSyncCodecTest {
    @Test
    fun cookingSession_roundTripsUsingIosCompatibleFieldNames() {
        val session = CookingSession(
            id = "5FBAA359-EEB1-46DD-96A6-863CD81B8E99",
            recipe = Recipe(
                title = "Dal",
                servings = 2,
                ingredients = listOf(Ingredient(name = "Lentils", quantity = 1.0, unit = "cup")),
                steps = listOf(RecipeStep(1, "Simmer", "Cook until tender", timerSeconds = 900)),
            ),
            currentStepIndex = 1,
            completedStepIndices = setOf(0),
            servings = 4,
            timerEndMillis = 1_800_000L,
            timerRemainingSeconds = 300,
            isTimerRunning = true,
            timerTotalOverride = 900,
            activeTimerStepIndex = 0,
            startedAtMillis = 1_000_000L,
            updatedAtMillis = 1_200_000L,
            status = CookingSessionStatus.PAUSED,
        )

        val encoded = FirestoreSessionCodec.encode(session)
        assertEquals("paused", encoded["status"])
        assertEquals(Date(1_800_000L), encoded["timerEndDate"])
        assertFalse(encoded.containsKey("timerEndMillis"))

        assertEquals(session, FirestoreSessionCodec.decode(encoded, "ignored-document-id"))
    }

    @Test
    fun kitchenProfile_roundTripsCompletedAtAsFirestoreDate() {
        val profile = JSONObject(
            """{"answers":{"diet":{"selectedOptionIds":["vegetarian"],"otherText":""}},"isComplete":true,"completedAt":123456}""",
        )

        val encoded = FirestoreProfileCodec.encode(profile)
        assertEquals(Date(123456L), encoded["completedAt"])

        val decoded = FirestoreProfileCodec.decode(encoded)
        assertEquals(true, decoded.getBoolean("isComplete"))
        assertEquals(123456L, decoded.getLong("completedAt"))
        assertEquals(
            "vegetarian",
            decoded.getJSONObject("answers").getJSONObject("diet")
                .getJSONArray("selectedOptionIds").getString(0),
        )
    }
}
