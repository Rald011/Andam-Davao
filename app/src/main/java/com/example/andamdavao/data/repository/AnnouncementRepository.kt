package com.example.andamdavao.data.repository

import com.example.andamdavao.data.model.PublicAnnouncement
import com.example.andamdavao.utils.TimeUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AnnouncementRepository {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private fun publishedQuery(): Query =
        firestore.collection("announcements")
            .whereEqualTo("status", "published")
            .orderBy("publishedAt", Query.Direction.DESCENDING)

    suspend fun fetchPublicAnnouncements(): Result<List<PublicAnnouncement>> {
        return try {
            val snapshot = publishedQuery().get().await()
            Result.success(snapshot.documents.mapNotNull { it.toAnnouncement() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live updates: a newly published alert appears in the Alerts tab and on the Home
     * screen within seconds, without a refresh. Failure results keep the flow open.
     */
    fun observePublicAnnouncements(): Flow<Result<List<PublicAnnouncement>>> = callbackFlow {
        val registration = try {
            publishedQuery().addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                when {
                    error != null -> trySend(Result.failure(error))
                    snapshot != null -> {
                        if (snapshot.metadata.isFromCache) return@addSnapshotListener
                        trySend(Result.success(snapshot.documents.mapNotNull { it.toAnnouncement() }))
                    }
                }
            }
        } catch (e: Exception) {
            trySend(Result.failure(e))
            null
        }
        awaitClose { registration?.remove() }
    }

    private fun DocumentSnapshot.toAnnouncement(): PublicAnnouncement? {
        val title = getString("title")?.trim().orEmpty()
        val body = getString("body")?.trim().orEmpty()
        val affectedAreas = getString("affectedAreas")?.trim().orEmpty()
        val issuingAgency = getString("issuingAgency")?.trim().orEmpty()
        // A malformed document is dropped instead of showing up as a blank card.
        if (title.isEmpty() || body.isEmpty() || affectedAreas.isEmpty() || issuingAgency.isEmpty()) {
            return null
        }
        return PublicAnnouncement(
            id = id,
            title = title,
            body = body,
            severity = getString("severity")?.trim()?.takeIf { it.isNotEmpty() } ?: "Advisory",
            affectedAreas = affectedAreas,
            issuingAgency = issuingAgency,
            sourceUrl = getString("sourceUrl")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "https://www.davaocity.gov.ph",
            publishedAt = publishedAtLabel(),
            expiresAt = getString("expiresAt")?.trim().orEmpty(),
            isHistory = getBoolean("isHistory") ?: false
        )
    }

    /** New documents store a server Timestamp; older documents still hold a display string. */
    private fun DocumentSnapshot.publishedAtLabel(): String = when (val value = get("publishedAt")) {
        is Timestamp -> TimeUtils.formatManilaDate(value.toDate())
        is String -> value.trim().takeIf { it.isNotEmpty() } ?: "Recently"
        else -> "Recently"
    }
}
