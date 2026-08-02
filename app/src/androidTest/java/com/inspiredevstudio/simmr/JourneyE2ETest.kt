package com.inspiredevstudio.simmr

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.inspiredevstudio.simmr.core.data.RecipeRepository
import com.inspiredevstudio.simmr.core.data.SettingsStore
import com.inspiredevstudio.simmr.core.data.CookingSessionStore
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTheme
import com.inspiredevstudio.simmr.core.model.Ingredient
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeStep
import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.feature.cooking.CookingScreen
import com.inspiredevstudio.simmr.feature.home.HomeRoute
import com.inspiredevstudio.simmr.feature.recipe.RecipeOverviewScreen
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.delay

class JourneyE2ETest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun overviewToCookingToFinish() {
        var stage by mutableStateOf("home")
        val sessionStore = CookingSessionStore(compose.activity).also { it.clear() }
        var activeSession by mutableStateOf<CookingSession?>(null)
        compose.setContent {
            SimmrTheme {
                when (stage) {
                    "home" -> HomeRoute(
                        onOpenSession = {
                            activeSession = it
                            stage = "overview"
                        },
                        repository = FakeRepository(sample),
                        sessionStore = sessionStore,
                    )
                    "overview" -> RecipeOverviewScreen(sample, {}, { stage = "cooking" })
                    else -> CookingScreen(
                        session = activeSession!!.restarted().copy(recipe = sample),
                        sessionStore = sessionStore,
                        onBack = {},
                        onFinish = { stage = "finished" },
                    )
                }
            }
        }
        compose.onNodeWithText("Paste Recipe").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("tomato pasta")
        compose.onNodeWithText("tomato pasta").assertIsDisplayed()
        compose.onNodeWithTag("generate_recipe").assertIsDisplayed().assertIsEnabled().performClick()
        compose.onNodeWithText("Analysing your recipe…").assertIsDisplayed()
        compose.waitUntil(5_000) { stage == "overview" }
        compose.onNodeWithText("Tomato Pasta").assertIsDisplayed()
        compose.onNodeWithText("Tomato").performClick()
        compose.onNodeWithText("1 of 1 ingredients available").assertIsDisplayed()
        compose.onNodeWithText("Start Cooking").performClick()
        compose.onNodeWithText("Simmer sauce").assertIsDisplayed()
        compose.onNodeWithContentDescription("Unit converter").performClick()
        compose.onNodeWithText("Unit Converter").assertIsDisplayed()
        compose.onNodeWithTag("converter_done").assertIsDisplayed().performClick()
        compose.onNodeWithText("Unit Converter").assertDoesNotExist()
        compose.onNodeWithText("1:00").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Start Timer").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Finish").performClick()
        compose.runOnIdle { assertEquals("finished", stage) }
    }

    @Test fun savedApiKeyPromptDisappearsImmediately() {
        val settings = SettingsStore(compose.activity)
        val sessionStore = CookingSessionStore(compose.activity).also { it.clear() }
        settings.clearApiKey()
        compose.setContent {
            SimmrTheme {
                HomeRoute(
                    onOpenSession = {},
                    repository = FakeRepository(sample),
                    sessionStore = sessionStore,
                )
            }
        }
        compose.onNodeWithText("Paste Recipe").performClick()
        compose.onNodeWithText("Add your OpenAI API key to generate recipes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").performScrollTo().performClick()
        compose.onNodeWithTag("api_key_input").performTextInput("sk-test-key")
        compose.onNodeWithTag("save_api_key").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.onNodeWithText("Add your OpenAI API key to generate recipes").assertDoesNotExist()
        settings.clearApiKey()
    }

    private val sample = Recipe(
        title = "Tomato Pasta", servings = 2,
        ingredients = listOf(Ingredient("Tomato", 2.0, "cup")),
        steps = listOf(RecipeStep(1, "Simmer sauce", "Simmer until thick.", listOf("Tomato"), 60)),
    )

    private class FakeRepository(private val recipe: Recipe) : RecipeRepository {
        override suspend fun generate(input: String, optimizations: Set<com.inspiredevstudio.simmr.core.model.RecipeOptimization>): Recipe {
            delay(500)
            return recipe
        }
    }
}
