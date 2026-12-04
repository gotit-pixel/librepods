package `in`.org.gotit.nimblepods.presentation.screens.auth

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import `in`.org.gotit.nimblepods.R
import `in`.org.gotit.nimblepods.auth.FirebaseAuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun FirebaseLoginScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.auth_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.auth_subtitle), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(28.dp))

            if (!FirebaseAuthRepository.isConfigured(context)) {
                Text(
                    stringResource(R.string.auth_firebase_setup),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; errorMessage = null; infoMessage = null },
                    label = { Text(stringResource(R.string.auth_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorMessage = null; infoMessage = null },
                    label = { Text(stringResource(R.string.auth_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                Button(
                    enabled = !busy,
                    onClick = {
                        errorMessage = validate(email, password, context)
                        if (errorMessage == null) scope.launch {
                            busy = true
                            try {
                                if (createAccount) FirebaseAuthRepository.createAccount(email, password)
                                else FirebaseAuthRepository.signInWithEmail(email, password)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                errorMessage = friendlyError(e, context)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) CircularProgressIndicator()
                    else Text(stringResource(if (createAccount) R.string.auth_create_account else R.string.auth_sign_in))
                }

                TextButton(
                    enabled = !busy,
                    onClick = {
                        errorMessage = null
                        infoMessage = null
                        createAccount = !createAccount
                    }
                ) {
                    Text(stringResource(if (createAccount) R.string.auth_switch_to_sign_in else R.string.auth_switch_to_sign_up))
                }

                if (!createAccount) {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            val normalizedEmail = email.trim()
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches()) {
                                errorMessage = context.getString(R.string.auth_invalid_email)
                                infoMessage = null
                            } else scope.launch {
                                busy = true
                                errorMessage = null
                                infoMessage = null
                                try {
                                    FirebaseAuthRepository.sendPasswordReset(normalizedEmail)
                                    infoMessage = context.getString(R.string.auth_reset_sent)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorMessage = friendlyError(e, context)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    ) { Text(stringResource(R.string.auth_forgot_password)) }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            errorMessage = null
                            infoMessage = null
                            try {
                                FirebaseAuthRepository.signInWithGoogle(context)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                errorMessage = friendlyError(e, context)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.auth_google)) }

                errorMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                infoMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun validate(email: String, password: String, context: Context): String? {
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
        return context.getString(R.string.auth_invalid_email)
    }
    if (password.length < 6) return context.getString(R.string.auth_short_password)
    return null
}

private fun friendlyError(error: Exception, context: Context): String = when (error) {
    is GetCredentialCancellationException -> context.getString(R.string.auth_cancelled)
    else -> when {
        error.message?.contains("Google sign-in is not configured", ignoreCase = true) == true ->
            context.getString(R.string.auth_google_setup)
        error.message?.contains("WEAK_PASSWORD", ignoreCase = true) == true ->
            context.getString(R.string.auth_short_password)
        error.message?.contains("INVALID_EMAIL", ignoreCase = true) == true ->
            context.getString(R.string.auth_invalid_email)
        else -> context.getString(R.string.auth_generic_error)
    }
}
