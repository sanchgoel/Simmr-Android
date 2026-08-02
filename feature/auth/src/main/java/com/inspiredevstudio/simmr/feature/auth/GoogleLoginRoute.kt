package com.inspiredevstudio.simmr.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.inspiredevstudio.simmr.core.data.FirebaseAuthenticationManager
import com.inspiredevstudio.simmr.core.designsystem.components.SimmrSecondaryButton
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrColors
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrSpacing
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTextStyles
import kotlinx.coroutines.launch

@Composable
fun GoogleLoginRoute(
    webClientId: String,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    authenticationManager: FirebaseAuthenticationManager = FirebaseAuthenticationManager.instance,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SimmrColors.CreamBackground)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(SimmrSpacing.Lg),
            horizontalAlignment = Alignment.Start,
        ) {
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Sm)) {
                Text(
                    "Sign in to Simmr",
                    style = SimmrTextStyles.LargeTitle,
                    color = SimmrColors.TextDark,
                )
                Text(
                    "Signing in keeps your recipes and cooking history backed up. You can always do this later from Settings.",
                    style = SimmrTextStyles.Body,
                    color = SimmrColors.TextMuted,
                )
                errorMessage?.let {
                    Text(it, style = SimmrTextStyles.Footnote, color = SimmrColors.Coral)
                }
            }
            Spacer(Modifier.weight(2f))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SimmrSpacing.Xs),
            ) {
                SimmrSecondaryButton(
                    onClick = {
                        scope.launch {
                            isSigningIn = true
                            errorMessage = null
                            runCatching {
                                authenticationManager.signInWithGoogle(context, webClientId)
                            }.onSuccess {
                                onComplete()
                            }.onFailure { error ->
                                errorMessage = error.localizedMessage
                                    ?.takeIf(String::isNotBlank)
                                    ?: "Something went wrong. Please try again."
                            }
                            isSigningIn = false
                        }
                    },
                    enabled = !isSigningIn,
                ) {
                    Image(
                        painter = painterResource(R.drawable.google_logo),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "Continue with Google",
                        modifier = Modifier.padding(start = SimmrSpacing.Sm),
                        style = SimmrTextStyles.Button,
                    )
                }
                TextButton(onClick = onComplete, enabled = !isSigningIn) {
                    Text("Skip for now", style = SimmrTextStyles.Footnote, color = SimmrColors.TextMuted)
                }
            }
        }

        if (isSigningIn) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = SimmrColors.TextDark)
            }
        }
    }
}
