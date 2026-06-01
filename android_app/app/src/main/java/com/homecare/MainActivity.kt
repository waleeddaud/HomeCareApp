package com.homecare

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.homecare.data.local.AppDb
import com.homecare.data.remote.BookingResponse
import com.homecare.data.remote.EnquiryResponse
import com.homecare.data.remote.HomeCreate
import com.homecare.data.remote.HomeResponse
import com.homecare.data.remote.MeResponse
import com.homecare.data.remote.StatsResponse
import com.homecare.data.remote.UserResponse
import com.homecare.data.repo.Repo
import kotlinx.coroutines.launch

private val PrimaryDark = Color(0xFF3E6B5E)
private val Primary = Color(0xFF5F8D7E)
private val Accent = Color(0xFFD4A373)
private val Success = Color(0xFF4CAF50)
private val Bg = Color(0xFFFAF8F3)
private val Ink = Color(0xFF26352F)
private val Muted = Color(0xFF6C7A73)
private val Border = Color(0xFFE7E0D3)

data class NavTab(val icon: String, val label: String, val route: String)

class App : Application()

class HomeVm(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(AppDb.get(app))

    var role by mutableStateOf("old_person")
    var token by mutableStateOf("")
    var profile by mutableStateOf<MeResponse?>(null)
    var homes by mutableStateOf(listOf<HomeResponse>())
    var providerHomes by mutableStateOf(listOf<HomeResponse>())
    var pending by mutableStateOf(listOf<HomeResponse>())
    var enquiries by mutableStateOf(listOf<EnquiryResponse>())
    var bookings by mutableStateOf(listOf<BookingResponse>())
    var providers by mutableStateOf(listOf<UserResponse>())
    var stats by mutableStateOf(StatsResponse(0, 0, 0, 0))
    var message by mutableStateOf("")
    var loading by mutableStateOf(false)
    val shortlist = mutableStateListOf<Int>()

    suspend fun bootstrap() {
        repo.session()?.let {
            role = it.role
            token = it.token
            try {
                profile = repo.profile()
            } catch (_: Exception) {
                profile = null
            }
        }
        loadHomes()
    }

    fun selectRole(nextRole: String) {
        role = nextRole
    }

    suspend fun signup(name: String, email: String, password: String, nextRole: String) = runSafely {
        val auth = repo.signup(name, email, password, nextRole)
        role = auth.role
        token = auth.token
        profile = repo.profile()
    }

    suspend fun login(email: String, password: String) = runSafely {
        val auth = repo.login(email, password)
        role = auth.role
        token = auth.token
        profile = repo.profile()
    }

    suspend fun logout() = runSafely {
        repo.logout()
        token = ""
        role = "old_person"
        profile = null
        homes = emptyList()
        providerHomes = emptyList()
        pending = emptyList()
        enquiries = emptyList()
        bookings = emptyList()
        providers = emptyList()
    }

    suspend fun loadHomes(city: String? = null) = runSafely {
        homes = repo.homes(city?.trim()?.takeIf { it.isNotEmpty() })
    }

    suspend fun loadProviderHomes() = runSafely {
        providerHomes = repo.providerHomes()
    }

    suspend fun loadPending() = runSafely {
        pending = repo.pending()
    }

    suspend fun loadStats() = runSafely {
        stats = repo.stats()
    }

    suspend fun loadProviders() = runSafely {
        providers = repo.providers()
    }

    suspend fun loadEnquiries() = runSafely {
        enquiries = repo.enquiries()
    }

    suspend fun loadBookings() = runSafely {
        bookings = repo.bookings()
    }

    suspend fun addHome(req: HomeCreate) = runSafely {
        if (!isLoggedInAs("provider")) {
            message = "Register or login as a provider to submit a listing"
            return@runSafely
        }
        repo.createHome(req)
        message = "Listing submitted for admin approval"
        loadProviderHomes()
    }

    suspend fun approve(id: Int, approved: Boolean) = runSafely {
        repo.approve(id, approved)
        loadPending()
        loadStats()
    }

    suspend fun sendEnquiry(home: HomeResponse) = runSafely {
        if (!isLoggedInAs("old_person")) {
            message = "Register or login as an old person to send enquiries"
            return@runSafely
        }
        repo.createEnquiry(home.id, "I would like to arrange a viewing for ${home.name}.")
        message = "Enquiry sent to ${home.name}"
        loadEnquiries()
    }

    suspend fun requestBooking(home: HomeResponse) = runSafely {
        if (!isLoggedInAs("old_person")) {
            message = "Register or login as an old person to request care"
            return@runSafely
        }
        repo.createBooking(home.id, "Need admission details and availability.")
        message = "Booking requested"
        loadBookings()
    }

    fun toggleShortlist(id: Int) {
        if (shortlist.contains(id)) shortlist.remove(id) else shortlist.add(id)
    }

    private suspend fun runSafely(block: suspend () -> Unit) {
        loading = true
        message = ""
        try {
            block()
        } catch (ex: Exception) {
            message = ex.message ?: "Something went wrong"
        } finally {
            loading = false
        }
    }

    fun isLoggedInAs(expectedRole: String): Boolean {
        return token.isNotBlank() && profile?.role == expectedRole
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(color = Bg) {
                    AppNav()
                }
            }
        }
    }
}

@Composable
fun AppNav(vm: HomeVm = viewModel()) {
    val nav = rememberNavController()
    LaunchedEffect(Unit) { vm.bootstrap() }

    NavHost(nav, startDestination = "search") {
        composable("search") { SearchScreen(vm, nav) }
        composable("shortlist") { ShortlistScreen(vm, nav) }
        composable("enquiries") { PublicEnquiriesScreen(vm, nav) }
        composable("profile") { ProfileScreen(vm, nav) }
        composable("login") { LoginScreen(vm, nav) }
        composable("provider_dashboard") { ProviderDashboardScreen(vm, nav) }
        composable("provider_availability") { ProviderAvailabilityScreen(vm, nav) }
        composable("provider_enquiries") { ProviderEnquiriesScreen(vm, nav) }
        composable("provider_profile") { ProviderProfileScreen(vm, nav) }
        composable("admin_approval") { AdminApprovalScreen(vm, nav) }
        composable("admin_provider_list") { AdminProvidersScreen(vm, nav) }
        composable("admin_reports") { AdminReportsScreen(vm, nav) }
        composable("admin_settings") { AdminSettingsScreen(vm, nav) }
    }
}

@Composable
fun AppShell(
    title: String,
    role: String,
    nav: NavHostController,
    vm: HomeVm,
    showRoleSwitcher: Boolean = true,
    bottomItems: List<NavTab>,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        containerColor = Bg,
        bottomBar = { BottomNav(nav, bottomItems) }
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .background(Bg)
        ) {
            Header(title)
            if (showRoleSwitcher) RoleSwitcher(role, nav, vm)
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                content = content
            )
        }
    }
}

@Composable
fun Header(title: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .background(Bg)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("<", color = PrimaryDark, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            title,
            color = Ink,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun RoleSwitcher(role: String, nav: NavHostController, vm: HomeVm) {
    Column(Modifier.fillMaxWidth().height(85.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Switch User Type", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoleChip("Old Person", role == "old_person") {
                vm.selectRole("old_person")
                nav.navigate("search") { launchSingleTop = true }
            }
            RoleChip("Provider", role == "provider") {
                vm.selectRole("provider")
                if (vm.token.isNotBlank() && vm.profile?.role == "provider") {
                    nav.navigate("provider_dashboard") { launchSingleTop = true }
                } else {
                    nav.navigate("login") { launchSingleTop = true }
                }
            }
            RoleChip("Admin", role == "admin") {
                vm.selectRole("admin")
                if (vm.token.isNotBlank() && vm.profile?.role == "admin") {
                    nav.navigate("admin_approval") { launchSingleTop = true }
                } else {
                    nav.navigate("login") { launchSingleTop = true }
                }
            }
        }
    }
}

@Composable
fun RoleChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) PrimaryDark else Color.White,
            contentColor = if (selected) Color.White else Ink
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Text(text, fontSize = 13.sp)
    }
}

@Composable
fun SearchFilterPanel(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: String,
    onFilterChange: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search by location, name, or care type...") },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            singleLine = true,
            shape = RoundedCornerShape(8.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("All Homes", "Available", "Limited Availability").forEach {
                FilterChip(
                    selected = filter == it,
                    onClick = { onFilterChange(it) },
                    label = { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.height(43.dp)
                )
            }
        }
    }
}

@Composable
fun SearchScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All Homes") }
    val visibleHomes = vm.homes.filter {
        val matchesFilter = filter == "All Homes" || it.availability_status == filter
        val text = "${it.name} ${it.city} ${it.care_type}".lowercase()
        val matchesQuery = query.isBlank() || text.contains(query.lowercase())
        matchesFilter && matchesQuery
    }

    AppShell("Search Care Homes", vm.role, nav, vm, bottomItems = publicTabs) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SearchFilterPanel(query, { query = it }, filter, { filter = it })
            }
            item { ListHeader("${visibleHomes.size} homes found", "More Filters") }
            items(visibleHomes) { home ->
                HomeCard(
                    home = home,
                    saved = vm.shortlist.contains(home.id),
                    onSave = { vm.toggleShortlist(home.id) },
                    onEnquire = { scope.launch { vm.sendEnquiry(home) } },
                    onBook = { scope.launch { vm.requestBooking(home) } }
                )
            }
            if (visibleHomes.isEmpty()) {
                item {
                    EmptyState(
                        "No approved homes yet",
                        "Approved provider listings will appear here after admin review."
                    )
                }
            }
            item { StatusMessage(vm) }
        }
    }
}

@Composable
fun ShortlistScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val items = vm.homes.filter { vm.shortlist.contains(it.id) }
    AppShell("My Shortlist", vm.role, nav, vm, bottomItems = publicTabs) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { ListHeader("My Shortlist", "${items.size} homes saved") }
            if (items.isEmpty()) {
                item { EmptyState("No homes saved yet", "Save homes from search to compare them here.") }
            } else {
                items(items) { home ->
                    HomeCard(
                        home = home,
                        saved = true,
                        onSave = { vm.toggleShortlist(home.id) },
                        onEnquire = { scope.launch { vm.sendEnquiry(home) } },
                        onBook = { scope.launch { vm.requestBooking(home) } }
                    )
                }
            }
        }
    }
}

@Composable
fun PublicEnquiriesScreen(vm: HomeVm, nav: NavHostController) {
    LaunchedEffect(vm.token) { if (vm.token.isNotBlank()) vm.loadEnquiries() }
    AppShell("My Enquiries", vm.role, nav, vm, bottomItems = publicTabs) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ListHeader("My Enquiries", "${vm.enquiries.size} active enquiries") }
            if (vm.enquiries.isEmpty()) {
                item { EmptyState("No enquiries yet", "Send an enquiry from a care home card.") }
            } else {
                items(vm.enquiries) { enquiry -> EnquiryCard(enquiry, "Pending") }
            }
            item { StatusMessage(vm) }
        }
    }
}

@Composable
fun ProfileScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    AppShell("My Profile", vm.role, nav, vm, bottomItems = publicTabs) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                ProfileHero(vm.profile?.name ?: "Guest", if (vm.isLoggedInAs("old_person")) "Member since 2026" else "Login or register to manage care requests")
                PrimaryButton(if (vm.token.isBlank()) "Login / Register" else "Edit Profile") {
                    if (vm.token.isBlank()) nav.navigate("login")
                }
            }
            item {
                InfoCard("Contact Information") {
                    Text(vm.profile?.email ?: "No account signed in", color = Ink)
                    Text("Role: ${roleLabel(vm.profile?.role ?: vm.role)}", color = Muted)
                    Text("Care requests and enquiries are tied to your account.", color = Muted)
                }
            }
            item { MenuRow("Notifications", "3") }
            item { MenuRow("Settings", "") }
            item { MenuRow("Help & Support", "") }
            item {
                OutlinedButton(
                    onClick = { scope.launch { vm.logout(); nav.navigate("search") } },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Log Out", color = PrimaryDark) }
            }
            item { Text("Care Home Marketplace v1.0.0", color = Muted, modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
fun LoginScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(vm.role != "admin") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(if (vm.role == "admin") "admin@homecare.test" else "") }
    var password by remember { mutableStateOf(if (vm.role == "admin") "password" else "") }
    var role by remember { mutableStateOf(if (vm.role in listOf("provider", "old_person")) vm.role else "old_person") }

    AppShell("Login", vm.role, nav, vm, showRoleSwitcher = false, bottomItems = emptyList()) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                HeaderCard(
                    title = if (isRegister) "Create your account" else "Welcome back",
                    subtitle = if (isRegister) "Register as an old person or provider" else "Use your account credentials to continue"
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RoleChip("Login", !isRegister) { isRegister = false }
                    RoleChip("Register", isRegister) { isRegister = true }
                }
            }
            if (isRegister) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        RoleChip("Old Person", role == "old_person") { role = "old_person"; vm.selectRole("old_person") }
                        RoleChip("Provider", role == "provider") { role = "provider"; vm.selectRole("provider") }
                    }
                }
                item { OutlinedTextField(name, { name = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth()) }
            }
            item {
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
            }
            item {
            OutlinedTextField(
                password,
                { password = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            }
            item {
                PrimaryButton(if (isRegister) "Create account" else "Login") {
                    scope.launch {
                        if (isRegister) vm.signup(name, email, password, role) else vm.login(email, password)
                        if (vm.token.isNotBlank() && vm.message.isBlank()) {
                            nav.navigate(destinationForRole(vm.profile?.role ?: vm.role)) { launchSingleTop = true }
                        }
                    }
                }
            }
            if (!isRegister) {
                item {
                    Text(
                        "Admin account is seeded: admin@homecare.test / password",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
            item { StatusMessage(vm) }
        }
    }
}

@Composable
fun ProviderDashboardScreen(vm: HomeVm, nav: NavHostController) {
    LaunchedEffect(vm.token) {
        if (vm.isLoggedInAs("provider")) {
            vm.loadProviderHomes()
            vm.loadEnquiries()
        }
    }
    AppShell("Dashboard", vm.role, nav, vm, bottomItems = providerTabs) {
        if (!vm.isLoggedInAs("provider")) {
            LoginRequiredCard("Provider account required", "Register or login as a provider to manage listings.") { nav.navigate("login") }
            return@AppShell
        }
        val approved = vm.providerHomes.count { it.is_approved }
        val pending = vm.providerHomes.count { !it.is_approved && !it.is_rejected }
        val totalRooms = vm.providerHomes.sumOf { it.total_rooms }
        val availableRooms = vm.providerHomes.sumOf { it.rooms_available }
        val occupancy = if (totalRooms == 0) 0 else ((totalRooms - availableRooms) * 100 / totalRooms)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Text("Welcome back!", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Here's what's happening with your listings", color = Muted)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("$occupancy%", "Occupancy Rate", "$availableRooms/$totalRooms rooms open", Modifier.weight(1f))
                    StatCard(vm.enquiries.size.toString(), "Enquiries", "From approved homes", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(approved.toString(), "Approved", "Visible publicly", Modifier.weight(1f))
                    StatCard(pending.toString(), "Pending", "Awaiting admin", Modifier.weight(1f))
                }
            }
            item { SectionTitle("Quick Actions") }
            item { ActionCard("Update Room Availability") { nav.navigate("provider_availability") } }
            item { ActionCard("Respond to Enquiries (${vm.enquiries.size})") { nav.navigate("provider_enquiries") } }
            item { SectionTitle("My Listings") }
            if (vm.providerHomes.isEmpty()) {
                item { EmptyState("No listings yet", "Submit your first care home for admin approval.") }
            } else {
                items(vm.providerHomes) { ProviderListingCard(it) }
            }
        }
    }
}

@Composable
fun ProviderAvailabilityScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var rooms by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var careType by remember { mutableStateOf("") }
    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    LaunchedEffect(vm.token) {
        if (vm.isLoggedInAs("provider")) vm.loadProviderHomes()
    }

    AppShell("Manage Availability", vm.role, nav, vm, bottomItems = providerTabs) {
        if (!vm.isLoggedInAs("provider")) {
            LoginRequiredCard("Provider account required", "Register or login as a provider to submit homes.") { nav.navigate("login") }
            return@AppShell
        }
        val availableRooms = vm.providerHomes.sumOf { it.rooms_available }
        val occupiedRooms = vm.providerHomes.sumOf { (it.total_rooms - it.rooms_available).coerceAtLeast(0) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(availableRooms.toString(), "Available Rooms", "", Modifier.weight(1f))
                    StatCard(occupiedRooms.toString(), "Occupied Rooms", "", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Available", "Occupied").forEach { FilterChip(selected = it == "All", onClick = {}, label = { Text(it) }) }
                }
            }
            item { SectionTitle("Add New Room / Listing") }
            item { OutlinedTextField(name, { name = it }, label = { Text("Home Name") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(city, { city = it }, label = { Text("City") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(contactName, { contactName = it }, label = { Text("Contact Name") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(contactPhone, { contactPhone = it }, label = { Text("Contact Phone") }, modifier = Modifier.fillMaxWidth()) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(price, { price = it }, label = { Text("GBP/week") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(rooms, { rooms = it }, label = { Text("Available") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(total, { total = it }, label = { Text("Total") }, modifier = Modifier.weight(1f))
                }
            }
            item { OutlinedTextField(careType, { careType = it }, label = { Text("Care Type") }, modifier = Modifier.fillMaxWidth()) }
            item {
                PrimaryButton("Submit Home") {
                    scope.launch {
                        vm.addHome(
                            HomeCreate(
                                name = name,
                                city = city,
                                address = address,
                                description = description,
                                price_per_month = price.toDoubleOrNull() ?: 0.0,
                                contact_name = contactName,
                                contact_phone = contactPhone,
                                availability_status = if ((rooms.toIntOrNull() ?: 0) > 3) "Available" else "Limited Availability",
                                rooms_available = rooms.toIntOrNull() ?: 0,
                                total_rooms = total.toIntOrNull() ?: 0,
                                care_type = careType.ifBlank { "Residential Care" }
                            )
                        )
                    }
                }
            }
            item { StatusMessage(vm) }
        }
    }
}

@Composable
fun ProviderEnquiriesScreen(vm: HomeVm, nav: NavHostController) {
    LaunchedEffect(vm.token) { if (vm.isLoggedInAs("provider")) vm.loadEnquiries() }
    AppShell("Enquiries", vm.role, nav, vm, bottomItems = providerTabs) {
        if (!vm.isLoggedInAs("provider")) {
            LoginRequiredCard("Provider account required", "Register or login as a provider to view enquiries.") { nav.navigate("login") }
            return@AppShell
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ListHeader("My Enquiries", "${vm.enquiries.size} active enquiries") }
            items(vm.enquiries) { EnquiryCard(it, "Replied") }
        }
    }
}

@Composable
fun ProviderProfileScreen(vm: HomeVm, nav: NavHostController) {
    AppShell("Provider Profile", vm.role, nav, vm, bottomItems = providerTabs) {
        if (!vm.isLoggedInAs("provider")) {
            LoginRequiredCard("Provider account required", "Register or login as a provider to view your profile.") { nav.navigate("login") }
            return@AppShell
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ProfileHero(vm.profile?.name ?: "Provider", "Member since 2026") }
            item {
                InfoCard("Contact Information") {
                    Text(vm.profile?.email ?: "", color = Ink)
                    Text("Listings: ${vm.providerHomes.size}", color = Muted)
                    Text("Role: Provider", color = Muted)
                }
            }
            item { MenuRow("Notifications", "3") }
            item { MenuRow("Settings", "") }
            item { MenuRow("Help & Support", "") }
        }
    }
}

@Composable
fun AdminApprovalScreen(vm: HomeVm, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(vm.token) {
        if (vm.isLoggedInAs("admin")) {
            vm.loadPending()
            vm.loadStats()
        }
    }
    AppShell("Approvals", vm.role, nav, vm, bottomItems = adminTabs) {
        if (!vm.isLoggedInAs("admin")) {
            LoginRequiredCard("Admin account required", "Login with the seeded admin account to approve provider listings.") { nav.navigate("login") }
            return@AppShell
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ListHeader("Pending Approvals", "${vm.pending.size} items awaiting review") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(vm.stats.pending.toString(), "Pending", "", Modifier.weight(1f))
                    StatCard(vm.stats.approved.toString(), "Approved", "", Modifier.weight(1f))
                    StatCard(vm.stats.rejected.toString(), "Rejected", "", Modifier.weight(1f))
                }
            }
            if (vm.pending.isEmpty()) {
                item { EmptyState("No pending approvals", "New provider listings will appear here.") }
            } else {
                items(vm.pending) { home ->
                    ApprovalCard(
                        home,
                        onApprove = { scope.launch { vm.approve(home.id, true) } },
                        onReject = { scope.launch { vm.approve(home.id, false) } }
                    )
                }
            }
        }
    }
}

@Composable
fun AdminProvidersScreen(vm: HomeVm, nav: NavHostController) {
    LaunchedEffect(vm.token) { if (vm.isLoggedInAs("admin")) vm.loadProviders() }
    AppShell("Providers", vm.role, nav, vm, bottomItems = adminTabs) {
        if (!vm.isLoggedInAs("admin")) {
            LoginRequiredCard("Admin account required", "Login as admin to manage providers.") { nav.navigate("login") }
            return@AppShell
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ListHeader("Providers Management", "${vm.providers.size} registered providers") }
            if (vm.providers.isEmpty()) {
                item { EmptyState("No providers yet", "Providers appear here after registration.") }
            } else {
                items(vm.providers) { provider ->
                    InfoCard(provider.name) {
                        Text(provider.email, color = Ink)
                        Text("Role: Provider", color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminReportsScreen(vm: HomeVm, nav: NavHostController) {
    LaunchedEffect(vm.token) { if (vm.isLoggedInAs("admin")) vm.loadStats() }
    AppShell("Reports", vm.role, nav, vm, bottomItems = adminTabs) {
        if (!vm.isLoggedInAs("admin")) {
            LoginRequiredCard("Admin account required", "Login as admin to view reports.") { nav.navigate("login") }
            return@AppShell
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            InfoCard("Reports & Analytics") {
                Text("Approved homes: ${vm.stats.approved}", color = Ink)
                Text("Pending approvals: ${vm.stats.pending}", color = Ink)
                Text("Platform enquiries: ${vm.stats.enquiries}", color = Ink)
            }
        }
    }
}

@Composable
fun AdminSettingsScreen(vm: HomeVm, nav: NavHostController) {
    AppShell("Settings", vm.role, nav, vm, bottomItems = adminTabs) {
        if (!vm.isLoggedInAs("admin")) {
            LoginRequiredCard("Admin account required", "Login as admin to configure settings.") { nav.navigate("login") }
            return@AppShell
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState("Platform Settings", "Configure system settings and preferences")
        }
    }
}

@Composable
fun HomeCard(home: HomeResponse, saved: Boolean, onSave: () -> Unit, onEnquire: () -> Unit, onBook: () -> Unit) {
    val imageColors = when (home.id % 3) {
        0 -> listOf(Color(0xFF7EA58F), Color(0xFFE4C7A4))
        1 -> listOf(Color(0xFF5F8D7E), Color(0xFFB6C7B0))
        else -> listOf(Color(0xFF9EAD8D), Color(0xFFD4A373))
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(192.dp)
                    .background(Brush.horizontalGradient(imageColors))
            ) {
                Text(
                    home.name,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
                )
                Badge(home.availability_status, Modifier.align(Alignment.TopEnd).padding(10.dp))
            }
            Column(Modifier.padding(16.dp).height(277.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(home.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(home.city, color = Muted, fontSize = 14.sp)
                Text(home.description, color = Ink, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("${home.rooms_available} of ${home.total_rooms} rooms", color = Muted, fontSize = 14.sp)
                    Text(home.care_type, color = Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("£${home.price_per_month.toInt()} /week", color = PrimaryDark, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onEnquire,
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(PrimaryDark),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Enquire Now") }
                    Button(
                        onClick = onSave,
                        modifier = Modifier.size(48.dp),
                        colors = ButtonDefaults.buttonColors(if (saved) Accent else Color(0xFFF1ECE2)),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text(if (saved) "✓" else "♡", color = Ink, fontSize = 18.sp) }
                }
                TextButton(onClick = onBook, modifier = Modifier.fillMaxWidth().height(36.dp)) {
                    Text("Request care placement", color = PrimaryDark, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun ApprovalCard(home: HomeResponse, onApprove: () -> Unit, onReject: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(Color.White),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(home.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Badge("New Listing")
            }
            Text(home.contact_name, color = Muted)
            Text(home.city, color = Muted)
            Text("Submitted 15 Feb 2026", color = Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onApprove, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(Success)) { Text("Approve") }
                OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) { Text("Reject", color = PrimaryDark) }
            }
            TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("View Details", color = PrimaryDark) }
        }
    }
}

@Composable
fun EnquiryCard(enquiry: EnquiryResponse, status: String) {
    InfoCard("Care Home #${enquiry.home_id}") {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("15 Feb 2026", color = Muted)
            Badge(status)
        }
        Text("Your message:", color = Muted, fontWeight = FontWeight.Bold)
        Text(enquiry.message, color = Ink)
        if (status == "Replied") {
            Text("Response:", color = Muted, fontWeight = FontWeight.Bold)
            Text("Thank you for your enquiry. We would be delighted to discuss next steps.", color = Ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) { Text("View Details", color = PrimaryDark) }
            Button(onClick = {}, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(PrimaryDark)) { Text("Contact") }
        }
    }
}

@Composable
fun ProfileHero(name: String, subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(Primary), contentAlignment = Alignment.Center) {
            Text(name.take(1), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(name, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted)
    }
}

@Composable
fun InfoCard(title: String, body: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            body()
        }
    }
}

@Composable
fun HeaderCard(title: String, subtitle: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted)
        }
    }
}

@Composable
fun LoginRequiredCard(title: String, subtitle: String, onLogin: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        EmptyState(title, subtitle)
        Button(
            onClick = onLogin,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(PrimaryDark),
            shape = RoundedCornerShape(8.dp)
        ) { Text("Login / Register") }
    }
}

@Composable
fun ProviderListingCard(home: HomeResponse) {
    InfoCard(home.name) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(home.city, color = Muted)
            Badge(
                when {
                    home.is_approved -> "Approved"
                    home.is_rejected -> "Rejected"
                    else -> "Pending"
                }
            )
        }
        Text("${home.rooms_available} of ${home.total_rooms} rooms available", color = Ink)
        Text(home.care_type, color = Muted)
        Text("GBP ${home.price_per_month.toInt()} /week", color = PrimaryDark, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun StatCard(value: String, label: String, detail: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, color = PrimaryDark, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Ink, fontWeight = FontWeight.Bold)
            if (detail.isNotBlank()) Text(detail, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
fun ActionCard(title: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(Color.White),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(title, color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(18.dp))
    }
}

@Composable
fun ActivityRow(title: String, time: String) {
    InfoCard(title) { Text(time, color = Muted) }
}

@Composable
fun MenuRow(title: String, trailing: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Color.White), shape = RoundedCornerShape(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = Ink, fontWeight = FontWeight.Bold)
            Text(trailing.ifBlank { ">" }, color = PrimaryDark)
        }
    }
}

@Composable
fun ListHeader(left: String, right: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(left, color = Ink, fontWeight = FontWeight.Bold)
        Text(right, color = PrimaryDark, fontSize = 13.sp)
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    val color = when {
        text.contains("Limited", ignoreCase = true) -> Accent
        text.contains("Pending", ignoreCase = true) -> Accent
        text.contains("New", ignoreCase = true) -> Accent
        text.contains("Rejected", ignoreCase = true) -> Color(0xFFD95D5D)
        else -> Success
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(color).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EmptyState(title: String, subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
        Text(title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(PrimaryDark),
        shape = RoundedCornerShape(8.dp)
    ) { Text(text) }
}

@Composable
fun StatusMessage(vm: HomeVm) {
    if (vm.loading) Text("Loading...", color = Muted, modifier = Modifier.padding(8.dp))
    if (vm.message.isNotBlank()) Text(vm.message, color = PrimaryDark, modifier = Modifier.padding(8.dp))
}

fun destinationForRole(role: String): String {
    return when (role) {
        "provider" -> "provider_dashboard"
        "admin" -> "admin_approval"
        else -> "search"
    }
}

fun roleLabel(role: String): String {
    return when (role) {
        "provider" -> "Provider"
        "admin" -> "Admin"
        else -> "Old Person"
    }
}

@Composable
fun BottomNav(nav: NavHostController, items: List<NavTab>) {
    if (items.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(Color.White)
            .border(1.dp, Border),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            Column(
                Modifier
                    .weight(1f)
                    .height(68.dp)
                    .clickable { nav.navigate(item.route) { launchSingleTop = true } }
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(item.icon, color = PrimaryDark, fontSize = 24.sp, lineHeight = 30.sp)
                Text(item.label, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val publicTabs = listOf(
    NavTab("🔍", "Search", "search"),
    NavTab("♡", "Shortlist", "shortlist"),
    NavTab("💬", "Enquiries", "enquiries"),
    NavTab("👤", "Profile", "profile")
)

private val providerTabs = listOf(
    NavTab("📊", "Dashboard", "provider_dashboard"),
    NavTab("🏠", "Availability", "provider_availability"),
    NavTab("💬", "Enquiries", "provider_enquiries"),
    NavTab("👤", "Profile", "provider_profile")
)

private val adminTabs = listOf(
    NavTab("✓", "Approvals", "admin_approval"),
    NavTab("🏢", "Providers", "admin_provider_list"),
    NavTab("📈", "Reports", "admin_reports"),
    NavTab("⚙", "Settings", "admin_settings")
)
