package com.example.mszabliskov2

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Ustawienia zapisane w telefonie. */
class PreferencesStore(context: Context) : Store {
    private val preferences = context.getSharedPreferences("mszablisko", Context.MODE_PRIVATE)
    override fun get(key: String): String? = preferences.getString(key, null)
    override fun put(key: String, value: String) = preferences.edit().putString(key, value).apply()
}

/** Połączenie z telefonem: lokalizacja, mapy, budzik, kalendarz, telefon. */
class AndroidPlatform(private val app: Application) : Platform {
    private val main = Handler(Looper.getMainLooper())
    private var activity: Activity? = null
    private var askPermission: (() -> Unit)? = null
    private var waiting: ((LocationResult) -> Unit)? = null

    fun attach(current: Activity, ask: () -> Unit) {
        activity = current
        askPermission = ask
    }

    fun detach(current: Activity) {
        if (activity !== current) return
        activity = null
        askPermission = null
    }

    // ---------- Lokalizacja ----------

    override fun canLocateWithoutAsking(): Boolean =
        isGranted(Manifest.permission.ACCESS_FINE_LOCATION) || isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun isGranted(permission: String) =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    override fun locate(onResult: (LocationResult) -> Unit) {
        val ask = askPermission
        when {
            canLocateWithoutAsking() -> findLocation(onResult)
            ask == null -> onResult(LocationResult.Denied)
            else -> {
                waiting = onResult
                ask()
            }
        }
    }

    fun onPermissionAnswer(isGranted: Boolean) {
        val onResult = waiting ?: return
        waiting = null
        if (isGranted) findLocation(onResult) else onResult(LocationResult.Denied)
    }

    /**
     * Jednorazowe ustalenie położenia zamiast ciągłego śledzenia, żeby nie zużywać baterii.
     * Świeże położenie znane już telefonowi wystarcza od razu.
     */
    @SuppressLint("MissingPermission")
    private fun findLocation(onResult: (LocationResult) -> Unit) {
        val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val names = mutableListOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        if (Build.VERSION.SDK_INT >= 31) names.add(0, LocationManager.FUSED_PROVIDER)
        val providers = names.filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        if (providers.isEmpty()) {
            onResult(LocationResult.Disabled)
            return
        }

        val last = (providers + LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && ageMinutes(last) < 5 && last.accuracy <= 500f) {
            onResult(LocationResult.Found(GeoPoint(last.latitude, last.longitude)))
            return
        }

        val cancel = CancellationSignal()
        var isDone = false
        var left = providers.size
        lateinit var listener: LocationListener
        lateinit var giveUp: Runnable
        fun finish(found: Location?) {
            if (isDone) return
            isDone = true
            main.removeCallbacks(giveUp)
            cancel.cancel()
            manager.removeUpdates(listener)
            val best = found ?: last?.takeIf { ageMinutes(it) < 24 * 60 }
            onResult(
                if (best == null) LocationResult.Unavailable
                else LocationResult.Found(GeoPoint(best.latitude, best.longitude))
            )
        }
        giveUp = Runnable { finish(null) }
        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = finish(location)

            // Wymagane przed Androidem 11
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit

            @Suppress("OVERRIDE_DEPRECATION") // wywoływane tylko przez stare wersje Androida
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        providers.forEach { provider ->
            val isStarted = runCatching {
                if (Build.VERSION.SDK_INT >= 30) {
                    manager.getCurrentLocation(provider, cancel, app.mainExecutor) { location ->
                        left--
                        if (location != null || left == 0) finish(location)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            }.isSuccess
            if (!isStarted) left--
        }
        if (left <= 0) finish(null) else main.postDelayed(giveUp, 20_000L)
    }

    private fun ageMinutes(location: Location): Long = (System.currentTimeMillis() - location.time) / 60_000L

    override fun openLocationSettings() = open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    @Suppress("DEPRECATION") // nowsza metoda działa dopiero od Androida 13
    override suspend fun findAddress(query: String): List<Place> = withContext(Dispatchers.IO) {
        Geocoder(app, Locale("pl", "PL"))
            .getFromLocationName(query, 6, 48.9, 14.0, 55.0, 24.3)
            .orEmpty()
            .map { Place(label(it), GeoPoint(it.latitude, it.longitude)) }
            .distinctBy { it.label }
    }

    private fun label(address: Address): String {
        val street = listOfNotNull(address.thoroughfare, address.subThoroughfare).joinToString(" ")
        val short = listOf(street, address.locality.orEmpty()).filter { it.isNotBlank() }.joinToString(", ")
        return short.ifBlank { address.getAddressLine(0).orEmpty().removeSuffix(", Polska").ifBlank { "Znalezione miejsce" } }
    }

    // ---------- Inne aplikacje ----------

    override fun navigate(target: GeoPoint, route: Route): Boolean {
        val mode = when (route) {
            Route.WALK -> "walking"
            Route.CAR -> "driving"
            Route.TRANSIT -> "transit"
        }
        return view("https://www.google.com/maps/dir/?api=1&destination=${target.lat},${target.lng}&travelmode=$mode")
    }

    override fun showMap(center: GeoPoint): Boolean {
        val query = Uri.encode("kościół katolicki")
        return view("geo:${center.lat},${center.lng}?q=$query") ||
            view("https://www.google.com/maps/search/$query/@${center.lat},${center.lng},15z")
    }

    override fun dial(phone: String) = open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone.filterNot { it == ' ' }, null)))

    override fun openWeb(url: String) = view(url)

    override fun share(text: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        return open(Intent.createChooser(send, "Wyślij"))
    }

    override fun email(address: String, subject: String) =
        open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address?subject=${Uri.encode(subject)}")))

    override fun setAlarm(at: LocalTime, label: String) = open(
        Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, at.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, at.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    )

    override fun addToCalendar(start: LocalDateTime, title: String, place: String): Boolean {
        val begin = start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return open(
            Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 60 * 60 * 1000L)
                .putExtra(CalendarContract.Events.TITLE, title)
                .putExtra(CalendarContract.Events.EVENT_LOCATION, place)
        )
    }

    private fun view(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun open(intent: Intent): Boolean = try {
        val from = activity
        if (from != null) from.startActivity(intent)
        else app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
