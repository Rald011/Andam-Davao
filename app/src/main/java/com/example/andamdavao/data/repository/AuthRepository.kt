package com.example.andamdavao.data.repository

import com.google.firebase.FirebaseNetworkException
import com.example.andamdavao.data.model.UserRole
import com.example.andamdavao.utils.AuthValidation
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.IOException

data class AuthUser(
    val uid: String,
    val displayName: String
)

data class UserProfile(
    val displayName: String,
    val favorites: List<String>
)

sealed interface DeleteAccountResult {
    data object Success : DeleteAccountResult
    data object RequiresRecentLogin : DeleteAccountResult
    data class Failure(val message: String) : DeleteAccountResult
}

sealed interface UpdateDisplayNameResult {
    data object Success : UpdateDisplayNameResult
    data class Failure(val message: String) : UpdateDisplayNameResult
}

sealed interface ChangePasswordResult {
    data object Success : ChangePasswordResult
    data class Failure(val message: String) : ChangePasswordResult
}

sealed interface SetPasswordResult {
    data object Success : SetPasswordResult
    data object EmailUnavailable : SetPasswordResult
    data object RequiresRecentLogin : SetPasswordResult
    data class Failure(val message: String) : SetPasswordResult
}

class AuthRepository {

    private val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    private val firestore: FirebaseFirestore? by lazy {
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    private val contactRepository = ContactRepository()

    val currentUser: FirebaseUser?
        get() = auth?.currentUser

    fun hasPassword(): Boolean =
        auth?.currentUser?.providerData?.any {
            it.providerId == EmailAuthProvider.PROVIDER_ID
        } == true

    val authState: Flow<AuthUser?> = callbackFlow {
        val authInstance = auth
        if (authInstance == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }

        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(user?.let { AuthUser(it.uid, it.displayName.orEmpty()) })
        }

        authInstance.addAuthStateListener(listener)
        awaitClose { authInstance.removeAuthStateListener(listener) }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<Unit> {
        val authInstance = auth
            ?: return Result.failure(Exception("Sign in is unavailable right now."))
        return try {
            val result = authInstance.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user
                ?: return Result.failure(Exception("Could not create the account."))
            val cleanName = displayName.trim()

            try {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                ).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The account still works without a profile name.
            }

            ensureUserDocument(user.uid, cleanName)

            try {
                user.sendEmailVerification().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Verification is optional and must not block sign-up.
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> {
        val authInstance = auth
            ?: return Result.failure(Exception("Sign in is unavailable right now."))
        return try {
            val result = authInstance.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user
                ?: return Result.failure(Exception("Could not sign in."))
            ensureUserDocument(
                user.uid,
                user.displayName?.takeIf { it.isNotBlank() } ?: "Resident"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut() {
        try {
            auth?.signOut()
        } catch (e: Exception) {
            // Signing out locally cannot fail in a way the user can act on.
        }
    }

    suspend fun signInWithGoogle(idToken: String): Result<Unit> {
        val authInstance = auth
            ?: return Result.failure(Exception("Sign in is unavailable right now."))
        if (idToken.isBlank()) {
            return Result.failure(Exception("Google sign-in did not return a token."))
        }
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = authInstance.signInWithCredential(credential).await()
            val user = result.user
                ?: return Result.failure(Exception("Could not sign in with Google."))
            ensureUserDocument(
                user.uid,
                user.displayName?.takeIf { it.isNotBlank() } ?: "Resident"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val authInstance = auth
            ?: return Result.failure(Exception("Sign in is unavailable right now."))
        return try {
            authInstance.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendEmailVerification(): Result<Unit> {
        val user = auth?.currentUser
            ?: return Result.failure(Exception("You are not signed in."))
        if (user.isEmailVerified) return Result.success(Unit)
        return try {
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reloadUser() {
        val user = auth?.currentUser ?: return
        try {
            user.reload().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep the last known status when reload fails offline.
        }
    }

    suspend fun deleteAccount(
        password: String?,
        googleIdToken: String? = null
    ): DeleteAccountResult {
        val authInstance = auth
            ?: return DeleteAccountResult.Failure("Sign in is unavailable right now.")
        val user = authInstance.currentUser
            ?: return DeleteAccountResult.Failure("You are not signed in.")

        if (password == null && googleIdToken == null) {
            return DeleteAccountResult.RequiresRecentLogin
        }

        var usedGoogle = false
        return try {
            if (password != null) {
                val email = user.email
                    ?: return DeleteAccountResult.Failure("This account cannot be deleted here.")
                val credential = EmailAuthProvider.getCredential(email, password)
                user.reauthenticate(credential).await()
            } else {
                val token = googleIdToken ?: return DeleteAccountResult.RequiresRecentLogin
                usedGoogle = true
                val credential = GoogleAuthProvider.getCredential(token, null)
                user.reauthenticate(credential).await()
            }

            val oldContacts = contactRepository.deleteAll(user.uid).getOrElse {
                return DeleteAccountResult.Failure(
                    "Could not remove your saved emergency contacts. Try again."
                )
            }
            val deletedProfile = deleteUserDocument(user.uid).getOrElse {
                contactRepository.restoreAll(user.uid, oldContacts)
                return DeleteAccountResult.Failure(
                    "Could not remove your saved account data. Try again."
                )
            }
            try {
                user.delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restoreUserDocument(user.uid, deletedProfile)
                contactRepository.restoreAll(user.uid, oldContacts)
                throw e
            }
            DeleteAccountResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            DeleteAccountResult.RequiresRecentLogin
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            if (usedGoogle) {
                DeleteAccountResult.Failure("Choose the same Google account you signed in with.")
            } else {
                DeleteAccountResult.Failure("Incorrect email or password")
            }
        } catch (e: FirebaseAuthInvalidUserException) {
            if (usedGoogle) {
                DeleteAccountResult.Failure("Choose the same Google account you signed in with.")
            } else {
                DeleteAccountResult.Failure(mapAuthError(e))
            }
        } catch (e: Exception) {
            DeleteAccountResult.Failure(mapAuthError(e))
        }
    }

    suspend fun updateDisplayName(displayName: String): UpdateDisplayNameResult {
        val user = auth?.currentUser
            ?: return UpdateDisplayNameResult.Failure("You are not signed in.")
        val cleanName = displayName.trim()
        if (!AuthValidation.isValidDisplayName(cleanName)) {
            return UpdateDisplayNameResult.Failure("Enter a display name under 60 characters.")
        }

        return try {
            val db = firestore
            if (db != null) {
                db.collection("users").document(user.uid)
                    .set(mapOf("displayName" to cleanName), SetOptions.merge())
                    .await()
            }
            user.updateProfile(
                UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
            ).await()
            UpdateDisplayNameResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateDisplayNameResult.Failure(mapAuthError(e))
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): ChangePasswordResult {
        val user = auth?.currentUser
            ?: return ChangePasswordResult.Failure("You are not signed in.")
        val email = user.email
            ?: return ChangePasswordResult.Failure("This account cannot change its password here.")
        if (!AuthValidation.isValidPassword(newPassword)) {
            return ChangePasswordResult.Failure("Password must be at least 8 characters.")
        }

        return try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            ChangePasswordResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            ChangePasswordResult.Failure("Current password is incorrect.")
        } catch (e: FirebaseAuthWeakPasswordException) {
            ChangePasswordResult.Failure("Password must be at least 8 characters.")
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            ChangePasswordResult.Failure("Please sign in again and retry.")
        } catch (e: Exception) {
            ChangePasswordResult.Failure(mapAuthError(e))
        }
    }

    suspend fun setPassword(newPassword: String): SetPasswordResult {
        val user = auth?.currentUser
            ?: return SetPasswordResult.Failure("You are not signed in.")
        val email = user.email
            ?: return SetPasswordResult.EmailUnavailable
        if (!AuthValidation.isValidPassword(newPassword)) {
            return SetPasswordResult.Failure("Password must be at least 8 characters.")
        }

        return try {
            val credential = EmailAuthProvider.getCredential(email, newPassword)
            user.linkWithCredential(credential).await()
            SetPasswordResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            SetPasswordResult.RequiresRecentLogin
        } catch (e: FirebaseAuthWeakPasswordException) {
            SetPasswordResult.Failure("Password must be at least 8 characters.")
        } catch (e: Exception) {
            SetPasswordResult.Failure(mapAuthError(e))
        }
    }

    suspend fun checkAdminRole(uid: String): UserRole {
        val db = firestore ?: return UserRole.RESIDENT
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            if (doc.exists() && doc.getBoolean("active") == true) {
                UserRole.ADMIN
            } else {
                UserRole.RESIDENT
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UserRole.RESIDENT
        }
    }

    suspend fun loadUserProfile(uid: String): Result<UserProfile> {
        val db = firestore
            ?: return Result.failure(Exception("Profile sync is unavailable right now."))
        return try {
            val doc = db.collection("users").document(uid).get().await()
            if (!doc.exists()) {
                return Result.failure(Exception("Profile not found."))
            }
            val favorites = (doc.get("favorites") as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            Result.success(
                UserProfile(
                    displayName = doc.getString("displayName").orEmpty(),
                    favorites = favorites
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveFavorites(uid: String, favorites: List<String>): Result<Unit> {
        val db = firestore
            ?: return Result.failure(Exception("Favorites sync is unavailable right now."))
        return try {
            db.collection("users").document(uid)
                .set(mapOf("favorites" to favorites.take(100)), SetOptions.merge())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun ensureUserDocument(uid: String, displayName: String) {
        val db = firestore ?: return
        val doc = db.collection("users").document(uid)
        val snapshot = doc.get().await()
        // Fill only the missing fields so a partial doc cannot block merge() writes.
        val now = System.currentTimeMillis()
        val missing = buildMap<String, Any> {
            if (!snapshot.contains("displayName")) put("displayName", displayName.trim().take(59))
            if (!snapshot.contains("createdAt")) put("createdAt", now)
            if (!snapshot.contains("favorites")) put("favorites", emptyList<String>())
        }
        if (missing.isNotEmpty()) {
            doc.set(missing, SetOptions.merge()).await()
        }
    }

    private suspend fun deleteUserDocument(uid: String): Result<Map<String, Any>?> {
        val db = firestore ?: return Result.failure(Exception("Profile sync is unavailable right now."))
        return try {
            val doc = db.collection("users").document(uid)
            val snapshot = doc.get().await()
            if (!snapshot.exists()) return Result.success(null)
            val data = snapshot.data
            doc.delete().await()
            Result.success(data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun restoreUserDocument(uid: String, data: Map<String, Any>?) {
        if (data == null) return
        val db = firestore ?: return
        try {
            db.collection("users").document(uid).set(data).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort after a failed auth deletion.
        }
    }
}

fun mapAuthError(error: Throwable?): String = when (error) {
    is FirebaseAuthWeakPasswordException -> "Password must be at least 8 characters."
    is FirebaseAuthUserCollisionException -> "An account with this email already exists."
    is FirebaseAuthInvalidCredentialsException,
    is FirebaseAuthInvalidUserException -> "Incorrect email or password"
    is FirebaseNetworkException, is IOException ->
        "Network error. Check your connection and try again."
    is FirebaseTooManyRequestsException ->
        "Too many attempts. Please wait a few minutes and try again."
    else -> "Something went wrong. Please try again."
}
