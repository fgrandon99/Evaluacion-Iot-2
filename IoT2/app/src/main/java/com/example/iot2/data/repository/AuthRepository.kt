package com.example.iot2.data.repository

import android.content.Context
import android.util.Patterns
import com.example.iot2.data.model.AuthResult
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

interface AuthRepository {
    val isFirebaseConfigured: Boolean
    fun currentUserIdentifier(): String?
    suspend fun signIn(identifier: String, password: String): AuthResult
    suspend fun signUp(identifier: String, password: String, confirmPassword: String): AuthResult
    fun signOut()
}

class FirebaseAuthRepository(
    context: Context
) : AuthRepository {

    private val appContext = context.applicationContext

    override val isFirebaseConfigured: Boolean
        get() = FirebaseApp.getApps(appContext).isNotEmpty()

    override fun currentUserIdentifier(): String? {
        if (!isFirebaseConfigured) return null
        val user = FirebaseAuth.getInstance().currentUser
        return user?.email ?: user?.uid
    }

    override suspend fun signIn(identifier: String, password: String): AuthResult {
        val trimmedIdentifier = identifier.trim()

        if (trimmedIdentifier.isEmpty()) {
            return AuthResult.Error("Ingresa tu usuario o correo electrónico.")
        }
        if (password.isEmpty()) {
            return AuthResult.Error("Ingresa tu contraseña.")
        }
        if (password.length < 6) {
            return AuthResult.Error("La contraseña debe tener al menos 6 caracteres.")
        }

        if (!isFirebaseConfigured) {
            return AuthResult.Success(
                userIdentifier = trimmedIdentifier,
                isDemoMode = true
            )
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(trimmedIdentifier).matches()) {
            return AuthResult.Error("Ingresa un correo electrónico válido para autenticar con Firebase.")
        }

        val auth = FirebaseAuth.getInstance()
        return suspendCancellableCoroutine { continuation ->
            auth.signInWithEmailAndPassword(trimmedIdentifier, password)
                .addOnCompleteListener { task ->
                    if (!continuation.isActive) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val user = auth.currentUser
                        continuation.resume(
                            AuthResult.Success(
                                userIdentifier = user?.email ?: trimmedIdentifier,
                                isDemoMode = false
                            )
                        )
                    } else {
                        continuation.resume(AuthResult.Error(mapFirebaseAuthError(task.exception)))
                    }
                }
        }
    }

    override suspend fun signUp(
        identifier: String,
        password: String,
        confirmPassword: String
    ): AuthResult {
        val trimmedIdentifier = identifier.trim()

        if (trimmedIdentifier.isEmpty()) {
            return AuthResult.Error("Ingresa un correo electrónico.")
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmedIdentifier).matches()) {
            return AuthResult.Error("Ingresa un correo electrónico válido.")
        }
        if (password.length < 6) {
            return AuthResult.Error("La contraseña debe tener al menos 6 caracteres.")
        }
        if (password != confirmPassword) {
            return AuthResult.Error("Las contraseñas no coinciden.")
        }

        if (!isFirebaseConfigured) {
            return AuthResult.Success(
                userIdentifier = trimmedIdentifier,
                isDemoMode = true
            )
        }

        val auth = FirebaseAuth.getInstance()
        return suspendCancellableCoroutine { continuation ->
            auth.createUserWithEmailAndPassword(trimmedIdentifier, password)
                .addOnCompleteListener { task ->
                    if (!continuation.isActive) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val user = auth.currentUser
                        continuation.resume(
                            AuthResult.Success(
                                userIdentifier = user?.email ?: trimmedIdentifier,
                                isDemoMode = false
                            )
                        )
                    } else {
                        continuation.resume(AuthResult.Error(mapFirebaseAuthError(task.exception)))
                    }
                }
        }
    }

    override fun signOut() {
        if (isFirebaseConfigured) {
            FirebaseAuth.getInstance().signOut()
        }
    }

    private fun mapFirebaseAuthError(exception: Exception?): String {
        return when (exception) {
            is FirebaseAuthInvalidUserException ->
                "No existe una cuenta registrada con ese correo."
            is FirebaseAuthInvalidCredentialsException ->
                "Correo o contraseña incorrectos."
            is FirebaseAuthUserCollisionException ->
                "Ya existe una cuenta registrada con este correo."
            is FirebaseAuthWeakPasswordException ->
                "La contraseña es muy débil. Usa al menos 6 caracteres."
            is FirebaseNetworkException ->
                "Sin conexión a internet para validar en Firebase."
            else ->
                exception?.localizedMessage ?: "No se pudo completar la autenticación en Firebase."
        }
    }
}
