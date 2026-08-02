@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inspiredevstudio.simmr.feature.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inspiredevstudio.simmr.core.data.OpenAIRecipeRepository
import com.inspiredevstudio.simmr.core.data.RecipeRepository
import com.inspiredevstudio.simmr.core.data.RecipePrompt
import com.inspiredevstudio.simmr.core.data.SettingsStore
import com.inspiredevstudio.simmr.core.data.CookingSessionStore
import com.inspiredevstudio.simmr.core.data.FirebaseAuthenticationManager
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrPrimaryButton
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrSecondaryButton
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrStickyFooter
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrColors
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrLayout
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrRadius
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrSpacing
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrStroke
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTextStyles
import com.inspiredevstudio.simmr.core.model.Recipe
import com.inspiredevstudio.simmr.core.model.RecipeOptimization
import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.core.model.CookingSessionStatus
import java.util.concurrent.TimeUnit
import com.inspiredevstudio.simmr.feature.onboarding.ui.OnboardingRoute
import com.inspiredevstudio.simmr.feature.auth.GoogleLoginRoute
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(
    onOpenSession: (CookingSession) -> Unit,
    authenticationManager: FirebaseAuthenticationManager = FirebaseAuthenticationManager.instance,
    webClientId: String = "",
    repository: RecipeRepository? = null,
    sessionStore: CookingSessionStore? = null,
) {
    val context = LocalContext.current
    val settings = remember(context) { SettingsStore(context) }
    val resolvedSessionStore = remember(context, sessionStore) {
        sessionStore ?: CookingSessionStore(context)
    }
    val resolvedRepository = remember(context, repository) {
        repository ?: OpenAIRecipeRepository(context)
    }
    val factory = remember(resolvedRepository, resolvedSessionStore) {
        HomeViewModelFactory(resolvedRepository, settings, resolvedSessionStore)
    }
    val viewModel: HomeViewModel = viewModel(
        key = "simmr-home-${repository?.javaClass?.name ?: "default"}",
        factory = factory,
    )
    val currentUser by authenticationManager.currentUser.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    var showNewRecipeSheet by remember { mutableStateOf(false) }
    var importSource by remember { mutableStateOf<RecipeImportSource?>(null) }
    var entryMode by remember { mutableStateOf<NewRecipeMode?>(null) }

    // Interactive sign-in restores Firestore before publishing currentUser.
    // Reload Home on that transition so restored sessions appear immediately.
    LaunchedEffect(currentUser?.uid) { viewModel.refreshSessions() }

    if (entryMode == null) {
        HomeDashboard(
            state = viewModel.state,
            onOpenSession = onOpenSession,
            onDeleteSession = viewModel::deleteSession,
            onNewRecipe = { showNewRecipeSheet = true },
            onCreationOption = { option ->
                when (option) {
                    RecipeCreationOption.CAMERA -> {
                        viewModel.resetInput()
                        importSource = RecipeImportSource.CAMERA
                    }
                    RecipeCreationOption.PHOTOS -> {
                        viewModel.resetInput()
                        importSource = RecipeImportSource.PHOTOS
                    }
                    RecipeCreationOption.PASTE -> {
                        viewModel.resetInput()
                        entryMode = NewRecipeMode.PASTE
                    }
                    RecipeCreationOption.DISH_NAME -> {
                        viewModel.resetInput()
                        entryMode = NewRecipeMode.DISH_NAME
                    }
                }
            },
            onSettings = { showSettings = true },
        )
    } else {
        NewRecipeScreen(
            mode = entryMode!!,
            state = viewModel.state,
            onInputChange = viewModel::updateInput,
            onToggleOptimization = viewModel::toggle,
            onGenerate = {
                viewModel.generate { recipe ->
                    entryMode = null
                    onOpenSession(viewModel.saveGeneratedRecipe(recipe))
                }
            },
            onBack = { entryMode = null },
            onSettings = { showSettings = true },
        )
    }
    if (showNewRecipeSheet) {
        NewRecipeOptionsSheet(
            onSelect = { option ->
                showNewRecipeSheet = false
                when (option) {
                    RecipeCreationOption.CAMERA -> {
                        viewModel.resetInput()
                        importSource = RecipeImportSource.CAMERA
                    }
                    RecipeCreationOption.PHOTOS -> {
                        viewModel.resetInput()
                        importSource = RecipeImportSource.PHOTOS
                    }
                    RecipeCreationOption.PASTE -> {
                        viewModel.resetInput()
                        entryMode = NewRecipeMode.PASTE
                    }
                    RecipeCreationOption.DISH_NAME -> {
                        viewModel.resetInput()
                        entryMode = NewRecipeMode.DISH_NAME
                    }
                }
            },
            onDismiss = { showNewRecipeSheet = false },
        )
    }
    if (showSettings) {
        SettingsSheet(
            settings = settings,
            authenticationManager = authenticationManager,
            webClientId = webClientId,
            onApiKeyChanged = viewModel::refreshApiKey,
            onDismiss = {
                showSettings = false
                viewModel.refreshApiKey()
            },
        )
    }
    importSource?.let { source ->
        RecipeImportFlow(
            initialSource = source,
            optimizations = viewModel.state.optimizations,
            repository = resolvedRepository,
            onRecipeReady = {
                importSource = null
                onOpenSession(viewModel.saveGeneratedRecipe(it))
            },
            onCancel = { importSource = null },
        )
    }
}

private enum class NewRecipeMode(val title: String, val placeholder: String) {
    PASTE("Paste Recipe", "Paste your recipe here…"),
    DISH_NAME("Type Dish Name", "e.g. \"spicy chicken curry\""),
}

private enum class RecipeCreationOption { CAMERA, PHOTOS, PASTE, DISH_NAME }

@Composable
private fun NewRecipeScreen(
    mode: NewRecipeMode,
    state: HomeUiState,
    onInputChange: (String) -> Unit,
    onToggleOptimization: (RecipeOptimization) -> Unit,
    onGenerate: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(SimmrColors.CreamBackground).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().widthIn(max = SimmrLayout.ContentMaxWidth)
                    .align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState())
                    .padding(SimmrSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Lg),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBackIosNew, "Back", tint = SimmrColors.TextDark)
                    }
                    Text(mode.title, Modifier.weight(1f), style = SimmrTextStyles.Headline)
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, "Settings", tint = SimmrColors.TextDark)
                    }
                }
                SimmrTextArea(value = state.input, onValueChange = onInputChange, placeholder = mode.placeholder)
                Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                    Text("Select what to optimize", style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                        RecipeOptimization.entries.forEach { option ->
                            val selected = option in state.optimizations
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            Surface(
                                onClick = { onToggleOptimization(option) },
                                modifier = Modifier.scale(if (pressed) 0.94f else 1f),
                                shape = RoundedCornerShape(SimmrRadius.Pill),
                                color = if (selected) SimmrColors.Coral else SimmrColors.Tint,
                                contentColor = if (selected) androidx.compose.ui.graphics.Color.White else SimmrColors.Coral,
                                border = if (selected) null else BorderStroke(SimmrStroke.Regular, SimmrColors.Coral.copy(alpha = 0.35f)),
                                interactionSource = interactionSource,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = SimmrSpacing.Sm, vertical = SimmrSpacing.Xs),
                                    horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xxs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle,
                                        null,
                                        Modifier.size(16.dp),
                                    )
                                    Text(option.label, style = SimmrTextStyles.Footnote)
                                }
                            }
                        }
                    }
                }
                if (!state.hasApiKey) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(SimmrRadius.Md)).background(SimmrColors.Tint)
                            .clickable(role = Role.Button, onClick = onSettings).padding(SimmrSpacing.Sm),
                        horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Key, null, tint = SimmrColors.TextDark)
                        Text("Add your OpenAI API key to generate recipes", Modifier.weight(1f), style = SimmrTextStyles.Footnote)
                        Text("›", style = SimmrTextStyles.Title3)
                    }
                }
                state.error?.let { Text(it, style = SimmrTextStyles.Footnote, color = SimmrColors.Coral) }
            }
            SimmrStickyFooter {
                SimmrPrimaryButton(
                    onClick = onGenerate,
                    enabled = state.canGenerate,
                    modifier = Modifier.testTag("generate_recipe"),
                ) {
                    Text(if (state.isGenerating) "Generating…" else "Generate Recipe", style = SimmrTextStyles.Headline)
                }
            }
        }
        if (state.isGenerating) {
            RecipeGeneratingOverlay()
        }
    }
}

@Composable
private fun HomeDashboard(
    state: HomeUiState,
    onOpenSession: (CookingSession) -> Unit,
    onDeleteSession: (CookingSession) -> Unit,
    onNewRecipe: () -> Unit,
    onCreationOption: (RecipeCreationOption) -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(SimmrColors.CreamBackground).safeDrawingPadding(),
    ) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().widthIn(max = SimmrLayout.ContentMaxWidth)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(SimmrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(HomeCopy.TITLE, style = SimmrTextStyles.LargeTitle, color = SimmrColors.TextDark)
                        Text(HomeCopy.SUBTITLE, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, "Settings", tint = SimmrColors.TextDark)
                    }
                }
            }
            state.resumableSession?.let { session ->
                item { ContinueCookingCard(session) { onOpenSession(session) } }
            }
            if (state.sessions.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
                            CreationTile("📷", "Scan with Camera", Modifier.weight(1f)) {
                                onCreationOption(RecipeCreationOption.CAMERA)
                            }
                            CreationTile("🖼", "Import Photos", Modifier.weight(1f)) {
                                onCreationOption(RecipeCreationOption.PHOTOS)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
                            CreationTile("📋", "Paste Recipe", Modifier.weight(1f)) {
                                onCreationOption(RecipeCreationOption.PASTE)
                            }
                            CreationTile("🍳", "Type Dish Name", Modifier.weight(1f)) {
                                onCreationOption(RecipeCreationOption.DISH_NAME)
                            }
                        }
                    }
                }
            } else {
                item { Text("Recent Recipes", style = SimmrTextStyles.Headline, color = SimmrColors.TextDark) }
                items(state.sessions, key = { it.id }) { session ->
                    RecentSessionRow(
                        session = session,
                        onOpen = { onOpenSession(session) },
                        onDelete = { onDeleteSession(session) },
                    )
                }
            }
        }
        if (state.sessions.isNotEmpty()) {
            SimmrStickyFooter {
                SimmrPrimaryButton(onClick = onNewRecipe) {
                    Icon(Icons.Rounded.AddCircle, null)
                    Spacer(Modifier.size(SimmrSpacing.Xs))
                    Text("New Recipe", style = SimmrTextStyles.Headline)
                }
            }
        }
    }
}

@Composable
private fun CreationTile(
    emoji: String,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(SimmrRadius.Lg),
        color = SimmrColors.CreamCard,
        border = BorderStroke(SimmrStroke.Hairline, SimmrColors.Border),
    ) {
        Column(
            Modifier.padding(vertical = SimmrSpacing.Md, horizontal = SimmrSpacing.Xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
        ) {
            Text(emoji, style = SimmrTextStyles.Title)
            Text(title, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextDark)
        }
    }
}

@Composable
private fun ContinueCookingCard(session: CookingSession, onClick: () -> Unit) {
    val step = (session.currentStepIndex + 1).coerceAtMost(session.recipe.steps.size)
    val total = session.recipe.steps.size.coerceAtLeast(1)
    val remainingLabel = session.timerEndMillis?.takeIf { session.isTimerRunning }?.let {
        val seconds = ((it - System.currentTimeMillis()).coerceAtLeast(0) + 999) / 1000
        if (seconds > 0) " · ⏱ ${((seconds + 59) / 60)} min remaining" else ""
    }.orEmpty()
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SimmrRadius.Lg),
        color = SimmrColors.CreamCard,
        border = BorderStroke(SimmrStroke.Hairline, SimmrColors.Border),
    ) {
        Column(
            Modifier.padding(SimmrSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = SimmrColors.Coral)
                Spacer(Modifier.size(SimmrSpacing.Xs))
                Text("Continue Cooking", Modifier.weight(1f), style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
                Icon(Icons.Rounded.ChevronRight, null, tint = SimmrColors.TextMuted)
            }
            Text(session.recipe.title, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
            androidx.compose.material3.LinearProgressIndicator(
                progress = { step.toFloat() / total },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(SimmrRadius.Pill)),
                color = SimmrColors.Coral,
                trackColor = SimmrColors.Border,
                drawStopIndicator = {},
            )
            Text(
                "Step $step of $total$remainingLabel",
                style = SimmrTextStyles.Caption,
                color = SimmrColors.TextMuted,
            )
        }
    }
}

@Composable
private fun RecentSessionRow(
    session: CookingSession,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val inProgress = session.status == CookingSessionStatus.ACTIVE ||
        session.status == CookingSessionStatus.PAUSED
    val status = when (session.status) {
        CookingSessionStatus.ACTIVE, CookingSessionStatus.PAUSED -> "In Progress"
        CookingSessionStatus.NOT_STARTED -> "Not Started"
        CookingSessionStatus.COMPLETED -> "Completed"
    }
    val icon = when (session.status) {
        CookingSessionStatus.ACTIVE, CookingSessionStatus.PAUSED -> Icons.Rounded.LocalFireDepartment
        CookingSessionStatus.NOT_STARTED -> Icons.Rounded.Bookmark
        CookingSessionStatus.COMPLETED -> Icons.Rounded.CheckCircle
    }
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SimmrRadius.Md),
        color = SimmrColors.CreamCard,
    ) {
        Row(
            Modifier.padding(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
        ) {
            Icon(icon, null, tint = if (inProgress) SimmrColors.Coral else SimmrColors.TextMuted)
            Column(Modifier.weight(1f)) {
                Text(session.recipe.title, style = SimmrTextStyles.Body, color = SimmrColors.TextDark)
                Text(
                    "$status · ${relativeDayLabel(session.updatedAtMillis)}",
                    style = SimmrTextStyles.Caption,
                    color = SimmrColors.TextMuted,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Delete, "Delete", tint = SimmrColors.TextMuted)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = SimmrColors.TextMuted)
        }
    }
}

@Composable
private fun NewRecipeOptionsSheet(
    onSelect: (RecipeCreationOption) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SimmrColors.CreamBackground,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Md),
        ) {
            Text("New Recipe", style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
            listOf(
                Triple("📷", "Scan with Camera", RecipeCreationOption.CAMERA),
                Triple("🖼", "Import Photos", RecipeCreationOption.PHOTOS),
                Triple("📋", "Paste Recipe", RecipeCreationOption.PASTE),
                Triple("🍳", "Type Dish Name", RecipeCreationOption.DISH_NAME),
            ).forEach { (emoji, title, option) ->
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(SimmrRadius.Md),
                    color = SimmrColors.CreamCard,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(emoji, style = SimmrTextStyles.Title2)
                        Spacer(Modifier.size(SimmrSpacing.Sm))
                        Text(title, Modifier.weight(1f), style = SimmrTextStyles.BodyMedium)
                        Icon(Icons.Rounded.ChevronRight, null, tint = SimmrColors.TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(SimmrSpacing.Sm))
        }
    }
}

private fun relativeDayLabel(timeMillis: Long): String {
    val days = TimeUnit.MILLISECONDS.toDays(
        (System.currentTimeMillis() - timeMillis).coerceAtLeast(0),
    )
    return when (days) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> "$days days ago"
    }
}

@Composable
internal fun SimmrTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Int = 260,
    password: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().height(height.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(SimmrRadius.Lg)).background(SimmrColors.CreamCard)
            .border(SimmrStroke.Regular, if (focused) SimmrColors.Coral else SimmrColors.Border, RoundedCornerShape(SimmrRadius.Lg))
            .padding(SimmrSpacing.Md),
        textStyle = SimmrTextStyles.Body.copy(color = SimmrColors.TextDark),
        cursorBrush = SolidColor(SimmrColors.Coral),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = SimmrTextStyles.Body, color = SimmrColors.TextMuted); inner() } },
    )
}

@Composable
private fun SettingsSheet(
    settings: SettingsStore,
    authenticationManager: FirebaseAuthenticationManager,
    webClientId: String,
    onApiKeyChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var apiKey by remember { mutableStateOf(settings.apiKey().orEmpty()) }
    var isSaved by remember { mutableStateOf(settings.hasApiKey()) }
    var prompt by remember { mutableStateOf(settings.promptOverride() ?: RecipePrompt.DEFAULT) }
    var promptSaved by remember { mutableStateOf(false) }
    var editProfile by remember { mutableStateOf(false) }
    var showLogin by remember { mutableStateOf(false) }
    var accountError by remember { mutableStateOf<String?>(null) }
    val currentUser by authenticationManager.currentUser.collectAsState()
    val scope = rememberCoroutineScope()

    if (editProfile) {
        Box(Modifier.fillMaxSize().background(SimmrColors.CreamBackground)) {
            OnboardingRoute(onComplete = { editProfile = false }, isEditing = true)
        }
        return
    }
    if (showLogin) {
        GoogleLoginRoute(
            webClientId = webClientId,
            authenticationManager = authenticationManager,
            onComplete = { showLogin = false },
        )
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SimmrColors.CreamBackground) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState()).padding(SimmrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Lg),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", Modifier.weight(1f), style = SimmrTextStyles.Title, color = SimmrColors.TextDark)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Done") }
            }
            SettingsHeader(
                "Account",
                currentUser?.email?.let { "Signed in as $it" }
                    ?: "Not signed in — your recipes and cooking history stay on this device only.",
            )
            if (currentUser != null) {
                SimmrSecondaryButton(
                    onClick = {
                        scope.launch {
                            accountError = runCatching { authenticationManager.signOut(context) }
                                .exceptionOrNull()?.localizedMessage
                        }
                    },
                ) { Text("Sign Out", color = SimmrColors.Coral) }
            } else {
                SimmrSecondaryButton(onClick = { showLogin = true }) { Text("Sign In") }
            }
            accountError?.let {
                Text(it, style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
            }
            HorizontalDivider(color = SimmrColors.Border)
            SettingsHeader("OpenAI API Key", "Simmr uses your own OpenAI key to parse recipes. It's encrypted and stored only on this device.")
            SimmrTextArea(
                apiKey,
                { apiKey = it },
                "sk-...",
                modifier = Modifier.testTag("api_key_input"),
                height = 56,
                password = true,
            )
            if (isSaved) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.CheckCircle, null, tint = SimmrColors.Amber); Text(" Key saved", style = SimmrTextStyles.Footnote) }
            SimmrPrimaryButton(
                onClick = {
                    settings.saveApiKey(apiKey)
                    isSaved = settings.hasApiKey()
                    onApiKeyChanged()
                },
                enabled = apiKey.isNotBlank(),
                modifier = Modifier.testTag("save_api_key"),
            ) { Text("Save") }
            if (isSaved) SimmrSecondaryButton(onClick = {
                settings.clearApiKey()
                apiKey = ""
                isSaved = false
                onApiKeyChanged()
            }) { Text("Remove Key", color = SimmrColors.Coral) }
            Text(
                "Get an API key from platform.openai.com",
                Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.openai.com/api-keys"))) },
                style = SimmrTextStyles.Footnote,
                color = SimmrColors.Coral,
            )
            HorizontalDivider(color = SimmrColors.Border)
            SettingsHeader("Kitchen Profile", "Update your cooking habits, dietary needs, and taste preferences.")
            SimmrSecondaryButton(onClick = { editProfile = true }) { Text("Edit Kitchen Profile") }
            HorizontalDivider(color = SimmrColors.Border)
            SettingsHeader("Recipe Prompt", "For testing only — edit the system prompt sent to OpenAI.")
            SimmrTextArea(prompt, { prompt = it; promptSaved = false }, "System prompt", height = 260)
            if (promptSaved) Text("Prompt saved", style = SimmrTextStyles.Footnote, color = SimmrColors.Amber)
            SimmrPrimaryButton(onClick = { settings.savePromptOverride(prompt); promptSaved = true }) { Text("Save Prompt") }
            SimmrSecondaryButton(onClick = { settings.savePromptOverride(null); prompt = RecipePrompt.DEFAULT; promptSaved = true }) { Text("Reset to Default") }
            Spacer(Modifier.height(SimmrSpacing.Xl))
        }
    }
}

@Composable
private fun SettingsHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xxs)) {
        Text(title, style = SimmrTextStyles.Title3, color = SimmrColors.TextDark)
        Text(subtitle, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
    }
}
