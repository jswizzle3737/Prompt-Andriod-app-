package com.example.firebase

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

const val MIN_PASSWORD_LENGTH = 8

/**
 * Snapshot of the signed-in user. A new instance is emitted on sign-in, sign-out and ID token
 * refresh, so Compose recomposes when [needsEmailVerification] flips after the user verifies.
 */
data class AuthSnapshot(
    val user: FirebaseUser?,
    val needsEmailVerification: Boolean
)

/** True when the user signed up with email/password and has not confirmed the address yet. */
fun FirebaseUser.needsEmailVerification(): Boolean =
    !isEmailVerified && providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }

fun FirebaseAuth.authSnapshot(): AuthSnapshot {
    val user = currentUser
    return AuthSnapshot(user, user?.needsEmailVerification() == true)
}

/**
 * Emits on sign-in, sign-out and token refresh (unlike AuthStateListener, which skips refreshes).
 * [EmailAuth.refreshVerification] forces a token refresh, so verification shows up here.
 */
fun FirebaseAuth.authSnapshotFlow(): Flow<AuthSnapshot> = callbackFlow {
    val listener: FirebaseAuth.IdTokenListener = FirebaseAuth.IdTokenListener { firebaseAuth -> trySend(firebaseAuth.authSnapshot()) }
    addIdTokenListener(listener)
    awaitClose { removeIdTokenListener(listener) }
}

/** Email/password flows for Firebase Authentication. All functions throw on failure; map with [friendlyAuthError]. */
class EmailAuth(private val auth: FirebaseAuth) {

    suspend fun signIn(email: String, password: String): FirebaseUser {
        val cleanEmail = requireEmail(email)
        require(password.isNotEmpty()) { MSG_MISSING_PASSWORD }
        return auth.signInWithEmailAndPassword(cleanEmail, password).await().user
            ?: error("Sign-in returned no user.")
    }

    /** Creates the account, sets the display name if given, and sends the verification email. */
    suspend fun signUp(email: String, password: String, displayName: String?): FirebaseUser {
        val cleanEmail = requireEmail(email)
        require(password.length >= MIN_PASSWORD_LENGTH) { MSG_WEAK_PASSWORD }
        val user = auth.createUserWithEmailAndPassword(cleanEmail, password).await().user
            ?: error("Sign-up returned no user.")
        val name = displayName?.trim().orEmpty()
        if (name.isNotEmpty()) {
            user.updateProfile(userProfileChangeRequest { this.displayName = name.take(100) }).await()
        }
        user.sendEmailVerification().await()
        return user
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(requireEmail(email)).await()
    }

    suspend fun resendVerification() {
        val user = auth.currentUser ?: error(MSG_NO_USER)
        user.sendEmailVerification().await()
    }

    /** Reloads the user; when verified, forces a new ID token so Firestore sees email_verified. */
    suspend fun refreshVerification(): Boolean {
        val user = auth.currentUser ?: error(MSG_NO_USER)
        user.reload().await()
        val refreshed = auth.currentUser ?: return false
        if (refreshed.isEmailVerified) refreshed.getIdToken(true).await()
        return refreshed.isEmailVerified
    }

    private fun requireEmail(email: String): String {
        val clean = email.trim()
        require(clean.isNotEmpty() && clean.contains('@')) { MSG_INVALID_EMAIL }
        return clean
    }

    companion object {
        const val MSG_INVALID_EMAIL = "Enter a valid email address."
        const val MSG_MISSING_PASSWORD = "Enter your password."
        const val MSG_WEAK_PASSWORD = "Use a password of at least $MIN_PASSWORD_LENGTH characters."
        const val MSG_NO_USER = "Sign in first."
    }
}

/** Plain-language message for an email/password auth failure. */
fun friendlyAuthError(e: Throwable): String {
    val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
    val raw = e.message.orEmpty()
    return when {
        code == "ERROR_OPERATION_NOT_ALLOWED" || raw.contains("PASSWORD_LOGIN_DISABLED") ->
            "Email and password sign-in is turned off for this Firebase project. Enable it under Authentication → Sign-in method."
        e is FirebaseAuthUserCollisionException ->
            "An account already exists for this email. Sign in instead, or reset your password."
        e is FirebaseAuthWeakPasswordException -> EmailAuth.MSG_WEAK_PASSWORD
        e is FirebaseAuthInvalidUserException && code == "ERROR_USER_DISABLED" -> "This account has been disabled."
        e is FirebaseAuthInvalidUserException -> "That email and password do not match an account."
        e is FirebaseAuthInvalidCredentialsException && code == "ERROR_INVALID_EMAIL" -> EmailAuth.MSG_INVALID_EMAIL
        e is FirebaseAuthInvalidCredentialsException -> "That email and password do not match an account."
        e is FirebaseTooManyRequestsException -> "Too many attempts. Wait a few minutes and try again."
        e is FirebaseNetworkException -> "Network error. Check your connection and try again."
        e is IllegalArgumentException || e is IllegalStateException -> raw.ifBlank { "Something went wrong. Try again." }
        else -> raw.ifBlank { "Sign-in failed. Try again." }
    }
}
