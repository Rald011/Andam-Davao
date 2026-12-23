package com.example.andamdavao.data.repository

import com.example.andamdavao.data.model.EmergencyContact
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ContactRepository {

    private val database: FirebaseDatabase? by lazy {
        try {
            FirebaseDatabase.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    fun observeContacts(uid: String): Flow<Result<List<EmergencyContact>>> = callbackFlow {
        val ref = contactsRef(uid)
        if (ref == null) {
            trySend(Result.failure(Exception(UNAVAILABLE_MESSAGE)))
            awaitClose { }
            return@callbackFlow
        }

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val contacts = snapshot.children
                    .mapNotNull { it.toEmergencyContact() }
                    .sortedBy { it.name.lowercase() }
                trySend(Result.success(contacts))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(Result.failure(error.toException()))
            }
        }

        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun add(uid: String, contact: EmergencyContact): Result<Unit> {
        val ref = contactsRef(uid)
            ?: return Result.failure(Exception(UNAVAILABLE_MESSAGE))
        return try {
            val newRef = ref.push()
            if (newRef.key == null) {
                return Result.failure(Exception("Could not create the contact."))
            }
            val now = System.currentTimeMillis()
            newRef.setValue(contact.toMap(now, includeCreatedAt = true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun update(uid: String, contact: EmergencyContact): Result<Unit> {
        if (contact.id.isBlank()) {
            return Result.failure(Exception("This contact has no id."))
        }
        val ref = contactsRef(uid)
            ?: return Result.failure(Exception(UNAVAILABLE_MESSAGE))
        return try {
            ref.child(contact.id)
                .updateChildren(contact.toMap(System.currentTimeMillis(), includeCreatedAt = false))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun delete(uid: String, contactId: String): Result<Unit> {
        val ref = contactsRef(uid)
            ?: return Result.failure(Exception(UNAVAILABLE_MESSAGE))
        if (contactId.isBlank()) {
            return Result.failure(Exception("This contact has no id."))
        }
        return try {
            ref.child(contactId).removeValue().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAll(uid: String): Result<Any?> {
        val ref = contactsRef(uid)
            ?: return Result.failure(Exception(UNAVAILABLE_MESSAGE))
        return try {
            val oldValue = ref.get().await().value
            ref.removeValue().await()
            Result.success(oldValue)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreAll(uid: String, data: Any?) {
        if (data == null) return
        val ref = contactsRef(uid) ?: return
        try {
            ref.setValue(data).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best effort after a failed account deletion.
        }
    }

    private fun contactsRef(uid: String): DatabaseReference? {
        if (uid.isBlank()) return null
        return database?.getReference("users")?.child(uid)?.child("contacts")
    }

    private fun DataSnapshot.toEmergencyContact(): EmergencyContact? {
        val id = key ?: return null
        val data = value as? Map<*, *> ?: return null
        return EmergencyContact(
            id = id,
            name = data["name"] as? String ?: "",
            phone = data["phone"] as? String ?: "",
            relationship = data["relationship"] as? String ?: "",
            notes = data["notes"] as? String ?: "",
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun EmergencyContact.toMap(
        now: Long,
        includeCreatedAt: Boolean
    ): Map<String, Any> = buildMap {
        put("name", name.trim())
        put("phone", phone.trim())
        put("relationship", relationship.trim())
        put("notes", notes.trim())
        if (includeCreatedAt) {
            put("createdAt", if (createdAt > 0L) createdAt else now)
        }
        put("updatedAt", now)
    }

    private companion object {
        const val UNAVAILABLE_MESSAGE = "Emergency contacts are unavailable right now."
    }
}
