package com.example.andamdavao.data.repository

import com.example.andamdavao.data.model.EvacuationCenter
import com.example.andamdavao.utils.VerifiedAtFormatter
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class EvacuationCenterRepository {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // Only centers a DRRMO admin has verified are shown to the public.
    private fun publicQuery(): Query =
        firestore.collection(COLLECTION)
            .whereIn("verificationStatus", listOf("Verified", "Approved"))

    /**
     * One-shot read. Failure means "could not reach or read the server"
     * (including Firebase not set up yet). Callers decide what to show;
     * this class never invents data.
     */
    suspend fun fetchPublicEvacuationCenters(): Result<List<EvacuationCenter>> {
        return try {
            val snapshot = publicQuery().get().await()
            Result.success(snapshot.documents.mapNotNull { it.toCenter() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live updates. Emits a new list whenever an admin changes a center's status or
     * occupancy, so the map pins and colors update without a manual refresh.
     * Each emission is a Result: failure means the listener errored (offline, rules,
     * Firebase not configured). The flow stays open so it can recover on its own.
     */
    fun observePublicEvacuationCenters(): Flow<Result<List<EvacuationCenter>>> = callbackFlow {
        val registration = try {
            publicQuery().addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                when {
                    error != null -> trySend(Result.failure(error))
                    snapshot != null -> {
                        // Never show local-cache data as fresh.
                        if (snapshot.metadata.isFromCache) return@addSnapshotListener
                        trySend(Result.success(snapshot.documents.mapNotNull { it.toCenter() }))
                    }
                }
            }
        } catch (e: Exception) {
            // Typically IllegalStateException when google-services.json is missing.
            trySend(Result.failure(e))
            null
        }
        awaitClose { registration?.remove() }
    }

    private fun DocumentSnapshot.toCenter(): EvacuationCenter? {
        val centerName = getString("centerName")?.trim().orEmpty()
        val address = getString("address")?.trim().orEmpty()
        val latitude = getDouble("latitude") ?: 0.0
        val longitude = getDouble("longitude") ?: 0.0
        // A center with no name, no address, or no coordinates would show up as a
        // blank card or a pin at 0,0, so the document is dropped instead.
        if (centerName.isEmpty() || address.isEmpty() || (latitude == 0.0 && longitude == 0.0)) {
            return null
        }
        return EvacuationCenter(
            id = id,
            centerName = centerName,
            address = address,
            barangay = getString("barangay")?.trim().orEmpty(),
            district = getString("district")?.trim().orEmpty(),
            latitude = latitude,
            longitude = longitude,
            facilities = (get("facilities") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            capacity = getLong("capacity")?.toInt() ?: 0,
            currentOccupancy = getLong("currentOccupancy")?.toInt() ?: 0,
            status = getString("status")?.trim()?.takeIf { it.isNotEmpty() } ?: "Status unknown",
            verificationStatus = getString("verificationStatus")?.trim().orEmpty(),
            verifiedAt = getString("verifiedAt")?.trim()?.takeIf { it.isNotEmpty() }?.let { VerifiedAtFormatter.formatVerifiedAt(it) } ?: "Recently",
            verifiedBy = getString("verifiedBy")?.trim()?.takeIf { it.isNotEmpty() } ?: "Official DRRMO",
            contactNumber = getString("contactNumber")?.trim().orEmpty()
        )
    }

    private companion object {
        const val COLLECTION = "evacuation_centers"
    }
}
