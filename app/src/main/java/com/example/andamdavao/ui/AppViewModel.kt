package com.example.andamdavao.ui

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.data.local.LocalCache
import com.example.andamdavao.data.model.DataState
import com.example.andamdavao.data.model.EvacuationCenter
import com.example.andamdavao.data.model.PublicAnnouncement
import com.example.andamdavao.data.model.SampleData
import com.example.andamdavao.data.model.WeatherState
import com.example.andamdavao.data.repository.AnnouncementRepository
import com.example.andamdavao.data.repository.EarthquakeRepository
import com.example.andamdavao.data.repository.ForecastRepository
import com.example.andamdavao.data.model.ForecastState
import com.example.andamdavao.data.model.EarthquakeState
import com.example.andamdavao.data.repository.EvacuationCenterRepository
import com.example.andamdavao.data.repository.WeatherRepository
import com.example.andamdavao.utils.CenterLogic
import com.example.andamdavao.utils.LocationUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One ViewModel shared by all screens (obtained with viewModel() from the Activity).
 * Flow: show saved data instantly, refresh from the network, keep saved data if refresh fails.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val cache = LocalCache(application)
    private val centerRepo = EvacuationCenterRepository()
    private val announcementRepo = AnnouncementRepository()
    private val earthquakeRepo = EarthquakeRepository()
    private val forecastRepo = ForecastRepository()
    private val _forecast = MutableStateFlow(ForecastState())
    private val _earthquakes = MutableStateFlow(EarthquakeState())
    private val weatherRepo = WeatherRepository()

    private val rawCenters = MutableStateFlow(DataState<EvacuationCenter>())
    private val _announcements = MutableStateFlow(DataState<PublicAnnouncement>())
    private val _weather = MutableStateFlow<WeatherState>(WeatherState.Loading)
    private val _userLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    val userLocation: StateFlow<Pair<Double, Double>?> = _userLocation

    /** Centers with distance filled in and sorted nearest-first once location is known. */
    val centers: StateFlow<DataState<EvacuationCenter>> =
        combine(rawCenters, _userLocation) { state, loc ->
            if (loc == null) state
            else state.copy(items = CenterLogic.withDistances(state.items, loc.first, loc.second))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataState())

    val announcements: StateFlow<DataState<PublicAnnouncement>> = _announcements.asStateFlow()
    val weather: StateFlow<WeatherState> = _weather.asStateFlow()
    val earthquakes: StateFlow<EarthquakeState> = _earthquakes.asStateFlow()
    val forecast: StateFlow<ForecastState> = _forecast.asStateFlow()

    init {
        loadCachedData()
        observeCentersLive()
        observeAnnouncementsLive()
        startWeatherLoop()
        startEarthquakeLoop()
        startForecastLoop()
    }

    /** Show saved data immediately. The live listeners replace it with server data. */
    private fun loadCachedData() {
        viewModelScope.launch {
            loadCacheInto(rawCenters) { cache.loadCenters() }
        }
        viewModelScope.launch {
            loadCacheInto(_announcements) { cache.loadAnnouncements() }
        }
    }

    /** Live Firestore listener for the evacuation map. Replaces the one-shot center fetch after startup. */
    private fun observeCentersLive() {
        viewModelScope.launch {
            centerRepo.observePublicEvacuationCenters()
                .catch { emit(Result.failure(it)) }
                .collect { result ->
                    applyResult(
                        flow = rawCenters,
                        result = result,
                        saveCache = { cache.saveCenters(it) },
                        sample = SampleData.sampleCenters
                    )
                }
        }
    }

    /** Live listener for alerts, so a new NDRRMC/DRRMO advisory shows up without a manual refresh. */
    private fun observeAnnouncementsLive() {
        viewModelScope.launch {
            announcementRepo.observePublicAnnouncements()
                .catch { emit(Result.failure(it)) }
                .collect { result ->
                    applyResult(
                        flow = _announcements,
                        result = result,
                        saveCache = { cache.saveAnnouncements(it) },
                        sample = SampleData.sampleAnnouncements
                    )
                }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            refreshInto(
                flow = rawCenters,
                loadCache = { cache.loadCenters() },
                saveCache = { cache.saveCenters(it) },
                fetch = { centerRepo.fetchPublicEvacuationCenters() },
                sample = SampleData.sampleCenters
            )
        }
        viewModelScope.launch {
            refreshInto(
                flow = _announcements,
                loadCache = { cache.loadAnnouncements() },
                saveCache = { cache.saveAnnouncements(it) },
                fetch = { announcementRepo.fetchPublicAnnouncements() },
                sample = SampleData.sampleAnnouncements
            )
        }
    }

    private suspend fun <T> refreshInto(
        flow: MutableStateFlow<DataState<T>>,
        loadCache: () -> LocalCache.Cached<List<T>>?,
        saveCache: (List<T>) -> Unit,
        fetch: suspend () -> Result<List<T>>,
        sample: List<T>
    ) {
        // 1. Show saved data immediately, if we have any and nothing is on screen yet.
        loadCacheInto(flow, loadCache)
        flow.update { it.copy(isLoading = true) }

        // 2. Ask the server.
        applyResult(flow, fetch(), saveCache, sample)
    }

    private suspend fun <T> loadCacheInto(
        flow: MutableStateFlow<DataState<T>>,
        loadCache: () -> LocalCache.Cached<List<T>>?
    ) {
        if (flow.value.items.isEmpty()) {
            val cached = withContext(Dispatchers.IO) { loadCache() }
            if (cached != null) {
                flow.value = DataState(
                    items = cached.value,
                    isLoading = true,
                    isFromCache = true,
                    lastUpdatedMillis = cached.savedAtMillis
                )
            }
        }
    }

    private suspend fun <T> applyResult(
        flow: MutableStateFlow<DataState<T>>,
        result: Result<List<T>>,
        saveCache: (List<T>) -> Unit,
        sample: List<T>
    ) {
        val fresh = result.getOrNull()
        if (fresh != null) {
            try {
                withContext(Dispatchers.IO) { saveCache(fresh) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A cache write failure must not discard fresh data.
            }
            flow.value = DataState(
                items = fresh,
                isLoading = false,
                lastUpdatedMillis = System.currentTimeMillis()
            )
            return
        }

        // 3. Failed: keep whatever real data we already have.
        val current = flow.value
        flow.value = when {
            current.items.isNotEmpty() && !current.isSample ->
                current.copy(isLoading = false, isFromCache = true, hasError = true)
            BuildConfig.DEBUG ->
                DataState(items = sample, isLoading = false, isSample = true, hasError = true)
            else ->
                DataState(isLoading = false, hasError = true)
        }
    }

    /** 7-day forecast, refreshed every 30 minutes while the app is open. Failures keep the last forecast. */
    private fun startForecastLoop() {
        viewModelScope.launch {
            while (isActive) {
                val days = forecastRepo.fetchDavaoForecast().getOrNull()
                if (days != null) {
                    _forecast.value = ForecastState(
                        days = days,
                        isLoading = false,
                        hasError = false,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                    delay(FORECAST_REFRESH_MS)
                } else {
                    _forecast.value = _forecast.value.copy(isLoading = false, hasError = true)
                    delay(WEATHER_RETRY_MS)
                }
            }
        }
    }

    /** Checks the USGS feed every few minutes while the app is open. Failures keep the last data and flag an error. */
    private fun startEarthquakeLoop() {
        viewModelScope.launch {
            while (isActive) {
                val result = earthquakeRepo.fetchNearDavao()
                val events = result.getOrNull()
                if (events != null) {
                    _earthquakes.value = EarthquakeState(
                        events = events,
                        isLoading = false,
                        hasError = false,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                    delay(EARTHQUAKE_REFRESH_MS)
                } else {
                    _earthquakes.value = _earthquakes.value.copy(isLoading = false, hasError = true)
                    delay(WEATHER_RETRY_MS)
                }
            }
        }
    }

    private fun startWeatherLoop() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { cache.loadWeather() }
            if (saved != null && !isTooOld(saved.value.fetchedAtMillis)) {
                _weather.value = WeatherState.Available(saved.value, isStale = true)
            }

            while (isActive) {
                val fresh = weatherRepo.fetchDavaoLiveWeather()
                if (fresh != null) {
                    withContext(Dispatchers.IO) { cache.saveWeather(fresh) }
                    _weather.value = WeatherState.Available(fresh, isStale = false)
                    delay(WEATHER_REFRESH_MS)
                } else {
                    val current = _weather.value
                    _weather.value =
                        if (current is WeatherState.Available && !isTooOld(current.data.fetchedAtMillis)) {
                            current.copy(isStale = true)
                        } else {
                            WeatherState.Unavailable
                        }
                    delay(WEATHER_RETRY_MS)
                }
            }
        }
    }

    private fun isTooOld(fetchedAtMillis: Long) =
        System.currentTimeMillis() - fetchedAtMillis > WEATHER_MAX_STALE_MS

    /** Safe to call any time; does nothing unless location permission is granted. */
    @SuppressLint("MissingPermission")
    fun refreshLocation() {
        val app = getApplication<Application>()
        if (!LocationUtils.hasLocationPermission(app)) return
        val cancellation = CancellationTokenSource()
        try {
            LocationServices.getFusedLocationProviderClient(app)
                .getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellation.token
                )
                .addOnSuccessListener { location ->
                    if (location != null) {
                        _userLocation.value = location.latitude to location.longitude
                    }
                }
                .addOnCompleteListener { cancellation.cancel() }
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call. Ignore.
            cancellation.cancel()
        }
    }

    private companion object {
        const val WEATHER_REFRESH_MS = 15 * 60_000L
        const val WEATHER_RETRY_MS = 60_000L
        const val EARTHQUAKE_REFRESH_MS = 10 * 60_000L
        const val FORECAST_REFRESH_MS = 30 * 60_000L
        const val WEATHER_MAX_STALE_MS = 3 * 60 * 60_000L
    }
}
