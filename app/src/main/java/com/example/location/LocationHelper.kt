package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.KalyanEastData
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class DetectedLocation(
  val latitude: Double,
  val longitude: Double,
  val googleMapsUrl: String,
  val matchedArea: String?,
  val detectedBuilding: String?,
  val addressSummary: String?,
)

object LocationHelper {
  @SuppressLint("MissingPermission")
  suspend fun detectCurrentLocation(context: Context): Result<DetectedLocation> {
    val appContext = context.applicationContext
    val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
    val cancellationToken = CancellationTokenSource()

    return try {
      val location: Location =
        fusedClient
          .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationToken.token)
          .await()
          ?: fusedClient.lastLocation.await()
          ?: return Result.failure(
            IllegalStateException("Unable to detect GPS location. Please turn on device location and try again.")
          )

      val lat = location.latitude
      val lng = location.longitude
      val mapsUrl = "https://www.google.com/maps?q=$lat,$lng"

      val address = reverseGeocode(appContext, lat, lng)
      val combinedText =
        listOfNotNull(
            address?.getAddressLine(0),
            address?.subLocality,
            address?.locality,
            address?.thoroughfare,
            address?.featureName,
          )
          .joinToString(" ")

      val matchedArea = KalyanEastData.matchAreaFromAddress(combinedText)
      val detectedBuilding = extractBuildingName(address)

      Result.success(
        DetectedLocation(
          latitude = lat,
          longitude = lng,
          googleMapsUrl = mapsUrl,
          matchedArea = matchedArea,
          detectedBuilding = detectedBuilding,
          addressSummary = address?.getAddressLine(0),
        )
      )
    } catch (e: kotlinx.coroutines.CancellationException) {
      cancellationToken.cancel()
      throw e
    } catch (e: Exception) {
      cancellationToken.cancel()
      Result.failure(e)
    }
  }

  /**
   * Silently checks the last known device location ONLY if location permission is already granted.
   * Used during debounced partial lead capture so typing never triggers a permission popup.
   */
  @SuppressLint("MissingPermission")
  suspend fun tryGetLastKnownLocation(context: Context): DetectedLocation? {
    val appContext = context.applicationContext
    val fineGranted =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarseGranted =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!fineGranted && !coarseGranted) return null

    return try {
      val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
      val location = fusedClient.lastLocation.await() ?: return null
      val lat = location.latitude
      val lng = location.longitude
      val mapsUrl = "https://www.google.com/maps?q=$lat,$lng"
      val address = reverseGeocode(appContext, lat, lng)
      val combinedText =
        listOfNotNull(
            address?.getAddressLine(0),
            address?.subLocality,
            address?.locality,
            address?.thoroughfare,
            address?.featureName,
          )
          .joinToString(" ")

      DetectedLocation(
        latitude = lat,
        longitude = lng,
        googleMapsUrl = mapsUrl,
        matchedArea = KalyanEastData.matchAreaFromAddress(combinedText),
        detectedBuilding = extractBuildingName(address),
        addressSummary = address?.getAddressLine(0),
      )
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }

  private fun extractBuildingName(address: Address?): String? {
    if (address == null) return null
    val feature = address.featureName?.trim()
    val thoroughfare = address.thoroughfare?.trim()
    val isPureNumberOrCode =
      feature.isNullOrBlank() ||
        feature.matches(Regex("^[0-9/+\\-\\s]+$")) ||
        feature.equals(address.postalCode, ignoreCase = true)

    return when {
      !isPureNumberOrCode && feature != null && feature.length >= 3 -> feature
      !thoroughfare.isNullOrBlank() && thoroughfare.length >= 3 -> thoroughfare
      else -> null
    }
  }

  @Suppress("DEPRECATION")
  private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): Address? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    return withContext(Dispatchers.IO) {
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          suspendCancellableCoroutine { cont ->
            geocoder.getFromLocation(
              lat,
              lng,
              1,
              object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                  if (cont.isActive) cont.resume(addresses.firstOrNull())
                }

                override fun onError(errorMessage: String?) {
                  if (cont.isActive) cont.resume(null)
                }
              },
            )
          }
        } else {
          geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
        }
      }.getOrNull()
    }
  }
}
