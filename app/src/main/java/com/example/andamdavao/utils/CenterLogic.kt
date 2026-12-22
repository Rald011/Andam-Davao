package com.example.andamdavao.utils

import com.example.andamdavao.data.model.EvacuationCenter

object CenterLogic {

    fun filter(
        centers: List<EvacuationCenter>,
        query: String,
        statusFilter: String = "All",
        barangayFilter: String = "All"
    ): List<EvacuationCenter> {
        val q = query.trim().replace("-", "")
        return centers.filter { center ->
            val matchesSearch = q.isEmpty() ||
                    center.centerName.replace("-", "").contains(q, ignoreCase = true) ||
                    center.barangay.replace("-", "").contains(q, ignoreCase = true) ||
                    center.district.replace("-", "").contains(q, ignoreCase = true)
            val matchesStatus = statusFilter.equals("All", ignoreCase = true) ||
                    center.status.equals(statusFilter, ignoreCase = true)
            val matchesBarangay = barangayFilter.equals("All", ignoreCase = true) ||
                    center.barangay.replace("-", "").equals(barangayFilter.replace("-", ""), ignoreCase = true)
            matchesSearch && matchesStatus && matchesBarangay
        }
    }

    /** Fills in distanceKm from the given position and sorts nearest first. */
    fun withDistances(
        centers: List<EvacuationCenter>,
        latitude: Double,
        longitude: Double
    ): List<EvacuationCenter> {
        return centers
            .map {
                it.copy(
                    distanceKm = LocationUtils.calculateDistanceKm(
                        latitude, longitude, it.latitude, it.longitude
                    )
                )
            }
            .sortedBy { it.distanceKm }
    }
}
