package com.example.simmr.feature.recipe

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.simmr.core.data.InstamartAddress
import com.example.simmr.core.data.InstamartCart
import com.example.simmr.core.data.InstamartCartItem
import com.example.simmr.core.data.InstamartPaymentMethod
import com.example.simmr.core.data.InstamartPaymentOptions
import com.example.simmr.core.data.InstamartRepository
import com.example.simmr.core.data.InstamartVariant
import com.example.simmr.core.data.LocalInstamartRepository
import com.example.simmr.core.designsystem.components.SimmrCard
import com.example.simmr.core.designsystem.components.SimmrPrimaryButton
import com.example.simmr.core.designsystem.components.SimmrStickyFooter
import com.example.simmr.core.designsystem.theme.SimmrColors
import com.example.simmr.core.designsystem.theme.SimmrRadius
import com.example.simmr.core.designsystem.theme.SimmrSpacing
import com.example.simmr.core.designsystem.theme.SimmrTextStyles
import com.example.simmr.core.model.Ingredient
import com.example.simmr.core.model.Recipe
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private enum class InstamartSheetPage { Products, Cart, Payment }

@Composable
fun RecipeOverviewScreen(
    recipe: Recipe,
    onBack: () -> Unit,
    onStartCooking: (Recipe) -> Unit,
) = RecipeOverviewScreen(recipe, onBack, onStartCooking, null)

@Composable
fun RecipeOverviewScreen(
    recipe: Recipe,
    onBack: () -> Unit,
    onStartCooking: (Recipe) -> Unit,
    instamartRepository: InstamartRepository?,
) {
    val repository = remember(instamartRepository) { instamartRepository ?: LocalInstamartRepository() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var servings by remember(recipe) { mutableIntStateOf(recipe.servings) }
    var checkedNames by remember(recipe) { mutableStateOf(emptySet<String>()) }
    var selectedAddress by remember { mutableStateOf<InstamartAddress?>(null) }
    var choosingAddress by remember { mutableStateOf(false) }
    var shoppingIngredient by remember { mutableStateOf<Ingredient?>(null) }
    var addresses by remember { mutableStateOf<List<InstamartAddress>>(emptyList()) }
    var variants by remember { mutableStateOf<List<InstamartVariant>>(emptyList()) }
    var cartQuantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var ingredientVariantIds by remember { mutableStateOf<Map<String, Set<String>>>(emptyMap()) }
    var cartReview by remember { mutableStateOf<InstamartCart?>(null) }
    var paymentOptions by remember { mutableStateOf<InstamartPaymentOptions?>(null) }
    var selectedPaymentId by remember { mutableStateOf<String?>(null) }
    var sheetPage by remember { mutableStateOf(InstamartSheetPage.Products) }
    var updatingSpinId by remember { mutableStateOf<String?>(null) }
    var loggingOut by remember { mutableStateOf(false) }
    var shoppingBusy by remember { mutableStateOf(false) }
    var shoppingError by remember { mutableStateOf<String?>(null) }
    val scaled = remember(recipe, servings) { recipe.scaledTo(servings) }
    val sections = remember(scaled) { scaled.ingredients.groupBy { it.section } }

    fun searchAt(address: InstamartAddress, ingredient: Ingredient) {
        selectedAddress = address
        choosingAddress = false
        variants = emptyList()
        shoppingError = null
        shoppingBusy = true
        scope.launch {
            runCatching { repository.search(address.id, ingredient.name) }
                .onSuccess { results ->
                    variants = results
                    ingredientVariantIds = ingredientVariantIds.toMutableMap().apply {
                        put(ingredient.name, results.map { it.spinId }.toSet())
                    }
                    val cart = runCatching { repository.cart() }.getOrNull()
                    cartReview = cart
                    cartQuantities = cart?.items.orEmpty().associate { it.spinId to it.quantity }
                    if (results.isEmpty()) shoppingError = "No matching Instamart items found."
                }
                .onFailure {
                    shoppingError = it.message ?: "Couldn't search Instamart."
                    if (it.message?.contains("not serviceable", ignoreCase = true) == true) {
                        choosingAddress = true
                        sheetPage = InstamartSheetPage.Products
                        variants = emptyList()
                    }
                }
            shoppingBusy = false
        }
    }

    fun startShopping(ingredient: Ingredient) {
        shoppingIngredient = ingredient
        sheetPage = InstamartSheetPage.Products
        variants = emptyList()
        shoppingError = null
        selectedAddress?.let { searchAt(it, ingredient); return }
        choosingAddress = true
        shoppingBusy = true
        scope.launch {
            runCatching { repository.addresses() }
                .onSuccess {
                    addresses = it
                    if (it.isEmpty()) shoppingError = "Add a delivery address in Swiggy before shopping."
                }
                .onFailure { shoppingError = it.message ?: "Couldn't load Swiggy addresses." }
            shoppingBusy = false
        }
    }

    fun setCartQuantity(spinId: String, quantity: Int) {
        val address = selectedAddress ?: return
        updatingSpinId = spinId
        shoppingError = null
        scope.launch {
            runCatching { repository.setCartQuantity(address.id, spinId, quantity) }
                .onSuccess { confirmedCart ->
                    cartReview = confirmedCart
                    cartQuantities = confirmedCart.items.associate { it.spinId to it.quantity }
                }
                .onFailure {
                    shoppingError = it.message ?: "Couldn't update the Instamart cart."
                    if (it.message?.contains("not serviceable", ignoreCase = true) == true) {
                        choosingAddress = true
                        sheetPage = InstamartSheetPage.Products
                        variants = emptyList()
                    }
                }
            updatingSpinId = null
        }
    }

    fun reviewCart() {
        sheetPage = InstamartSheetPage.Cart
        shoppingError = null
        shoppingBusy = true
        scope.launch {
            runCatching { repository.cart() }
                .onSuccess { cart ->
                    cartReview = cart
                    cartQuantities = cart.items.associate { it.spinId to it.quantity }
                    if (cart.items.isEmpty()) shoppingError = "Your Instamart cart is empty."
                }
                .onFailure { shoppingError = it.message ?: "Couldn't load the Instamart cart." }
            shoppingBusy = false
        }
    }

    fun showPaymentOptions() {
        sheetPage = InstamartSheetPage.Payment
        shoppingError = null
        shoppingBusy = true
        scope.launch {
            runCatching { repository.paymentOptions() }
                .onSuccess { options ->
                    paymentOptions = options
                    selectedPaymentId = options.methods.firstOrNull { it.enabled }?.id
                    if (options.methods.isEmpty()) shoppingError = "No payment methods are available for this cart."
                }
                .onFailure { shoppingError = it.message ?: "Couldn't load payment options." }
            shoppingBusy = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(SimmrColors.CreamBackground).safeDrawingPadding()) {
            TopBar("Recipe", onBack)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(SimmrSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Lg),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                        Text(recipe.title, style = SimmrTextStyles.Title, color = SimmrColors.TextDark)
                        recipe.description?.let { Text(it, style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                            MetaPill("♟ ${recipe.servings} servings")
                            recipe.prepTimeMinutes?.let { MetaPill("◷ $it min prep") }
                            recipe.cookTimeMinutes?.let { MetaPill("♨ $it min cook") }
                            recipe.caloriesPerServing?.let { MetaPill("ϟ $it kcal") }
                        }
                    }
                }
                recipe.optimizationSummary?.let { summary ->
                    item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SimmrRadius.Sm)).background(SimmrColors.Tint).padding(SimmrSpacing.Sm)) {
                            Text("✦  ", color = SimmrColors.Coral)
                            Text(summary, style = SimmrTextStyles.Footnote, color = SimmrColors.TextMuted)
                        }
                    }
                }
                item {
                    SimmrCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(SimmrSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Servings", style = SimmrTextStyles.Headline)
                                Text("Adjust ingredient quantities", style = SimmrTextStyles.Footnote, color = SimmrColors.TextMuted)
                            }
                            IconButton(onClick = { servings = (servings - 1).coerceAtLeast(1) }) { Icon(Icons.Rounded.Remove, "Decrease servings") }
                            Text(servings.toString(), style = SimmrTextStyles.Title2)
                            IconButton(onClick = { servings += 1 }) { Icon(Icons.Rounded.Add, "Increase servings") }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                        Text("${checkedNames.size} of ${scaled.ingredients.size} ingredients available", style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
                        LinearProgressIndicator(
                            progress = { if (scaled.ingredients.isEmpty()) 0f else checkedNames.size.toFloat() / scaled.ingredients.size },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                            color = SimmrColors.Coral,
                            trackColor = SimmrColors.Border,
                            drawStopIndicator = {},
                        )
                    }
                }
                sections.forEach { (section, ingredients) ->
                    item { Text(section ?: "Ingredients", style = SimmrTextStyles.Title3, color = SimmrColors.TextDark) }
                    items(ingredients, key = { "${section}-${it.name}" }) { ingredient ->
                        IngredientRow(
                            ingredient = ingredient,
                            checked = ingredient.name in checkedNames,
                            cartQuantity = ingredientVariantIds[ingredient.name].orEmpty()
                                .sumOf { cartQuantities[it] ?: 0 },
                            onToggleAvailable = {
                                checkedNames = checkedNames.toMutableSet().apply {
                                    if (!add(ingredient.name)) remove(ingredient.name)
                                }
                            },
                            onAddToInstamart = { startShopping(ingredient) },
                        )
                    }
                }
            }
            SimmrStickyFooter {
                SimmrPrimaryButton(onClick = { onStartCooking(scaled) }) { Text("Start Cooking", style = SimmrTextStyles.Headline) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }

    shoppingIngredient?.let { ingredient ->
        InstamartSheet(
            ingredient = ingredient,
            page = sheetPage,
            selectedAddress = selectedAddress,
            choosingAddress = choosingAddress,
            addresses = addresses,
            variants = variants,
            cart = cartReview,
            paymentOptions = paymentOptions,
            selectedPaymentId = selectedPaymentId,
            cartQuantities = cartQuantities,
            updatingSpinId = updatingSpinId,
            loggingOut = loggingOut,
            busy = shoppingBusy,
            error = shoppingError,
            onAddressSelected = { searchAt(it, ingredient) },
            onChangeAddress = {
                choosingAddress = true
                variants = emptyList()
                shoppingError = null
                shoppingBusy = true
                scope.launch {
                    runCatching { repository.addresses() }
                        .onSuccess { addresses = it }
                        .onFailure { shoppingError = it.message ?: "Couldn't refresh Swiggy addresses." }
                    shoppingBusy = false
                }
            },
            onQuantityChange = { spinId, quantity -> setCartQuantity(spinId, quantity) },
            onReviewCart = { reviewCart() },
            onPaymentOptions = { showPaymentOptions() },
            onBackToProducts = {
                sheetPage = if (sheetPage == InstamartSheetPage.Payment) InstamartSheetPage.Cart
                else InstamartSheetPage.Products
                shoppingError = null
            },
            onPaymentSelected = { selectedPaymentId = it },
            onLogout = {
                loggingOut = true
                scope.launch {
                    runCatching { repository.logout() }
                        .onSuccess {
                            selectedAddress = null
                            addresses = emptyList()
                            variants = emptyList()
                            cartQuantities = emptyMap()
                            ingredientVariantIds = emptyMap()
                            cartReview = null
                            paymentOptions = null
                            shoppingIngredient = null
                            snackbar.showSnackbar("Logged out of Swiggy")
                        }
                        .onFailure { shoppingError = it.message ?: "Couldn't log out of Swiggy." }
                    loggingOut = false
                }
            },
            onDismiss = { shoppingIngredient = null },
        )
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun InstamartSheet(
    ingredient: Ingredient,
    page: InstamartSheetPage,
    selectedAddress: InstamartAddress?,
    choosingAddress: Boolean,
    addresses: List<InstamartAddress>,
    variants: List<InstamartVariant>,
    cart: InstamartCart?,
    paymentOptions: InstamartPaymentOptions?,
    selectedPaymentId: String?,
    cartQuantities: Map<String, Int>,
    updatingSpinId: String?,
    loggingOut: Boolean,
    busy: Boolean,
    error: String?,
    onAddressSelected: (InstamartAddress) -> Unit,
    onChangeAddress: () -> Unit,
    onQuantityChange: (String, Int) -> Unit,
    onReviewCart: () -> Unit,
    onPaymentOptions: () -> Unit,
    onBackToProducts: () -> Unit,
    onPaymentSelected: (String) -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetScrollState = rememberScrollState()
    LaunchedEffect(error, choosingAddress, page) {
        sheetScrollState.scrollTo(0)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SimmrColors.CreamBackground) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)
                .verticalScroll(sheetScrollState).padding(SimmrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                IconButton(
                    onClick = if (page == InstamartSheetPage.Products) onDismiss else onBackToProducts,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Rounded.ArrowBackIosNew, "Back", tint = SimmrColors.TextDark)
                }
                Text(
                    when (page) {
                        InstamartSheetPage.Products -> "Add ${ingredient.name} to Instamart"
                        InstamartSheetPage.Cart -> "Review cart"
                        InstamartSheetPage.Payment -> "Choose payment"
                    },
                    Modifier.weight(1f),
                    style = SimmrTextStyles.Title,
                    color = SimmrColors.TextDark,
                )
                if (loggingOut) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = SimmrColors.Coral)
                } else {
                    Text(
                        "Log out",
                        Modifier.clickable(onClick = onLogout).padding(SimmrSpacing.Xs),
                        style = SimmrTextStyles.Footnote,
                        color = SimmrColors.Coral,
                    )
                }
            }
            error?.let { message ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(SimmrRadius.Sm))
                        .background(SimmrColors.Tint).padding(SimmrSpacing.Sm),
                    horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("!", style = SimmrTextStyles.Headline, color = SimmrColors.Coral)
                    Text(message, Modifier.weight(1f), style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
                }
            }
            if (page == InstamartSheetPage.Products && (choosingAddress || selectedAddress == null)) {
                Text("Choose a delivery address", style = SimmrTextStyles.Subheadline, color = SimmrColors.TextMuted)
                selectedAddress?.let { address ->
                    Text(
                        "Previously selected: ${address.label}\n${address.displayAddress}",
                        style = SimmrTextStyles.Footnote,
                        color = SimmrColors.TextMuted,
                    )
                }
                addresses.forEach { address ->
                    InstamartChoice(address.label, address.displayAddress) { onAddressSelected(address) }
                }
            } else if (page == InstamartSheetPage.Products && selectedAddress != null) {
                Text("Deliver to ${selectedAddress.label}", style = SimmrTextStyles.BodyMedium, color = SimmrColors.TextDark)
                Text(selectedAddress.displayAddress, style = SimmrTextStyles.Footnote, color = SimmrColors.TextMuted)
                Text(
                    "Change address",
                    Modifier.clickable(onClick = onChangeAddress),
                    style = SimmrTextStyles.Footnote,
                    color = SimmrColors.Coral,
                )
                val itemCount = cartQuantities.values.sum()
                if (itemCount > 0) {
                    SimmrPrimaryButton(onClick = onReviewCart, modifier = Modifier.fillMaxWidth()) {
                        Text("Review cart · $itemCount ${if (itemCount == 1) "item" else "items"}")
                    }
                }
                variants.forEach { variant ->
                    val quantity = cartQuantities[variant.spinId] ?: 0
                    InstamartProductChoice(
                        variant = variant,
                        quantity = quantity,
                        updating = updatingSpinId == variant.spinId,
                        onQuantityChange = { onQuantityChange(variant.spinId, it) },
                    )
                }
            } else if (page == InstamartSheetPage.Cart) {
                cart?.let {
                    InstamartCartReview(
                        cart = it,
                        updatingSpinId = updatingSpinId,
                        onQuantityChange = onQuantityChange,
                        onPaymentOptions = onPaymentOptions,
                    )
                }
            } else if (page == InstamartSheetPage.Payment) {
                paymentOptions?.let {
                    InstamartPaymentPicker(
                        options = it,
                        selectedId = selectedPaymentId,
                        onSelected = onPaymentSelected,
                    )
                }
            }
            if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = SimmrColors.Coral)
        }
    }
}

@Composable
private fun InstamartCartReview(
    cart: InstamartCart,
    updatingSpinId: String?,
    onQuantityChange: (String, Int) -> Unit,
    onPaymentOptions: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.CreamCard) {
        Column(Modifier.fillMaxWidth().padding(SimmrSpacing.Sm)) {
            Text(cart.addressLabel, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
            Text(cart.displayAddress, style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted)
        }
    }
    cart.membershipLabel?.let {
        Text("✓ $it active", style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
    }
    cart.items.forEach { item ->
        InstamartCartItemRow(
            item = item,
            updating = updatingSpinId == item.spinId,
            onQuantityChange = { onQuantityChange(item.spinId, it) },
        )
    }
    if (cart.items.isNotEmpty()) {
        Surface(shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.CreamCard) {
            Column(Modifier.fillMaxWidth().padding(SimmrSpacing.Sm), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs)) {
                Text("Bill details", style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                cart.billLines.forEach { line ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(line.label, Modifier.weight(1f), style = SimmrTextStyles.Footnote, color = SimmrColors.TextMuted)
                        Text(line.value, style = SimmrTextStyles.Footnote, color = SimmrColors.TextDark)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(cart.toPayLabel, Modifier.weight(1f), style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                    Text(cart.toPayValue, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                }
            }
        }
        SimmrPrimaryButton(onClick = onPaymentOptions, modifier = Modifier.fillMaxWidth()) {
            Text("View payment options · ${cart.toPayValue}")
        }
    }
}

@Composable
private fun InstamartCartItemRow(
    item: InstamartCartItem,
    updating: Boolean,
    onQuantityChange: (Int) -> Unit,
) {
    Surface(shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.CreamCard) {
        Row(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item.imageUrl?.let { InstamartProductImage(it, item.itemName) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xxs)) {
                Text(item.itemName, style = SimmrTextStyles.BodyMedium, color = SimmrColors.TextDark)
                Text(
                    if (item.available) "In stock" else "Currently unavailable",
                    style = SimmrTextStyles.Caption,
                    color = if (item.available) SimmrColors.TextMuted else SimmrColors.Coral,
                )
                Text(
                    listOfNotNull(item.unitPriceLabel, item.mrpLabel?.takeIf { it != item.unitPriceLabel }).joinToString(" · "),
                    style = SimmrTextStyles.Caption,
                    color = SimmrColors.TextMuted,
                )
                if (updating) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = SimmrColors.Coral)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onQuantityChange(item.quantity - 1) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Remove, "Decrease quantity", tint = SimmrColors.Coral)
                        }
                        Text(item.quantity.toString(), style = SimmrTextStyles.Headline)
                        IconButton(
                            onClick = { onQuantityChange(item.quantity + 1) },
                            enabled = item.quantity < item.maxQuantity,
                            modifier = Modifier.size(36.dp),
                        ) { Icon(Icons.Rounded.Add, "Increase quantity", tint = SimmrColors.Coral) }
                        item.totalPriceLabel?.let {
                            Text(it, Modifier.weight(1f), style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                        }
                    }
                }
                if (item.quantity >= item.maxQuantity) item.maxQuantityMessage?.let {
                    Text(it, style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted)
                }
            }
        }
    }
}

@Composable
private fun InstamartPaymentPicker(
    options: InstamartPaymentOptions,
    selectedId: String?,
    onSelected: (String) -> Unit,
) {
    Text("Amount to pay ${options.paymentAmount}", style = SimmrTextStyles.Title3, color = SimmrColors.TextDark)
    Text(
        "These options are live for this cart. Simmr will not place the order until checkout is explicitly confirmed.",
        style = SimmrTextStyles.Footnote,
        color = SimmrColors.TextMuted,
    )
    options.methods.groupBy { it.groupName }.forEach { (group, methods) ->
        Text(group, style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
        methods.forEach { method ->
            InstamartPaymentMethodRow(method, selectedId == method.id) { onSelected(method.id) }
        }
    }
    selectedId?.let {
        Surface(shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.Tint) {
            Text(
                "Payment method selected. Checkout is intentionally not enabled in this local review flow.",
                Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
                style = SimmrTextStyles.Footnote,
                color = SimmrColors.TextDark,
            )
        }
    }
}

@Composable
private fun InstamartPaymentMethodRow(
    method: InstamartPaymentMethod,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = method.enabled,
        shape = RoundedCornerShape(SimmrRadius.Md),
        color = if (selected) SimmrColors.Tint else SimmrColors.CreamCard,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            method.iconUrl?.let { InstamartPaymentIcon(it, method.displayName) }
            Column(Modifier.weight(1f)) {
                Text(method.displayName, style = SimmrTextStyles.BodyMedium, color = SimmrColors.TextDark)
                Text(
                    when (method.kind) { "cash" -> "Pay when delivered"; "qr" -> "Scan a UPI QR code"; else -> "Open the UPI app" },
                    style = SimmrTextStyles.Caption,
                    color = SimmrColors.TextMuted,
                )
            }
            Text(if (selected) "✓" else "○", style = SimmrTextStyles.Title3, color = SimmrColors.Coral)
        }
    }
}

@Composable
private fun InstamartChoice(
    title: String,
    subtitle: String,
    imageUrl: String? = null,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.CreamCard) {
        Row(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            imageUrl?.let { InstamartProductImage(it, title) }
            Column(Modifier.weight(1f)) {
                Text(title, style = SimmrTextStyles.BodyMedium, color = SimmrColors.TextDark)
                if (subtitle.isNotBlank()) Text(subtitle, style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted)
            }
        }
    }
}

@Composable
private fun InstamartProductChoice(
    variant: InstamartVariant,
    quantity: Int,
    updating: Boolean,
    onQuantityChange: (Int) -> Unit,
) {
    Surface(shape = RoundedCornerShape(SimmrRadius.Md), color = SimmrColors.CreamCard) {
        Row(
            Modifier.fillMaxWidth().padding(SimmrSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            variant.imageUrl?.let { InstamartProductImage(it, variant.productName) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xxs)) {
                Text(variant.productName, style = SimmrTextStyles.BodyMedium, color = SimmrColors.TextDark)
                Text(
                    listOfNotNull(variant.brand, variant.description, variant.priceLabel, variant.ratingLabel, variant.badgeLabel)
                        .joinToString(" · "),
                    style = SimmrTextStyles.Caption,
                    color = SimmrColors.TextMuted,
                )
                when {
                    updating -> CircularProgressIndicator(Modifier.size(28.dp), color = SimmrColors.Coral)
                    quantity == 0 -> Surface(
                        onClick = { onQuantityChange(1) },
                        shape = RoundedCornerShape(SimmrRadius.Pill),
                        color = SimmrColors.Coral,
                    ) {
                        Text(
                            "Add",
                            Modifier.padding(horizontal = SimmrSpacing.Md, vertical = SimmrSpacing.Xs),
                            style = SimmrTextStyles.Footnote,
                            color = Color.White,
                        )
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Edit", style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted)
                        IconButton(onClick = { onQuantityChange(quantity - 1) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Remove, "Decrease quantity", tint = SimmrColors.Coral)
                        }
                        Text(quantity.toString(), style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
                        IconButton(
                            onClick = { onQuantityChange(quantity + 1) },
                            enabled = quantity < variant.maxQuantity,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Rounded.Add, "Increase quantity", tint = SimmrColors.Coral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstamartProductImage(imageUrl: String, contentDescription: String) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, imageUrl) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                URL(imageUrl).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(SimmrRadius.Sm)).background(SimmrColors.Tint),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun InstamartPaymentIcon(imageUrl: String, contentDescription: String) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, imageUrl) {
        value = withContext(Dispatchers.IO) {
            runCatching { URL(imageUrl).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(SimmrRadius.Sm)).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(it, contentDescription, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun MetaPill(text: String) {
    Text(
        text,
        Modifier.clip(CircleShape).background(SimmrColors.Tint).padding(horizontal = SimmrSpacing.Sm, vertical = 6.dp),
        style = SimmrTextStyles.Caption,
        color = SimmrColors.TextDark,
    )
}

@Composable
private fun IngredientRow(
    ingredient: Ingredient,
    checked: Boolean,
    cartQuantity: Int,
    onToggleAvailable: () -> Unit,
    onAddToInstamart: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SimmrRadius.Md)).background(SimmrColors.CreamCard)
            .clickable(onClick = onToggleAvailable).padding(SimmrSpacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(24.dp),
            shape = CircleShape,
            color = if (checked) SimmrColors.Coral else Color.Transparent,
            border = if (checked) null else androidx.compose.foundation.BorderStroke(1.5.dp, SimmrColors.Border),
        ) { if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.padding(3.dp)) }
        Column(Modifier.weight(1f)) {
            Text(
                ingredient.name + if (ingredient.optional) " (optional)" else "",
                style = SimmrTextStyles.Body,
                color = if (checked) SimmrColors.TextMuted else SimmrColors.TextDark,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
            )
            ingredient.prep?.let { Text(it, style = SimmrTextStyles.Caption, color = SimmrColors.TextMuted) }
        }
        ingredient.quantityLabel?.let { Text(it, style = SimmrTextStyles.Headline, color = SimmrColors.Coral) }
        if (cartQuantity > 0) {
            Surface(
                onClick = onAddToInstamart,
                shape = RoundedCornerShape(SimmrRadius.Pill),
                color = SimmrColors.Coral,
            ) {
                Text(
                    "✓ $cartQuantity in cart",
                    Modifier.padding(horizontal = SimmrSpacing.Sm, vertical = SimmrSpacing.Xs),
                    style = SimmrTextStyles.Caption,
                    color = Color.White,
                )
            }
        } else {
            IconButton(onClick = onAddToInstamart, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.AddShoppingCart, "Add ${ingredient.name} to Instamart cart", tint = SimmrColors.Coral)
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SimmrSpacing.Xs, vertical = SimmrSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBackIosNew, "Back", tint = SimmrColors.TextDark) }
        Text(title, Modifier.weight(1f), style = SimmrTextStyles.Headline, color = SimmrColors.TextDark)
        if (action != null) action() else Box(Modifier.size(48.dp))
    }
}
