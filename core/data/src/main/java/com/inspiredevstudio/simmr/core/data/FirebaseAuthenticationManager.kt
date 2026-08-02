package com.inspiredevstudio.simmr.core.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SimmrUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
)

class FirebaseAuthenticationManager private constructor() {
    private val firebaseAuth = FirebaseAuth.getInstance()
    private val mutableCurrentUser = MutableStateFlow(firebaseAuth.currentUser?.toSimmrUser())

    val currentUser: StateFlow<SimmrUser?> = mutableCurrentUser.asStateFlow()

    suspend fun signInWithGoogle(context: Context, webClientId: String): SimmrUser {
        require(webClientId.isNotBlank()) { "Google sign-in isn't configured yet." }

        val credentialManager = CredentialManager.create(context)
        val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val credential = credentialManager.getCredential(context, request).credential
        val customCredential = credential as? CustomCredential
            ?: throw IllegalStateException("Google didn't return a usable credential.")
        if (customCredential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Google returned an unexpected credential type.")
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(customCredential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
        val firebaseUser = firebaseAuth.signInWithCredential(firebaseCredential)
            .awaitResult()
            .user
            ?: throw IllegalStateException("Firebase didn't return a signed-in user.")

        // Match iOS: restore remote data before publishing the signed-in state,
        // then push anything that was created locally while signed out.
        FirestoreSyncManager.getInstance(context).handleSignIn(firebaseUser)
        return firebaseUser.toSimmrUser().also { mutableCurrentUser.value = it }
    }

    suspend fun signOut(context: Context) {
        firebaseAuth.signOut()
        mutableCurrentUser.value = null
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    fun hasRestoredUser(): Boolean = firebaseAuth.currentUser != null

    companion object {
        val instance: FirebaseAuthenticationManager by lazy { FirebaseAuthenticationManager() }
    }
}

private fun FirebaseUser.toSimmrUser(): SimmrUser = SimmrUser(
    uid = uid,
    email = email,
    displayName = displayName,
    photoUrl = photoUrl?.toString(),
)
