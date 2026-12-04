package `in`.org.gotit.nimblepods.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.FirebaseApp
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object FirebaseAuthRepository {
    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    fun auth(): FirebaseAuth = FirebaseAuth.getInstance()

    suspend fun signOut(context: Context) {
        auth().signOut()
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun signInWithEmail(email: String, password: String) {
        auth().signInWithEmailAndPassword(email.trim(), password).awaitResult()
    }

    suspend fun createAccount(email: String, password: String) {
        auth().createUserWithEmailAndPassword(email.trim(), password).awaitResult()
    }

    suspend fun sendPasswordReset(email: String) {
        auth().sendPasswordResetEmail(email.trim()).awaitResult()
    }

    suspend fun deleteAccount(context: Context) {
        auth().currentUser?.delete()?.awaitResult()
        signOut(context)
    }

    suspend fun signInWithGoogle(context: Context) {
        val activity = context.findActivity()
        val webClientId = `in`.org.gotit.nimblepods.BuildConfig.GOOGLE_WEB_CLIENT_ID
        require(webClientId.isNotBlank()) { "Google sign-in is not configured for this Firebase project." }

        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val response = CredentialManager.create(activity).getCredential(activity, request)
        val credential = response.credential
        require(
            credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) { "Google did not return a valid sign-in credential." }

        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
        auth().signInWithCredential(firebaseCredential).awaitResult()
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            if (task.isSuccessful) {
                @Suppress("UNCHECKED_CAST")
                continuation.resume(task.result as T)
            } else {
                continuation.resumeWithException(
                    task.exception ?: IllegalStateException("Authentication request failed.")
                )
            }
        }
    }

    private tailrec fun Context.findActivity(): android.app.Activity = when (this) {
        is android.app.Activity -> this
        is android.content.ContextWrapper -> baseContext.findActivity()
        else -> error("Google sign-in requires an Activity context.")
    }
}
