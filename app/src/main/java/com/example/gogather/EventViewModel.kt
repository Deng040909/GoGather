package com.example.gogather

import android.app.Application
import android.content.Context
import android.location.Geocoder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class EventFilter(val label: String) {
    ALL("All"), TODAY("Today"), NEARBY("Near Me"), FREE("Free")
}

enum class PostResult { OK, APPROXIMATE, NOT_FOUND }

class EventViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("gogather", Context.MODE_PRIVATE)
    private val db = AppDatabase.get(app)
    private val dao = db.eventDao()
    private val userDao = db.userDao()
    private val notifDao = db.notificationDao()
    private val baseGoing = emptyMap<Int, Int>()
    private var posting = false

    private val _user = MutableStateFlow<User?>(null)
    private val _authReady = MutableStateFlow(false)
    private val _filter = MutableStateFlow(EventFilter.ALL)
    private val _loc = MutableStateFlow(SAMPLE_LAT to SAMPLE_LNG)
    private val _saved = MutableStateFlow<Set<Int>>(emptySet())
    private val _going = MutableStateFlow<Set<Int>>(emptySet())

    val user: StateFlow<User?> = _user
    val authReady: StateFlow<Boolean> = _authReady
    val filter: StateFlow<EventFilter> = _filter
    val location: StateFlow<Pair<Double, Double>> = _loc
    val saved: StateFlow<Set<Int>> = _saved
    val going: StateFlow<Set<Int>> = _going

    val allEvents: StateFlow<List<Event>> =
        dao.getAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Only approved events are public. Pending and rejected ones are hidden.
    val visibleEvents: StateFlow<List<Event>> = allEvents
        .map { list -> list.filter { it.status == "approved" } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // An organizer's own submissions, with their approval status.
    val myEvents: StateFlow<List<Event>> = combine(allEvents, _user) { list, u ->
        if (u == null) emptyList() else list.filter { it.organizerId == u.id }.sortedByDescending { it.id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pending: StateFlow<List<Event>> = allEvents
        .map { list -> list.filter { it.status == "pending" } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val notifications: StateFlow<List<AppNotification>> = _user
        .flatMapLatest { u -> if (u == null) flowOf(emptyList()) else notifDao.forUser(u.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val events: StateFlow<List<Event>> = combine(visibleEvents, _filter, _loc) { list, f, (lat, lng) ->
        list.filter {
            when (f) {
                EventFilter.ALL -> true
                EventFilter.TODAY -> it.hoursUntil() in 0.0..24.0
                EventFilter.NEARBY -> it.distanceKm(lat, lng) <= 5.0
                EventFilter.FREE -> it.isFree
            }
        }.sortedBy { it.score(lat, lng) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            val id = prefs.getInt("session_user", 0)
            if (id != 0) {
                val u = userDao.findById(id)
                _user.value = u
                if (u == null) prefs.edit().remove("session_user").apply()
            }
            reloadUserLists()
            _authReady.value = true
        }
    }

    // ---- Accounts ----

    fun signUp(name: String, email: String, password: String, wantsToHost: Boolean, onResult: (String?) -> Unit) {
        val n = name.trim()
        val mail = email.trim().lowercase()
        val problem = when {
            n.isBlank() -> "Please enter your name."
            !android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches() -> "Please enter a valid email."
            password.length < 6 -> "Password must be at least 6 characters."
            else -> null
        }
        if (problem != null) { onResult(problem); return }
        viewModelScope.launch {
            try {
                if (userDao.findByEmail(mail) != null) {
                    onResult("That email is already registered.")
                    return@launch
                }
                val salt = PasswordHasher.newSalt()
                val hash = withContext(Dispatchers.Default) { PasswordHasher.hash(password, salt) }
                val id = userDao.insert(
                    User(name = n, email = mail, passwordHash = hash, salt = salt,
                        role = if (wantsToHost) "organizer" else "user")
                ).toInt()
                _user.value = userDao.findById(id)
                prefs.edit().putInt("session_user", id).apply()
                reloadUserLists()
                onResult(null)
            } catch (e: Exception) {
                onResult("Could not create the account. Please try again.")
            }
        }
    }

    fun logIn(email: String, password: String, onResult: (String?) -> Unit) {
        val mail = email.trim().lowercase()
        if (mail.isBlank() || password.isBlank()) { onResult("Enter your email and password."); return }
        viewModelScope.launch {
            val u = userDao.findByEmail(mail)
            val ok = u != null &&
                    withContext(Dispatchers.Default) { PasswordHasher.hash(password, u.salt) } == u.passwordHash
            if (!ok || u == null) { onResult("Wrong email or password."); return@launch }
            _user.value = u
            prefs.edit().putInt("session_user", u.id).apply()
            reloadUserLists()
            onResult(null)
        }
    }

    fun logOut() {
        _user.value = null
        prefs.edit().remove("session_user").apply()
        reloadUserLists()
    }

    private fun idKey(base: String) = "${base}_${_user.value?.id ?: 0}"

    private fun reloadUserLists() {
        _saved.value = loadIds(idKey("saved"))
        _going.value = loadIds(idKey("going"))
    }

    // ---- Notifications ----

    fun markNotificationsRead() {
        val u = _user.value ?: return
        viewModelScope.launch { notifDao.markAllRead(u.id) }
    }

    // ---- Events ----

    fun setFilter(f: EventFilter) { _filter.value = f }
    fun setLocation(lat: Double, lng: Double) { _loc.value = lat to lng }

    fun toggleSaved(id: Int) {
        _saved.value = _saved.value.let { if (id in it) it - id else it + id }
        saveIds(idKey("saved"), _saved.value)
    }

    fun toggleGoing(id: Int) {
        _going.value = _going.value.let { if (id in it) it - id else it + id }
        saveIds(idKey("going"), _going.value)
    }

    fun goingCount(id: Int, g: Set<Int>) = (baseGoing[id] ?: 0) + if (id in g) 1 else 0

    fun addEvent(
        title: String, description: String, category: String,
        startTime: Long, venue: String, isFree: Boolean, organizer: String,
        price: Double = 0.0, address: String = "",
        onResult: (PostResult) -> Unit = {}
    ) {
        val u = _user.value ?: return
        if (u.role != "organizer" && u.role != "admin") return
        if (posting) return
        posting = true
        viewModelScope.launch {
            val (lat, lng, result) = resolveVenue(venue, address)
            if (result == PostResult.NOT_FOUND) {
                posting = false
                onResult(result)
                return@launch
            }
            val newId = dao.insert(
                Event(
                    title = title, description = description, category = category,
                    startTime = startTime, venue = venue, lat = lat, lng = lng,
                    isFree = isFree, organizer = organizer, price = price, address = address,
                    organizerId = u.id,
                    status = if (u.role == "admin") "approved" else "pending"
                )
            ).toInt()
            _going.value = _going.value + newId
            saveIds(idKey("going"), _going.value)
            _filter.value = EventFilter.ALL
            posting = false
            onResult(result)
        }
    }

    // Only an admin can approve or reject. The organizer is notified either way.
    fun setStatus(id: Int, status: String) {
        if (_user.value?.role != "admin") return
        val e = allEvents.value.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            dao.setStatus(id, status)
            if (e.organizerId != 0) {
                val msg = if (status == "approved")
                    "Good news! Your event \"${e.title}\" was approved and is now live."
                else
                    "Your event \"${e.title}\" was rejected by the admin."
                notifDao.insert(
                    AppNotification(userId = e.organizerId, message = msg, createdAt = System.currentTimeMillis())
                )
            }
        }
    }

    fun deleteEvent(id: Int) {
        val u = _user.value ?: return
        val e = allEvents.value.firstOrNull { it.id == id } ?: return
        if (u.role != "admin" && e.organizerId != u.id) return
        viewModelScope.launch { dao.deleteById(id) }
        _saved.value = _saved.value - id
        _going.value = _going.value - id
        saveIds(idKey("saved"), _saved.value)
        saveIds(idKey("going"), _going.value)
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveVenue(venue: String, address: String): Triple<Double, Double, PostResult> =
        withContext(Dispatchers.IO) {
            val (curLat, curLng) = _loc.value
            if (!Geocoder.isPresent()) {
                return@withContext Triple(curLat, curLng, PostResult.APPROXIMATE)
            }
            try {
                val geo = Geocoder(getApplication<Application>(), Locale.getDefault())
                val box = 1.0
                val queries = listOf("$venue, $address", address).filter { it.isNotBlank() }.distinct()
                for (q in queries) {
                    val nearby = geo.getFromLocationName(q, 1, curLat - box, curLng - box, curLat + box, curLng + box)
                    val hits = if (nearby.isNullOrEmpty()) geo.getFromLocationName(q, 1) else nearby
                    val a = hits?.firstOrNull()
                    if (a != null) return@withContext Triple(a.latitude, a.longitude, PostResult.OK)
                }
                Triple(0.0, 0.0, PostResult.NOT_FOUND)
            } catch (e: Exception) {
                Triple(curLat, curLng, PostResult.APPROXIMATE)
            }
        }

    private fun saveIds(key: String, ids: Set<Int>) {
        prefs.edit().putString(key, ids.joinToString(",")).apply()
    }

    private fun loadIds(key: String): Set<Int> =
        (prefs.getString(key, "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet()
}