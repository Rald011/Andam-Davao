package com.example.andamdavao.ui

import android.annotation.SuppressLint
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.R
import com.example.andamdavao.data.local.LocalCache
import com.example.andamdavao.data.local.ThemeMode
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
import com.example.andamdavao.data.model.UserRole
import com.example.andamdavao.data.repository.AuthRepository
import com.example.andamdavao.data.repository.ChangePasswordResult
import com.example.andamdavao.data.repository.DeleteAccountResult
import com.example.andamdavao.data.repository.UpdateDisplayNameResult
import com.example.andamdavao.data.repository.EvacuationCenterRepository
import com.example.andamdavao.data.repository.SetPasswordResult
import com.example.andamdavao.data.repository.WeatherRepository
import com.example.andamdavao.data.repository.mapAuthError
import com.example.andamdavao.utils.AuthValidation
import com.example.andamdavao.utils.CenterLogic
import com.example.andamdavao.utils.LocationUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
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

sealed interface AuthState {
    data object SignedOut : AuthState
    data object Working : AuthState
    data class SignedIn(val displayName: String, val role: UserRole) : AuthState
    data class Error(val message: String) : AuthState
}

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
    private val authRepo = AuthRepository()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Working)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()
    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()
    private val _deleteRequiresPassword = MutableStateFlow(false)
    val deleteRequiresPassword: StateFlow<Boolean> = _deleteRequiresPassword.asStateFlow()
    private val _accountActionInProgress = MutableStateFlow(false)
    val accountActionInProgress: StateFlow<Boolean> = _accountActionInProgress.asStateFlow()
    private val _accountMessage = MutableStateFlow<String?>(null)
    val accountMessage: StateFlow<String?> = _accountMessage.asStateFlow()
    private val _accountMessageIsError = MutableStateFlow(false)
    val accountMessageIsError: StateFlow<Boolean> = _accountMessageIsError.asStateFlow()
    private val _hasPassword = MutableStateFlow(false)
    val hasPassword: StateFlow<Boolean> = _hasPassword.asStateFlow()
    private val _emailVerified = MutableStateFlow(false)
    val emailVerified: StateFlow<Boolean> = _emailVerified.asStateFlow()
    private val _themeMode = MutableStateFlow(cache.loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()
    private val _favoritesMessage = MutableStateFlow<String?>(null)
    val favoritesMessage: StateFlow<String?> = _favoritesMessage.asStateFlow()
    private var signedInUid: String? = null
    private var authActionInProgress = false
    private var canSyncFavorites = false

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
        _favorites.value = cache.loadGuestFavoriteIds()
        loadCachedData()
        observeCentersLive()
        observeAnnouncementsLive()
        startPollingLoops()
        observeAuthState()
    }

    /** Show saved data immediately. The live listeners replace it with server data. */
    private fun loadCachedData() {
        viewModelScope.launch {
            val hasCache = loadCacheInto(rawCenters) { cache.loadCenters() }
            showOfflineIfNeeded(
                flow = rawCenters,
                hasCache = hasCache,
                saveCache = { cache.saveCenters(it) },
                sample = SampleData.sampleCenters
            )
        }
        viewModelScope.launch {
            val hasCache = loadCacheInto(_announcements) { cache.loadAnnouncements() }
            showOfflineIfNeeded(
                flow = _announcements,
                hasCache = hasCache,
                saveCache = { cache.saveAnnouncements(it) },
                sample = SampleData.sampleAnnouncements
            )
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
    ): Boolean {
        if (flow.value.items.isEmpty()) {
            val cached = withContext(Dispatchers.IO) { loadCache() }
            if (cached != null) {
                flow.update { current ->
                    if (current.items.isEmpty() && current.lastUpdatedMillis == null) {
                        DataState(
                            items = cached.value,
                            isLoading = true,
                            isFromCache = true,
                            lastUpdatedMillis = cached.savedAtMillis
                        )
                    } else {
                        current
                    }
                }
                return true
            }
        }
        return false
    }

    /**
     * A fresh install with no network never gets a listener result, so the screen would
     * stay on "loading" forever. Show the offline banner (and the debug sample fallback)
     * instead. A live result may already have cleared isLoading, in which case do nothing.
     */
    private suspend fun <T> showOfflineIfNeeded(
        flow: MutableStateFlow<DataState<T>>,
        hasCache: Boolean,
        saveCache: (List<T>) -> Unit,
        sample: List<T>
    ) {
        if (!flow.value.isLoading || hasNetwork()) return
        val message = getApplication<Application>().getString(R.string.status_banner_load_error)
        if (hasCache) {
            flow.update { it.copy(isLoading = false, hasError = true, errorMessage = message) }
        } else {
            applyResult(flow, Result.failure(Exception(message)), saveCache, sample)
        }
    }

    private fun hasNetwork(): Boolean {
        val manager = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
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
        val message = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            ?: getApplication<Application>().getString(R.string.error_server_unreachable)
        val current = flow.value
        flow.value = when {
            current.items.isNotEmpty() && !current.isSample ->
                current.copy(
                    isLoading = false,
                    isFromCache = true,
                    hasError = true,
                    errorMessage = message
                )
            BuildConfig.DEBUG ->
                DataState(
                    items = sample,
                    isLoading = false,
                    isSample = true,
                    hasError = true,
                    errorMessage = message
                )
            else ->
                DataState(isLoading = false, hasError = true, errorMessage = message)
        }
    }

    /**
     * Weather, earthquake, and forecast polling only runs while the app is in the
     * foreground. The process lifecycle reaches STARTED once a screen is visible and
     * drops below it when the app is no longer visible, which cancels the loops.
     */
    private fun startPollingLoops() {
        viewModelScope.launch {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { startWeatherLoop() }
                launch { startEarthquakeLoop() }
                launch { startForecastLoop() }
            }
        }
    }

    /** 7-day forecast, refreshed every 30 minutes while the app is open. Failures keep the last forecast. */
    private suspend fun startForecastLoop() {
        while (currentCoroutineContext().isActive) {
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

    /** Checks the USGS feed every few minutes while the app is open. Failures keep the last data and flag an error. */
    private suspend fun startEarthquakeLoop() {
        while (currentCoroutineContext().isActive) {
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

    private suspend fun startWeatherLoop() {
        val saved = withContext(Dispatchers.IO) { cache.loadWeather() }
        if (saved != null && !isTooOld(saved.value.fetchedAtMillis)) {
            _weather.value = WeatherState.Available(saved.value, isStale = true)
        }

        while (currentCoroutineContext().isActive) {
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

    private fun observeAuthState() {
        viewModelScope.launch {
            authRepo.authState
                .catch { emit(null) }
                .collect { user ->
                    if (user == null) {
                        signedInUid = null
                        canSyncFavorites = false
                        _deleteRequiresPassword.value = false
                        _hasPassword.value = false
                        _emailVerified.value = false
                        _authState.value = AuthState.SignedOut
                        _favorites.value = cache.loadGuestFavoriteIds()
                    } else if (!authActionInProgress) {
                        hydrateSession(user.uid, user.displayName)
                    }
                }
        }
    }

    private suspend fun hydrateSession(uid: String, fallbackName: String) {
        if (signedInUid == uid && _authState.value is AuthState.SignedIn) return
        _authState.value = AuthState.Working
        signedInUid = uid

        val role = authRepo.checkAdminRole(uid)
        val localFavorites = cache.loadFavoriteIds(uid)
        val profile = authRepo.loadUserProfile(uid).getOrNull()
        canSyncFavorites = profile != null
        val remoteFavorites = profile?.favorites.orEmpty()
        val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
            ?: fallbackName.takeIf { it.isNotBlank() }
            ?: getApplication<Application>().getString(R.string.more_role_resident)

        // Guest favorites merge into an account only on its first sign-in on this device.
        val guestFavorites = if (localFavorites == null) cache.loadGuestFavoriteIds() else emptySet()
        val favorites = (localFavorites.orEmpty() + guestFavorites + remoteFavorites)
            .take(MAX_FAVORITES)
            .toSet()
        _favorites.value = favorites
        if (profile != null) {
            cache.saveFavoriteIds(uid, favorites)
            if (favorites != remoteFavorites.toSet()) {
                authRepo.saveFavorites(uid, favorites.toList())
            }
        }

        updateAccountSecurityState()
        _authState.value = AuthState.SignedIn(displayName, role)
    }

    /** True when Firebase already has a user, so the splash can skip the sign-in screen. */
    fun hasSignedInUser(): Boolean = authRepo.currentUser != null

    fun signIn(email: String, password: String) {
        if (!AuthValidation.isValidEmail(email)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_invalid_email)
            )
            return
        }
        if (!AuthValidation.isValidPassword(password)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_password_too_short)
            )
            return
        }

        _authState.value = AuthState.Working
        _authMessage.value = null
        authActionInProgress = true
        viewModelScope.launch {
            try {
                val result = authRepo.signIn(email, password)
                if (result.isSuccess) {
                    val user = authRepo.currentUser
                    if (user != null) {
                        hydrateSession(user.uid, user.displayName.orEmpty())
                    } else {
                        _authState.value = AuthState.Error(
                            getApplication<Application>().getString(R.string.error_sign_in_failed)
                        )
                    }
                } else {
                    _authState.value = AuthState.Error(mapAuthError(result.exceptionOrNull()))
                }
            } finally {
                authActionInProgress = false
            }
        }
    }

    fun signInWithGoogle(idToken: String) {
        _authState.value = AuthState.Working
        _authMessage.value = null
        authActionInProgress = true
        viewModelScope.launch {
            try {
                val result = authRepo.signInWithGoogle(idToken)
                if (result.isSuccess) {
                    val user = authRepo.currentUser
                    if (user != null) {
                        hydrateSession(user.uid, user.displayName.orEmpty())
                    } else {
                        _authState.value = AuthState.Error(
                            getApplication<Application>().getString(R.string.error_google_sign_in_failed)
                        )
                    }
                } else {
                    _authState.value = AuthState.Error(mapAuthError(result.exceptionOrNull()))
                }
            } finally {
                authActionInProgress = false
            }
        }
    }

    fun signUp(email: String, password: String, displayName: String) {
        if (!AuthValidation.isValidEmail(email)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_invalid_email)
            )
            return
        }
        if (!AuthValidation.isValidPassword(password)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_password_too_short)
            )
            return
        }
        if (!AuthValidation.isValidDisplayName(displayName)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_invalid_display_name)
            )
            return
        }

        _authState.value = AuthState.Working
        _authMessage.value = null
        authActionInProgress = true
        viewModelScope.launch {
            try {
                val result = authRepo.signUp(email, password, displayName)
                if (result.isSuccess) {
                    val user = authRepo.currentUser
                    if (user != null) {
                        hydrateSession(user.uid, displayName.trim())
                    } else {
                        _authState.value = AuthState.SignedIn(
                            displayName.trim(),
                            UserRole.RESIDENT
                        )
                    }
                    _authMessage.value =
                        getApplication<Application>().getString(R.string.message_account_created)
                } else {
                    _authState.value = AuthState.Error(mapAuthError(result.exceptionOrNull()))
                }
            } finally {
                authActionInProgress = false
            }
        }
    }

    fun signOut() {
        authActionInProgress = false
        authRepo.signOut()
        signedInUid = null
        canSyncFavorites = false
        _deleteRequiresPassword.value = false
        _hasPassword.value = false
        _emailVerified.value = false
        _authState.value = AuthState.SignedOut
        _favorites.value = cache.loadGuestFavoriteIds()
        _authMessage.value = null
    }

    fun sendPasswordReset(email: String) {
        if (!AuthValidation.isValidEmail(email)) {
            _authState.value = AuthState.Error(
                getApplication<Application>().getString(R.string.error_invalid_email)
            )
            return
        }

        _authState.value = AuthState.Working
        _authMessage.value = null
        viewModelScope.launch {
            val result = authRepo.sendPasswordReset(email)
            if (result.isSuccess) {
                _authState.value = AuthState.SignedOut
                _authMessage.value =
                    getApplication<Application>().getString(R.string.message_password_reset_sent)
            } else {
                _authState.value = AuthState.Error(mapAuthError(result.exceptionOrNull()))
            }
        }
    }

    fun sendEmailVerification() {
        _accountMessage.value = null
        viewModelScope.launch {
            val result = authRepo.sendEmailVerification()
            val message = if (result.isSuccess) {
                getApplication<Application>().getString(R.string.message_verification_sent)
            } else {
                mapAuthError(result.exceptionOrNull())
            }
            _authMessage.value = message
            _accountMessageIsError.value = result.isFailure
            _accountMessage.value = message
        }
    }

    fun refreshAccountState() {
        updateAccountSecurityState()
        viewModelScope.launch {
            authRepo.reloadUser()
            updateAccountSecurityState()
        }
    }

    private fun updateAccountSecurityState() {
        _hasPassword.value = authRepo.hasPassword()
        _emailVerified.value = authRepo.currentUser?.isEmailVerified == true
    }

    fun requestDeletePassword() {
        _deleteRequiresPassword.value = true
    }

    fun showAccountError(message: String) {
        _accountMessageIsError.value = true
        _accountMessage.value = message
    }

    fun deleteAccount(password: String? = null, googleIdToken: String? = null) {
        val previous = _authState.value
        _authState.value = AuthState.Working
        _authMessage.value = null
        _accountMessage.value = null
        viewModelScope.launch {
            when (val result = authRepo.deleteAccount(password, googleIdToken)) {
                DeleteAccountResult.Success -> {
                    signedInUid?.let { cache.clearFavoriteIds(it) }
                    signedInUid = null
                    canSyncFavorites = false
                    _deleteRequiresPassword.value = false
                    _hasPassword.value = false
                    _emailVerified.value = false
                    _favorites.value = cache.loadGuestFavoriteIds()
                    _authState.value = AuthState.SignedOut
                    _authMessage.value =
                        getApplication<Application>().getString(R.string.message_account_deleted)
                }
                DeleteAccountResult.RequiresRecentLogin -> {
                    _authState.value = previous
                    if (authRepo.hasPassword()) {
                        _deleteRequiresPassword.value = true
                        _authMessage.value = getApplication<Application>()
                            .getString(R.string.message_delete_requires_password)
                    } else {
                        showAccountError(
                            getApplication<Application>()
                                .getString(R.string.message_set_password_requires_recent_login)
                        )
                    }
                }
                is DeleteAccountResult.Failure -> {
                    _authState.value = if (previous is AuthState.SignedIn) {
                        previous
                    } else {
                        AuthState.Error(result.message)
                    }
                    _authMessage.value = result.message
                    _accountMessageIsError.value = true
                    _accountMessage.value = result.message
                }
            }
        }
    }

    fun updateDisplayName(displayName: String) {
        if (!AuthValidation.isValidDisplayName(displayName)) {
            _accountMessageIsError.value = true
            _accountMessage.value =
                getApplication<Application>().getString(R.string.error_invalid_display_name)
            return
        }
        _accountActionInProgress.value = true
        _accountMessage.value = null
        viewModelScope.launch {
            when (val result = authRepo.updateDisplayName(displayName)) {
                UpdateDisplayNameResult.Success -> {
                    val current = _authState.value
                    if (current is AuthState.SignedIn) {
                        _authState.value = current.copy(displayName = displayName.trim())
                    }
                    _accountMessageIsError.value = false
                    _accountMessage.value =
                        getApplication<Application>().getString(R.string.message_display_name_updated)
                }
                is UpdateDisplayNameResult.Failure -> {
                    _accountMessageIsError.value = true
                    _accountMessage.value = result.message
                }
            }
            _accountActionInProgress.value = false
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ) {
        val validationError = AuthValidation.passwordChangeError(newPassword, confirmPassword)
        if (validationError != null) {
            _accountMessageIsError.value = true
            _accountMessage.value = validationError
            return
        }
        _accountActionInProgress.value = true
        _accountMessage.value = null
        viewModelScope.launch {
            when (val result = authRepo.changePassword(currentPassword, newPassword)) {
                ChangePasswordResult.Success -> {
                    _accountMessageIsError.value = false
                    _accountMessage.value =
                        getApplication<Application>().getString(R.string.message_password_updated)
                }
                is ChangePasswordResult.Failure -> {
                    _accountMessageIsError.value = true
                    _accountMessage.value = result.message
                }
            }
            _accountActionInProgress.value = false
        }
    }

    fun setPassword(newPassword: String, confirmPassword: String) {
        val validationError = AuthValidation.passwordChangeError(newPassword, confirmPassword)
        if (validationError != null) {
            _accountMessageIsError.value = true
            _accountMessage.value = validationError
            return
        }
        _accountActionInProgress.value = true
        _accountMessage.value = null
        viewModelScope.launch {
            when (val result = authRepo.setPassword(newPassword)) {
                SetPasswordResult.Success -> {
                    updateAccountSecurityState()
                    _hasPassword.value = true
                    _accountMessageIsError.value = false
                    _accountMessage.value =
                        getApplication<Application>().getString(R.string.message_password_set)
                }
                SetPasswordResult.EmailUnavailable -> {
                    _accountMessageIsError.value = true
                    _accountMessage.value = getApplication<Application>()
                        .getString(R.string.error_set_password_unavailable)
                }
                SetPasswordResult.RequiresRecentLogin -> {
                    _accountMessageIsError.value = true
                    _accountMessage.value = getApplication<Application>()
                        .getString(R.string.message_set_password_requires_recent_login)
                }
                is SetPasswordResult.Failure -> {
                    _accountMessageIsError.value = true
                    _accountMessage.value = result.message
                }
            }
            _accountActionInProgress.value = false
        }
    }

    fun clearCachedData() {
        cache.clearCachedData()
        // The saved copy is gone, so the screen must not keep showing it.
        rawCenters.value = DataState(isLoading = false)
        _announcements.value = DataState(isLoading = false)
    }

    fun setThemeMode(mode: ThemeMode) {
        if (_themeMode.value == mode) return
        _themeMode.value = mode
        cache.saveThemeMode(mode)
        applyApplicationNightMode(mode)
    }

    private fun applyApplicationNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val manager = getApplication<Application>().getSystemService(UiModeManager::class.java) ?: return
        manager.setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }
        )
    }

    fun clearAccountMessage() {
        _accountMessage.value = null
    }

    fun clearDeletePasswordRequirement() {
        _deleteRequiresPassword.value = false
    }

    fun clearAuthMessage() {
        _authMessage.value = null
    }

    fun clearAuthError() {
        if (_authState.value is AuthState.Error) {
            _authState.value = AuthState.SignedOut
        }
    }

    fun toggleFavorite(centerId: String) {
        if (centerId.isBlank()) return
        val current = _favorites.value
        val removing = centerId in current
        if (!removing && current.size >= MAX_FAVORITES) {
            _favoritesMessage.value = getApplication<Application>()
                .getString(R.string.message_favorites_limit, MAX_FAVORITES)
            return
        }
        val updated = if (removing) current - centerId else current + centerId
        _favorites.value = updated

        val uid = signedInUid
        if (uid == null) {
            cache.saveGuestFavoriteIds(updated)
            return
        }
        cache.saveFavoriteIds(uid, updated)
        if (!canSyncFavorites) return
        viewModelScope.launch {
            val result = authRepo.saveFavorites(uid, updated.toList())
            if (result.isFailure) {
                // The server still has the old set, so put the favorite back.
                if (_favorites.value == updated) {
                    _favorites.value = current
                    cache.saveFavoriteIds(uid, current)
                }
                _favoritesMessage.value = getApplication<Application>()
                    .getString(R.string.message_favorites_save_failed)
            }
        }
    }

    fun clearFavoritesMessage() {
        _favoritesMessage.value = null
    }

    private companion object {
        const val WEATHER_REFRESH_MS = 15 * 60_000L
        const val WEATHER_RETRY_MS = 60_000L
        const val EARTHQUAKE_REFRESH_MS = 10 * 60_000L
        const val FORECAST_REFRESH_MS = 30 * 60_000L
        const val WEATHER_MAX_STALE_MS = 3 * 60 * 60_000L
        const val MAX_FAVORITES = 100
    }
}
