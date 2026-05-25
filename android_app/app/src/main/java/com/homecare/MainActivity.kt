package com.homecare

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.homecare.data.local.AppDb
import com.homecare.data.remote.HomeCreate
import com.homecare.data.remote.HomeResponse
import com.homecare.data.remote.BookingResponse
import com.homecare.data.repo.Repo
import kotlinx.coroutines.launch

private val Bg = Color(0xFFFAF8F3)
private val Head = Color(0xFF3E6B5E)
private val Accent = Color(0xFFD4A373)

class App : Application()

class HomeVm(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(AppDb.get(app))
    var role by mutableStateOf("seeker")
    var token by mutableStateOf("")
    var homes by mutableStateOf(listOf<HomeResponse>())
    var pending by mutableStateOf(listOf<HomeResponse>())
    var enquiries by mutableStateOf(listOf<String>())
    var msg by mutableStateOf("")
    var bookings by mutableStateOf(listOf<BookingResponse>())
    suspend fun bootstrap() { repo.session()?.let { role = it.role; token = it.token } }
    suspend fun signup(n:String,e:String,p:String,r:String){ val a=repo.signup(n,e,p,r); role=a.role; token=a.token }
    suspend fun login(e:String,p:String){ val a=repo.login(e,p); role=a.role; token=a.token }
    suspend fun loadHomes(city:String?=null){ homes = repo.homes(city) }
    suspend fun addHome(n:String,c:String,a:String,d:String,pr:Double,cn:String,cp:String){ repo.createHome(HomeCreate(n,c,a,d,pr,cn,cp)); msg="Submitted for admin approval" }
    suspend fun loadPending(){ pending = repo.pending() }
    suspend fun approve(id:Int){ repo.approve(id); loadPending() }
    suspend fun addEnquiry(id:Int,m:String){ repo.createEnquiry(id,m); msg="Enquiry sent" }
    suspend fun loadEnquiries(){ enquiries = repo.enquiries().map { it.message } }
    suspend fun book(homeId:Int, notes:String){ repo.createBooking(homeId, notes); msg="Booking requested" }
    suspend fun loadBookings(){ bookings = repo.bookings() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AppNav() } }
}

@Composable fun AppNav(vm: HomeVm = viewModel()) {
    val nav = rememberNavController(); val sc = rememberCoroutineScope();
    LaunchedEffect(Unit){ vm.bootstrap() }
    NavHost(nav, startDestination = "search") {
        composable("search") { SearchScreen(vm, onProfile={nav.navigate("profile")}, onShortlist={nav.navigate("shortlist")}, onEnquiry={nav.navigate("enquiries")}) }
        composable("shortlist") { ShortlistScreen(vm) }
        composable("enquiries") { EnquiriesScreen(vm) }
        composable("profile") { ProfileScreen(vm, onLogin={nav.navigate("login")}) }
        composable("login") { LoginScreen{e,p-> sc.launch { vm.login(e,p); nav.navigate("search") }} }
        composable("signup") { SignupScreen{n,e,p,r-> sc.launch { vm.signup(n,e,p,r); nav.navigate("search") }} }
        composable("provider_dashboard") { ProviderDashboardScreen(nav) }
        composable("provider_availability") { ProviderAvailabilityScreen(vm) }
        composable("provider_enquiries") { ProviderEnquiriesScreen(vm) }
        composable("provider_profile") { ProviderProfileScreen(vm) }
        composable("admin_approval") { AdminApprovalScreen(vm) }
        composable("admin_provider_list") { SimpleScreen("Admin Providers List") }
        composable("admin_reports") { SimpleScreen("Admin Reports") }
        composable("admin_settings") { SimpleScreen("Platform Settings") }
    }
}

@Composable fun Shell(title:String, content:@Composable ColumnScope.()->Unit){ Column(Modifier.fillMaxSize().background(Bg)){ Box(Modifier.fillMaxWidth().background(Head).padding(16.dp)){ Text(title,color=Color.White,fontWeight=FontWeight.Bold)}; Column(Modifier.padding(16.dp), content=content) } }
@Composable fun SearchScreen(vm:HomeVm,onProfile:()->Unit,onShortlist:()->Unit,onEnquiry:()->Unit){ val sc=rememberCoroutineScope(); var city by remember{mutableStateOf("")}; LaunchedEffect(Unit){ sc.launch{ vm.loadHomes() } }; Shell("Search Care Homes") { OutlinedTextField(city,{city=it}, modifier=Modifier.fillMaxWidth(), label={Text("City")}); Spacer(Modifier.height(8.dp)); Button(onClick={ sc.launch{ vm.loadHomes(city) }}, modifier=Modifier.fillMaxWidth().height(48.dp)){Text("Search")}; Spacer(Modifier.height(8.dp)); LazyColumn(Modifier.weight(1f,false)){ items(vm.homes){ home-> Card(Modifier.fillMaxWidth().padding(vertical=6.dp)){ Column(Modifier.padding(12.dp)){ Text(home.name,fontWeight=FontWeight.Bold); Text(home.city); Text("$${home.price_per_month}"); Text("Contact: ${home.contact_name} • ${home.contact_phone}"); Row{ Button(onClick={sc.launch{vm.addEnquiry(home.id,"Interested in ${home.name}")}}, colors=ButtonDefaults.buttonColors(Accent)){ Text("Enquiry") }; Spacer(Modifier.width(8.dp)); Button(onClick={sc.launch{vm.book(home.id,"Need admission details")}}){ Text("Book") } } } } } }; Row{ TextButton(onClick=onShortlist){Text("Shortlist")}; TextButton(onClick=onEnquiry){Text("Enquiries")}; TextButton(onClick=onProfile){Text("Profile")}} } }
@Composable fun ShortlistScreen(vm:HomeVm){ Shell("Shortlist") { Text("Use heart/save interaction in next iteration.") } }
@Composable fun EnquiriesScreen(vm:HomeVm){ val sc=rememberCoroutineScope(); LaunchedEffect(Unit){ sc.launch{ vm.loadEnquiries() } }; Shell("Enquiries") { LazyColumn{ items(vm.enquiries){ Text("• $it", modifier=Modifier.padding(6.dp)) } } } }
@Composable fun ProfileScreen(vm:HomeVm,onLogin:()->Unit){ Shell("Public Profile") { Text("Role: ${vm.role}"); Button(onClick=onLogin, modifier=Modifier.fillMaxWidth().height(48.dp)){Text("Login / Signup")}; if(vm.role=="provider"){ TextButton({}){Text("Provider Screens")}} if(vm.role=="admin"){ TextButton({}){Text("Admin Screens")}} } }
@Composable fun LoginScreen(onLogin:(String,String)->Unit){ var e by remember{mutableStateOf("")}; var p by remember{mutableStateOf("")}; Shell("Login") { OutlinedTextField(e,{e=it}, label={Text("Email")}, modifier=Modifier.fillMaxWidth()); OutlinedTextField(p,{p=it}, label={Text("Password")}, modifier=Modifier.fillMaxWidth()); Button({onLogin(e,p)}, modifier=Modifier.fillMaxWidth().height(48.dp)){Text("Login")}} }
@Composable fun SignupScreen(onSignup:(String,String,String,String)->Unit){ var n by remember{mutableStateOf("")}; var e by remember{mutableStateOf("")}; var p by remember{mutableStateOf("")}; var r by remember{mutableStateOf("seeker")}; Shell("Signup") { OutlinedTextField(n,{n=it}, label={Text("Name")}, modifier=Modifier.fillMaxWidth()); OutlinedTextField(e,{e=it}, label={Text("Email")}, modifier=Modifier.fillMaxWidth()); OutlinedTextField(p,{p=it}, label={Text("Password")}, modifier=Modifier.fillMaxWidth()); OutlinedTextField(r,{r=it}, label={Text("Role seeker/provider/admin")}, modifier=Modifier.fillMaxWidth()); Button({onSignup(n,e,p,r)}, modifier=Modifier.fillMaxWidth().height(48.dp)){Text("Create account")}} }
@Composable fun ProviderDashboardScreen(nav: NavHostController){ Shell("Provider Dashboard") { listOf("Availability Manager" to "provider_availability", "Enquiries" to "provider_enquiries", "Profile" to "provider_profile").forEach{ (t,r)-> Card(Modifier.fillMaxWidth().padding(vertical=6.dp).clickable{nav.navigate(r)}){ Text(t, Modifier.padding(16.dp)) } } } }
@Composable fun ProviderAvailabilityScreen(vm:HomeVm){ val sc=rememberCoroutineScope(); var n by remember{mutableStateOf("")}; var c by remember{mutableStateOf("")}; var a by remember{mutableStateOf("")}; var d by remember{mutableStateOf("")}; var p by remember{mutableStateOf("1200")}; var cn by remember{mutableStateOf("")}; var cp by remember{mutableStateOf("")}; Shell("Availability Manager") { OutlinedTextField(n,{n=it},label={Text("Home Name")}); OutlinedTextField(c,{c=it},label={Text("City")}); OutlinedTextField(a,{a=it},label={Text("Address")}); OutlinedTextField(d,{d=it},label={Text("Description")}); OutlinedTextField(p,{p=it},label={Text("Price")}); OutlinedTextField(cn,{cn=it},label={Text("Contact Name")}); OutlinedTextField(cp,{cp=it},label={Text("Contact Phone")}); Button({sc.launch{vm.addHome(n,c,a,d,p.toDoubleOrNull()?:0.0,cn,cp)}}, modifier=Modifier.height(48.dp)){Text("Submit Home")}; Text(vm.msg)} }
@Composable fun ProviderEnquiriesScreen(vm:HomeVm){ EnquiriesScreen(vm) }
@Composable fun ProviderProfileScreen(vm:HomeVm){ Shell("Provider Profile") { Text("Provider tools and profile") } }
@Composable fun AdminApprovalScreen(vm:HomeVm){ val sc=rememberCoroutineScope(); LaunchedEffect(Unit){ sc.launch{vm.loadPending()} }; Shell("Admin Approval") { LazyColumn{ items(vm.pending){ Card(Modifier.fillMaxWidth().padding(vertical=6.dp)){ Row(Modifier.padding(12.dp), horizontalArrangement=Arrangement.SpaceBetween){ Column(Modifier.weight(1f)){ Text(it.name, fontWeight=FontWeight.Bold); Text(it.city)}; Button({sc.launch{vm.approve(it.id)}}, modifier=Modifier.height(48.dp)){Text("Approve")}}}} } } }
@Composable fun SimpleScreen(title:String){ Shell(title){ Text(title) } }
