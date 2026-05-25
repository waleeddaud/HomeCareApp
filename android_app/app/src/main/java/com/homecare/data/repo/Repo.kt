package com.homecare.data.repo

import com.homecare.data.local.*
import com.homecare.data.remote.*

class Repo(private val db: AppDb) {
    private val api = ApiClient.api
    suspend fun signup(name: String, email: String, password: String, role: String): AuthResponse {
        val auth = api.signup(SignupRequest(name, email, password, role))
        db.sessionDao().save(SessionEntity(token = auth.token, role = auth.role, userId = auth.user_id))
        return auth
    }
    suspend fun login(email: String, password: String): AuthResponse {
        val auth = api.login(LoginRequest(email, password))
        db.sessionDao().save(SessionEntity(token = auth.token, role = auth.role, userId = auth.user_id))
        return auth
    }
    suspend fun homes(city: String?): List<HomeResponse> {
        return try {
            val remote = api.homes(city)
            db.homeDao().clear()
            db.homeDao().saveAll(remote.map { HomeCacheEntity(it.id, it.owner_id, it.name, it.city, it.address, it.description, it.price_per_month, it.contact_name, it.contact_phone, it.is_approved) })
            remote
        } catch (_: Exception) {
            db.homeDao().all().map { HomeResponse(it.id, it.ownerId, it.name, it.city, it.address, it.description, it.pricePerMonth, it.contactName, it.contactPhone, it.approved) }
        }
    }
    suspend fun session() = db.sessionDao().get()
    suspend fun createHome(req: HomeCreate) { api.createHome("Bearer ${session()?.token ?: ""}", req) }
    suspend fun createBooking(homeId:Int, notes:String){ api.createBooking("Bearer ${session()?.token ?: ""}", BookingRequest(homeId, notes)) }
    suspend fun bookings() = api.bookings("Bearer ${session()?.token ?: ""}")
    suspend fun pending() = api.pending("Bearer ${session()?.token ?: ""}")
    suspend fun approve(id: Int) { api.approve("Bearer ${session()?.token ?: ""}", id, ApproveRequest(true)) }
    suspend fun createEnquiry(homeId: Int, message: String) { api.createEnquiry("Bearer ${session()?.token ?: ""}", EnquiryRequest(homeId, message)) }
    suspend fun enquiries() = api.enquiries("Bearer ${session()?.token ?: ""}")
}
