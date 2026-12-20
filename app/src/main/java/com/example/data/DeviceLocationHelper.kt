package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object DeviceLocationHelper {
    private const val PREFS_NAME = "vouch_device_prefs"
    private const val KEY_INSTALL_ID = "install_device_id"
    private const val TAG = "DeviceLocationHelper"
    private const val MAX_CACHED_AGE_MS = 120_000L // 2 minutes
    private const val MAX_ACCEPTABLE_LAST_ACCURACY_M = 250f
    private const val FRESH_FIX_TIMEOUT_MS = 10_000L

    fun getOrCreateInstallId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_INSTALL_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        prefs.edit().putString(KEY_INSTALL_ID, generated).apply()
        return generated
    }

    fun getDeviceManufacturer(): String =
        Build.MANUFACTURER.orEmpty().ifBlank { "Android" }.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }.take(60)

    fun getDeviceModel(): String =
        Build.MODEL.orEmpty().ifBlank { "Device" }.take(60)

    fun getDeviceLabel(): String {
        val mfr = getDeviceManufacturer()
        val model = getDeviceModel()
        val label = if (model.startsWith(mfr, ignoreCase = true)) model else "$mfr $model"
        return label.take(80)
    }

    fun getOsVersion(): String = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}".take(40)

    private fun isValidCoordinate(lat: Double, lng: Double): Boolean {
        if (lat.isNaN() || lng.isNaN()) return false
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
        // Reject Null Island (0, 0) placeholder coordinates
        if (abs(lat) < 0.001 && abs(lng) < 0.001) return false
        return true
    }

    @Suppress("DEPRECATION")
    private fun isMockLocation(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            location.isFromMockProvider
        }
    }

    private fun ageSeconds(location: Location): Long {
        val elapsedNowNs = SystemClock.elapsedRealtimeNanos()
        val locNs = location.elapsedRealtimeNanos
        if (locNs in 1..elapsedNowNs) {
            return ((elapsedNowNs - locNs) / 1_000_000_000L).coerceAtLeast(0L)
        }
        val wallDiffMs = (System.currentTimeMillis() - location.time).coerceAtLeast(0L)
        return wallDiffMs / 1000L
    }

    /**
     * Actively requests a fresh, high-accuracy foreground location fix (never silently trusting
     * stale cached coordinates from a previous session or datacenter).
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchLiveLocation(context: Context): Result<LiveDeviceSnapshot> = withContext(Dispatchers.IO) {
        try {
            val appCtx = context.applicationContext
            val fusedClient = LocationServices.getFusedLocationProviderClient(appCtx)

            // 1. Actively request fresh high-accuracy updates (up to 3 samples within 10s, pick most accurate)
            var bestLocation: Location? = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
                requestBestFreshLocation(fusedClient)
            }

            // 2. Try single high-accuracy getCurrentLocation if update stream timed out
            if (bestLocation == null) {
                val cts = CancellationTokenSource()
                val current = try {
                    withTimeoutOrNull(6_000L) {
                        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "getCurrentLocation failed: ${e.message}")
                    null
                } finally {
                    cts.cancel()
                }
                if (current != null && isValidCoordinate(current.latitude, current.longitude)) {
                    bestLocation = current
                }
            }

            // 3. Only check LocationManager hardware GPS / fused lastKnownLocation if fresh & accurate
            if (bestLocation == null) {
                val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val candidates = buildList {
                    try {
                        fusedClient.lastLocation.await()?.let { add(it) }
                    } catch (_: Exception) {
                    }
                    try {
                        lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { add(it) }
                    } catch (_: Exception) {
                    }
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            lm?.getLastKnownLocation(LocationManager.FUSED_PROVIDER)?.let { add(it) }
                        }
                    } catch (_: Exception) {
                    }
                }.filter { loc ->
                    isValidCoordinate(loc.latitude, loc.longitude) &&
                        ageSeconds(loc) * 1000L <= MAX_CACHED_AGE_MS &&
                        loc.accuracy <= MAX_ACCEPTABLE_LAST_ACCURACY_M
                }
                bestLocation = candidates.minByOrNull { it.accuracy }
            }

            val location = bestLocation ?: return@withContext Result.failure(
                IllegalStateException(
                    "Couldn't get a fresh, accurate GPS fix right now. Use 'Set My City' to lock your exact city & state."
                )
            )

            val address = reverseGeocodeAddress(appCtx, location.latitude, location.longitude)
            val resolved = formatCityFromAddress(address)
            val cityLabel = resolved.displayCity.ifBlank { "Unknown City" }.take(80)
            val cityKey = ClubConstants.normalizeCityKey(resolved.cityKeySource.ifBlank { cityLabel })
            val isMock = isMockLocation(location)
            val ageSec = ageSeconds(location)
            val providerName = location.provider?.takeIf { it.isNotBlank() } ?: "fused"

            Result.success(
                LiveDeviceSnapshot(
                    installDeviceId = getOrCreateInstallId(appCtx),
                    manufacturer = getDeviceManufacturer(),
                    model = getDeviceModel(),
                    deviceLabel = getDeviceLabel(),
                    osVersion = getOsVersion(),
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy.toDouble().coerceIn(0.0, 50000.0),
                    city = cityLabel,
                    cityKey = cityKey,
                    capturedAtMillis = System.currentTimeMillis(),
                    fromHardwareGps = !isMock,
                    stateOrRegion = resolved.stateOrRegion,
                    country = resolved.country,
                    provider = providerName,
                    isMockLocation = isMock,
                    fixAgeSeconds = ageSec
                )
            )
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Location permission is required to verify your city club."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Forward-geocodes a user-confirmed city (e.g. "Jacksonville, FL" or "Jacksonville, Florida")
     * so exact latitude/longitude coordinates and city/state names are accurate even on emulators.
     */
    suspend fun geocodeCity(context: Context, cityQuery: String): Result<LiveDeviceSnapshot> = withContext(Dispatchers.IO) {
        val cleanQuery = cityQuery.trim()
        if (cleanQuery.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid city name (e.g., Jacksonville, FL)."))
        }
        try {
            val appCtx = context.applicationContext
            val address = forwardGeocodeAddress(appCtx, cleanQuery)
            if (address == null || !isValidCoordinate(address.latitude, address.longitude)) {
                return@withContext Result.failure(
                    IllegalStateException("Could not find exact coordinates for \"$cleanQuery\". Try including state/country (e.g., Jacksonville, FL).")
                )
            }
            val resolved = formatCityFromAddress(address)
            val cityLabel = resolved.displayCity.ifBlank { cleanQuery }.take(80)
            val cityKey = ClubConstants.normalizeCityKey(resolved.cityKeySource.ifBlank { cityLabel })

            Result.success(
                LiveDeviceSnapshot(
                    installDeviceId = getOrCreateInstallId(appCtx),
                    manufacturer = getDeviceManufacturer(),
                    model = getDeviceModel(),
                    deviceLabel = getDeviceLabel(),
                    osVersion = getOsVersion(),
                    latitude = address.latitude,
                    longitude = address.longitude,
                    accuracyMeters = 100.0,
                    city = cityLabel,
                    cityKey = cityKey,
                    capturedAtMillis = System.currentTimeMillis(),
                    fromHardwareGps = false,
                    stateOrRegion = resolved.stateOrRegion,
                    country = resolved.country,
                    provider = "city_pin",
                    isMockLocation = false,
                    fixAgeSeconds = 0L
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Forward geocode failed for $cleanQuery: ${e.message}")
            Result.failure(
                IllegalStateException("City lookup failed right now. Check your connection or try \"Jacksonville, FL\".")
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestBestFreshLocation(
        fusedClient: com.google.android.gms.location.FusedLocationProviderClient
    ): Location? = suspendCancellableCoroutine { cont ->
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
            .setMinUpdateIntervalMillis(500L)
            .setWaitForAccurateLocation(true)
            .setMaxUpdates(3)
            .build()

        var best: Location? = null
        var received = 0

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (loc in result.locations) {
                    if (!isValidCoordinate(loc.latitude, loc.longitude)) continue
                    received += 1
                    val currentBest = best
                    if (currentBest == null || loc.accuracy < currentBest.accuracy) {
                        best = loc
                    }
                }
                val finalBest = best
                if (finalBest != null && (finalBest.accuracy <= 35f || received >= 3)) {
                    fusedClient.removeLocationUpdates(this)
                    if (cont.isActive) cont.resume(finalBest)
                }
            }
        }

        fusedClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
            .addOnFailureListener {
                fusedClient.removeLocationUpdates(callback)
                if (cont.isActive) cont.resume(best)
            }

        cont.invokeOnCancellation {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeAddress(context: Context, lat: Double, lng: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.US)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                Log.w(TAG, "Reverse geocode error: $errorMessage")
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                }
            } else {
                geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocode exception: ${e.message}")
            null
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun forwardGeocodeAddress(context: Context, query: String): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.US)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocationName(query, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                Log.w(TAG, "Forward geocode error: $errorMessage")
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                }
            } else {
                geocoder.getFromLocationName(query, 1)?.firstOrNull()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Forward geocode exception: ${e.message}")
            null
        }
    }

    private data class ResolvedCity(
        val displayCity: String,
        val stateOrRegion: String,
        val country: String,
        val cityKeySource: String
    )

    private fun formatCityFromAddress(addr: Address?): ResolvedCity {
        if (addr == null) return ResolvedCity("", "", "", "")
        val locality = addr.locality?.trim().orEmpty()
            .ifBlank { addr.subAdminArea?.trim().orEmpty() }
            .ifBlank { addr.featureName?.trim().orEmpty() }
        val adminArea = addr.adminArea?.trim().orEmpty()
        val countryCode = addr.countryCode?.trim().orEmpty()
        val countryName = addr.countryName?.trim().orEmpty()

        val stateCode = if (countryCode.equals("US", ignoreCase = true)) {
            usStateAbbreviation(adminArea).ifBlank { adminArea }
        } else {
            adminArea
        }

        val display = buildString {
            append(locality.ifBlank { stateCode })
            if (locality.isNotBlank() && stateCode.isNotBlank() && !locality.equals(stateCode, ignoreCase = true)) {
                append(", ")
                append(stateCode)
            }
        }.take(80)

        val keySrc = buildString {
            append(locality.ifBlank { stateCode })
            if (stateCode.isNotBlank() && !locality.equals(stateCode, ignoreCase = true)) {
                append("_")
                append(stateCode)
            }
        }

        return ResolvedCity(
            displayCity = display,
            stateOrRegion = stateCode,
            country = countryName.ifBlank { countryCode },
            cityKeySource = keySrc
        )
    }

    private fun usStateAbbreviation(fullName: String): String {
        val map = mapOf(
            "alabama" to "AL", "alaska" to "AK", "arizona" to "AZ", "arkansas" to "AR",
            "california" to "CA", "colorado" to "CO", "connecticut" to "CT", "delaware" to "DE",
            "florida" to "FL", "georgia" to "GA", "hawaii" to "HI", "idaho" to "ID",
            "illinois" to "IL", "indiana" to "IN", "iowa" to "IA", "kansas" to "KS",
            "kentucky" to "KY", "louisiana" to "LA", "maine" to "ME", "maryland" to "MD",
            "massachusetts" to "MA", "michigan" to "MI", "minnesota" to "MN", "mississippi" to "MS",
            "missouri" to "MO", "montana" to "MT", "nebraska" to "NE", "nevada" to "NV",
            "new hampshire" to "NH", "new jersey" to "NJ", "new mexico" to "NM", "new york" to "NY",
            "north carolina" to "NC", "north dakota" to "ND", "ohio" to "OH", "oklahoma" to "OK",
            "oregon" to "OR", "pennsylvania" to "PA", "rhode island" to "RI", "south carolina" to "SC",
            "south dakota" to "SD", "tennessee" to "TN", "texas" to "TX", "utah" to "UT",
            "vermont" to "VT", "virginia" to "VA", "washington" to "WA", "west virginia" to "WV",
            "wisconsin" to "WI", "wyoming" to "WY", "district of columbia" to "DC"
        )
        return if (fullName.length == 2) fullName.uppercase(Locale.US)
        else map[fullName.lowercase(Locale.US)].orEmpty()
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun formatDistance(km: Double): String {
        val miles = km * 0.621371
        return when {
            miles < 0.2 -> "Nearby (< 0.2 mi)"
            miles < 10.0 -> String.format(Locale.US, "%.1f mi away", miles)
            else -> String.format(Locale.US, "%.0f mi away", miles)
        }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
