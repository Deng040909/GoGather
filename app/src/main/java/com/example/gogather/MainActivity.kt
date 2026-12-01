package com.example.gogather

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val Teal = Color(0xFF018F84)
val Orange = Color(0xFFFF6B24)
private val SoftBg = Color(0xFFF1F8F7)

class MainActivity : ComponentActivity() {
    private val vm: EventViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = Teal, secondary = Orange, background = SoftBg, surface = Color.White)
            ) {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                var guest by rememberSaveable { mutableStateOf(false) }
                val user by vm.user.collectAsStateWithLifecycle()
                val ready by vm.authReady.collectAsStateWithLifecycle()

                when {
                    showSplash -> LogoSplash(onDone = { showSplash = false })
                    !ready -> Box(Modifier.fillMaxSize())
                    user == null && !guest -> AuthScreen(vm, onGuest = { guest = true })
                    else -> LocationGate(onGranted = { fetchLocation() }) { locationOn, enable ->
                        GoGatherApp(
                            vm, locationOn, enable,
                            onLogin = { guest = false },
                            onLogout = { vm.logOut(); guest = false }
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation() {
        LocationServices.getFusedLocationProviderClient(this)
            .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
            .addOnSuccessListener { it?.let { l -> vm.setLocation(l.latitude, l.longitude) } }
    }
}

private val categories = listOf("Workshops", "Music", "Food & Markets", "Volunteering", "Sports", "Family", "Others")

private fun categoryStyle(c: String): Pair<Color, String> = when (c) {
    "Music" -> Color(0xFF8E44AD) to "🎵"
    "Food & Markets" -> Color(0xFFE67E22) to "🍜"
    "Workshops" -> Color(0xFF2980B9) to "🛠️"
    "Volunteering" -> Color(0xFF27AE60) to "🌱"
    "Sports" -> Color(0xFFC0392B) to "⚽"
    "Family" -> Color(0xFFD81B60) to "👨‍👩‍👧"
    "Academic" -> Color(0xFF3F51B5) to "🎓"
    else -> Color(0xFF607D8B) to "📌"
}

private fun roleLabel(role: String) = when (role) {
    "admin" -> "Admin"
    "organizer" -> "Organizer"
    else -> "User"
}

fun fmt(t: Long): String = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(t))
private fun fmtDist(km: Double) = if (km > 100) "100+ km" else "%.1f km".format(km)

private fun pickDateTime(ctx: Context, onPicked: (Long) -> Unit) {
    val now = Calendar.getInstance()
    DatePickerDialog(ctx, { _, y, m, d ->
        TimePickerDialog(ctx, { _, h, min ->
            val cal = Calendar.getInstance().apply {
                set(y, m, d, h, min, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onPicked(cal.timeInMillis)
        }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
    }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoGatherApp(
    vm: EventViewModel,
    locationOn: Boolean,
    onEnableLocation: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit
) {
    val ctx = LocalContext.current
    val user by vm.user.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val visible by vm.visibleEvents.collectAsStateWithLifecycle()
    val myEvents by vm.myEvents.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val notifs by vm.notifications.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val going by vm.going.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf("discover") }
    var selected by remember { mutableStateOf<Event?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Event?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var showNotifs by remember { mutableStateOf(false) }

    val u = user
    val isAdmin = u?.role == "admin"
    val isOrganizer = u?.role == "organizer"
    val canHost = isOrganizer || isAdmin
    val activeTab = when {
        tab == "review" && !isAdmin -> "discover"
        tab == "mine" && !isOrganizer -> "discover"
        else -> tab
    }
    val unread = notifs.filter { !it.isRead }

    val countOf: (Int) -> Int = { vm.goingCount(it, going) }
    val distOf: (Event) -> String = { fmtDist(it.distanceKm(loc.first, loc.second)) }
    fun launch(i: Intent) { runCatching { ctx.startActivity(i) } }
    fun needLogin() = Toast.makeText(ctx, "Log in to join events", Toast.LENGTH_SHORT).show()

    // Show a real Android notification for unread messages (asks permission once on Android 13+).
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) unread.forEach { Notifier.show(ctx, it.id, it.message) }
    }
    LaunchedEffect(unread.map { it.id }) {
        if (unread.isNotEmpty()) {
            if (Notifier.canPost(ctx)) unread.forEach { Notifier.show(ctx, it.id, it.message) }
            else if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.gogather_logo), "GoGather", Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("GoGather", fontFamily = FontFamily(Font(R.font.poppins_bold)), fontSize = 24.sp)
                    }
                },
                actions = {
                    if (u != null) {
                        IconButton(onClick = { showNotifs = true }) {
                            BadgedBox(badge = { if (unread.isNotEmpty()) Badge { Text("${unread.size}") } }) {
                                Text("🔔", fontSize = 20.sp)
                            }
                        }
                    }
                    if (u == null) {
                        TextButton(
                            onClick = onLogin,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                        ) { Text("Log in") }
                    } else {
                        Box {
                            TextButton(
                                onClick = { menuOpen = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                            ) { Text(u.name.substringBefore(" ") + " ▾") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("${u.name} · ${roleLabel(u.role)}") },
                                    onClick = {},
                                    enabled = false
                                )
                                DropdownMenuItem(
                                    text = { Text("Log out") },
                                    onClick = { menuOpen = false; onLogout() }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Teal,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            if (canHost) {
                ExtendedFloatingActionButton(
                    onClick = { showForm = true },
                    containerColor = Orange,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Host") }
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(activeTab == "discover", { tab = "discover" }, { Icon(Icons.Default.Home, null) }, label = { Text("Discover") })
                NavigationBarItem(activeTab == "saved", { tab = "saved" }, { Icon(Icons.Default.Favorite, null) }, label = { Text("Saved") })
                if (isOrganizer) {
                    NavigationBarItem(activeTab == "mine", { tab = "mine" }, { Icon(Icons.Default.Person, null) }, label = { Text("My Events") })
                }
                if (isAdmin) {
                    NavigationBarItem(activeTab == "review", { tab = "review" }, { Icon(Icons.Default.Check, null) },
                        label = { Text("Review (${pending.size})") })
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (!locationOn) LocationBanner(onEnableLocation)
            when (activeTab) {
                "discover" -> {
                    GreetingHeader(events.size)
                    LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EventFilter.values().toList()) { f ->
                            FilterChip(
                                selected = f == filter,
                                onClick = { vm.setFilter(f) },
                                label = { Text(f.label) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal, selectedLabelColor = Color.White)
                            )
                        }
                    }
                    if (events.isEmpty()) {
                        if (visible.isEmpty()) EmptyState(
                            "No gatherings yet",
                            if (canHost) "Be the first to host one in your area!" else "Check back soon for new events.",
                            onHost = if (canHost) ({ showForm = true }) else null
                        ) else EmptyState("Nothing matches this filter", "Try another filter.")
                    } else EventList(events, countOf, distOf) { selected = it }
                }
                "saved" -> {
                    val savedList = visible.filter { it.id in saved }.sortedBy { it.startTime }
                    if (savedList.isEmpty()) EmptyState("No saved events yet", "Tap Save on an event to keep it here.")
                    else EventList(savedList, countOf, distOf) { selected = it }
                }
                "mine" -> {
                    if (myEvents.isEmpty()) EmptyState(
                        "No submissions yet",
                        "Events you host show here with their approval status.",
                        onHost = { showForm = true }
                    ) else EventList(myEvents, countOf, distOf) { selected = it }
                }
                else -> ReviewScreen(
                    pending,
                    onApprove = { vm.setStatus(it.id, "approved") },
                    onReject = { vm.setStatus(it.id, "rejected") },
                    onOpen = { selected = it }
                )
            }
        }
    }

    if (showNotifs) {
        ModalBottomSheet(onDismissRequest = {
            showNotifs = false
            vm.markNotificationsRead()
            Notifier.clearAll(ctx)
        }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Notifications", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (notifs.isEmpty()) {
                    Text("No notifications yet.", color = Color.Gray)
                } else {
                    notifs.take(30).forEach { n ->
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (n.isRead) Color.White else Color(0xFFE3F4F2)
                            )
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(n.message)
                                Text(fmt(n.createdAt), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm && canHost) {
        HostEventSheet(
            defaultOrganizer = u?.name ?: "You",
            onDismiss = { showForm = false },
            onSubmit = { title, desc, cat, time, venue, free, organizer, price, address ->
                Toast.makeText(ctx, "Finding the venue…", Toast.LENGTH_SHORT).show()
                vm.addEvent(title, desc, cat, time, venue, free, organizer, price, address) { result ->
                    when (result) {
                        PostResult.NOT_FOUND -> Toast.makeText(
                            ctx, "Couldn't find that address. Add the street and city.", Toast.LENGTH_LONG
                        ).show()
                        else -> {
                            showForm = false
                            tab = if (isAdmin) "discover" else "mine"
                            val msg = when {
                                result == PostResult.APPROXIMATE ->
                                    "Posted, but the address lookup is unavailable, so the distance may be off."
                                isAdmin -> "Your event is posted!"
                                else -> "Submitted! An admin will review it, and you'll be notified."
                            }
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        )
    }

    confirmDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this event?") },
            text = { Text("\"${d.title}\" will be removed. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteEvent(d.id)
                    confirmDelete = null
                    selected = null
                    Toast.makeText(ctx, "Event deleted", Toast.LENGTH_SHORT).show()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }

    selected?.let { e ->
        val canDelete = u != null && (u.role == "admin" || e.organizerId == u.id)
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(e.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (e.status != "approved") {
                    Text("Status: ${e.status.replaceFirstChar { it.uppercase() }}", color = Orange, fontWeight = FontWeight.SemiBold)
                }
                Text(fmt(e.startTime))
                Text("${e.venue} · ${distOf(e)}")
                if (e.address.isNotBlank()) Text(e.address, color = Color.Gray)
                Text("By ${e.organizer} · ${e.priceLabel()}")
                Text(e.description)
                Text("${countOf(e.id)} going", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (u == null) needLogin() else vm.toggleGoing(e.id) }, Modifier.weight(1f)) {
                        Text(if (e.id in going) "Going ✓" else "I'm Going")
                    }
                    OutlinedButton(onClick = { if (u == null) needLogin() else vm.toggleSaved(e.id) }, Modifier.weight(1f)) {
                        Text(if (e.id in saved) "Unsave" else "Save")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(e.mapQuery())}")))
                    }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("Directions") }
                    OutlinedButton(onClick = {
                        launch(Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, e.title)
                            .putExtra(CalendarContract.Events.EVENT_LOCATION, e.mapQuery())
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.startTime)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.startTime + 2 * 3_600_000L))
                    }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("Calendar") }
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "${e.title} at ${e.mapQuery()}, ${fmt(e.startTime)}. Found on GoGather!")
                        launch(Intent.createChooser(send, null))
                    }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("Share") }
                }
                if (canDelete) {
                    TextButton(
                        onClick = { confirmDelete = e },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Delete event") }
                }
            }
        }
    }
}

@Composable
fun GreetingHeader(count: Int) {
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
        Text("Find your next gathering 📍", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Teal)
        val today = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
        Text("$today · ${if (count == 1) "1 event" else "$count events"}", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
    }
}

@Composable
fun EmptyState(title: String, subtitle: String, onHost: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(R.drawable.gogather_logo), null, Modifier.size(110.dp).alpha(0.35f))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, textAlign = TextAlign.Center, color = Color.Gray)
        if (onHost != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onHost) { Text("Host an event") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostEventSheet(
    defaultOrganizer: String,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, Long, String, Boolean, String, Double, String) -> Unit
) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var organizer by remember { mutableStateOf(defaultOrganizer) }
    var category by remember { mutableStateOf(categories[0]) }
    var customCategory by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var isFree by remember { mutableStateOf(true) }
    var time by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Host an event", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(),
                label = { Text("Event title") }, singleLine = true)
            OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth(),
                label = { Text("Description") }, minLines = 2)
            OutlinedTextField(venue, { venue = it }, Modifier.fillMaxWidth(),
                label = { Text("Venue name") }, singleLine = true)
            OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(),
                label = { Text("Address") },
                supportingText = { Text("Street and city, e.g. Taft Ave, Manila") },
                singleLine = true)
            OutlinedTextField(organizer, { organizer = it }, Modifier.fillMaxWidth(),
                label = { Text("Hosted by (your name or group)") }, singleLine = true)

            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { c ->
                    FilterChip(
                        selected = c == category,
                        onClick = { category = c },
                        label = { Text("${categoryStyle(c).second} $c") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal, selectedLabelColor = Color.White)
                    )
                }
            }

            if (category == "Others") {
                OutlinedTextField(
                    customCategory, { customCategory = it }, Modifier.fillMaxWidth(),
                    label = { Text("Your category (e.g. Gaming, Art)") }, singleLine = true
                )
            }

            OutlinedButton(onClick = { pickDateTime(ctx) { time = it } }, Modifier.fillMaxWidth()) {
                Text(time?.let { fmt(it) } ?: "Pick date & time")
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Free event", Modifier.weight(1f))
                Switch(checked = isFree, onCheckedChange = { isFree = it })
            }

            if (!isFree) {
                OutlinedTextField(
                    priceText,
                    { priceText = it.filter { c -> c.isDigit() || c == '.' } },
                    Modifier.fillMaxWidth(),
                    label = { Text("Price") },
                    prefix = { Text("₱ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = {
                val t = time
                val price = priceText.toDoubleOrNull() ?: 0.0
                val finalCategory = if (category == "Others") customCategory.trim() else category
                when {
                    title.isBlank() -> error = "Please add a title."
                    venue.isBlank() -> error = "Please add the venue name."
                    address.isBlank() -> error = "Please add the address."
                    finalCategory.isBlank() -> error = "Please type your category."
                    !isFree && price <= 0.0 -> error = "Please enter the price."
                    t == null -> error = "Please pick a date and time."
                    t < System.currentTimeMillis() -> error = "Pick a time in the future."
                    else -> onSubmit(
                        title.trim(), desc.trim(), finalCategory, t, venue.trim(), isFree,
                        organizer.trim().ifBlank { defaultOrganizer }, if (isFree) 0.0 else price, address.trim()
                    )
                }
            }, Modifier.fillMaxWidth()) { Text("Post event") }
        }
    }
}

@Composable
fun EventList(events: List<Event>, countOf: (Int) -> Int, distOf: (Event) -> String, onClick: (Event) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(events, key = { it.id }) { EventCard(it, countOf(it.id), distOf(it), onClick) }
    }
}

@Composable
fun EventCard(e: Event, going: Int, dist: String, onClick: (Event) -> Unit) {
    val (color, emoji) = categoryStyle(e.category)
    Card(
        Modifier.fillMaxWidth().clickable { onClick(e) },
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(color))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (e.hoursUntil() in 0.0..2.0) {
                    Text("STARTING SOON", style = MaterialTheme.typography.labelSmall, color = Orange, fontWeight = FontWeight.Bold)
                }
                Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(fmt(e.startTime), style = MaterialTheme.typography.bodyMedium)
                Text("${e.venue} · $dist · $going going", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("$emoji ${e.category}") })
                    AssistChip(onClick = {}, label = { Text(e.priceLabel()) })
                    if (e.status != "approved") {
                        AssistChip(onClick = {}, label = {
                            Text(if (e.status == "pending") "⏳ Pending approval" else "✖ Rejected")
                        })
                    }
                }
            }
        }
    }
}

@Composable
fun LogoSplash(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1500)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.gogather_logo),
            contentDescription = "GoGather",
            modifier = Modifier.size(200.dp)
        )
    }
}