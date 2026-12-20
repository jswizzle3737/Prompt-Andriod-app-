package com.example.ui.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.firebase.EmailAuth
import com.example.firebase.friendlyAuthError
import com.example.firebase.needsEmailVerification
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class AccountStatus(val signedIn: Boolean, val email: String?, val needsVerification: Boolean)
private fun FirebaseUser?.accountStatus() = AccountStatus(this != null, this?.email, this?.needsEmailVerification() == true)

@Composable
fun AccountSettingsSection() {
    val context = LocalContext.current
    val auth = remember(context) {
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAuth.getInstance()
    }
    var status by remember(auth) { mutableStateOf(auth?.currentUser.accountStatus()) }
    var showAccount by remember { mutableStateOf(false) }
    DisposableEffect(auth) {
        if (auth == null) onDispose { } else {
            val listener: FirebaseAuth.IdTokenListener = FirebaseAuth.IdTokenListener { status = it.currentUser.accountStatus() }
            auth.addIdTokenListener(listener)
            onDispose { auth.removeIdTokenListener(listener) }
        }
    }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Account", style = MaterialTheme.typography.titleMedium)
            Text(when {
                auth == null -> "Sign-in is not configured. You can continue using the app offline."
                status.needsVerification -> "Confirm your email to finish setting up your account."
                status.signedIn -> "Signed in as ${status.email ?: "your account"}. Your prompts remain on this device."
                else -> "Sign in or create an account. You can also keep using the app offline."
            }, style = MaterialTheme.typography.bodyMedium)
            if (auth != null) OutlinedButton(onClick = { showAccount = true }, modifier = Modifier.testTag("account_open")) {
                Text(if (!status.signedIn) "Sign in" else "Manage account")
            }
        }
    }
    if (showAccount && auth != null) AccountDialog(auth, status.email, status.needsVerification) { showAccount = false }
}

@Composable
private fun AccountDialog(auth: FirebaseAuth, userEmail: String?, needsVerification: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val emailAuth = remember(auth) { EmailAuth(auth) }
    val credentials = remember(context) { CredentialManager.create(context) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun runAction(action: suspend () -> Unit) {
        message = null
        busy = true
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = friendlyAuthError(e) }
            finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Account") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (needsVerification) {
                    Text("Check ${userEmail ?: "your email"} for a verification link, then select I've verified.")
                    Button(onClick = { runAction { if (!emailAuth.refreshVerification()) message = "Not verified yet. Check your inbox." } }, enabled = !busy) { Text("I've verified") }
                    TextButton(onClick = { runAction { emailAuth.resendVerification(); message = "Verification email sent." } }, enabled = !busy) { Text("Resend email") }
                    TextButton(onClick = { auth.signOut() }, enabled = !busy) { Text("Use a different account") }
                } else if (auth.currentUser != null) {
                    Text("Signed in as ${userEmail ?: "your account"}. Your prompts remain on this device.")
                    OutlinedButton(onClick = { runAction { try { credentials.clearCredentialState(ClearCredentialStateRequest()) } finally { auth.signOut(); onDismiss() } } }, enabled = !busy) { Text("Sign out") }
                } else {
                    Text("Sign-in is optional; your prompts remain on this device.")
                    if (createAccount) OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth().testTag("auth_email_field"))
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth().testTag("auth_password_field"))
                    Button(onClick = { runAction {
                        if (createAccount) emailAuth.signUp(email, password, name) else emailAuth.signIn(email, password)
                        password = ""
                    } }, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("auth_submit")) { Text(if (createAccount) "Create account" else "Sign in") }
                    TextButton(onClick = { createAccount = !createAccount; message = null }, enabled = !busy) { Text(if (createAccount) "I already have an account" else "Create an account") }
                    if (!createAccount) TextButton(onClick = { runAction { emailAuth.sendPasswordReset(email); message = "If an account exists, a reset link is on its way." } }, enabled = !busy) { Text("Forgot password?") }
                    OutlinedButton(onClick = { runAction {
                        val id = resources.getIdentifier("default_web_client_id", "string", context.packageName)
                        val activity = context.findActivity()
                        if (id == 0 || activity == null) error("Google Sign-In is not configured for this app.")
                        val option = GetSignInWithGoogleOption.Builder(resources.getString(id)).build()
                        val credential = try {
                            credentials.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
                        } catch (_: GetCredentialCancellationException) { return@runAction }
                        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Could not use that Google account." }
                        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Continue with Google") }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Done") } }
    )
}
