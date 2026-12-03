package com.example.andamdavao.utils

import android.Manifest
import android.app.Activity
import android.util.AndroidRuntimeException
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import kotlin.math.*

object LocationUtils {
    fun hasLocationPermission(context: Context): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return fineLocation || coarseLocation
    }

    fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val earthRadius = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (earthRadius * c * 10).roundToInt() / 10.0
    }

    fun openExactLocationInMap(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String
    ) {
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")

        // resolveActivity() returns null on Android 11+ without a <queries> entry,
        // so just try to launch and fall back to the browser if Google Maps is missing.
        try {
            context.startActivity(viewIntent(context, geoUri, "com.google.android.apps.maps"))
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(viewIntent(context, webUri))
            } catch (e2: ActivityNotFoundException) {
                // No app can open maps or links. Nothing else to do.
            } catch (e2: AndroidRuntimeException) {
                // The context cannot start an activity.
            }
        } catch (e: AndroidRuntimeException) {
            // The context cannot start an activity.
        }
    }

    /** A non Activity context needs its own task to start an activity. */
    private fun viewIntent(context: Context, uri: Uri, targetPackage: String? = null): Intent =
        Intent(Intent.ACTION_VIEW, uri).apply {
            targetPackage?.let { setPackage(it) }
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    val davaoBarangays = listOf(
        "Poblacion 1-A", "Poblacion 2-A", "Poblacion 3-A", "Poblacion 4-A",
        "Poblacion 5-A", "Poblacion 8-A", "Matina Crossing", "Matina Aplaya",
        "Maa", "Bankerohan", "Bucana", "Agdao", "Sasa", "Tibungco", "Bunawan",
        "Calinan Poblacion", "Toril Poblacion", "Mintal", "Baguio", "Marilog", "Paquibato"
    )
}
