package com.homecare.data.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class SignupRequest(val name: String, val email: String, val password: String, val role: String)
data class LoginRequest(val email: String, val password: String)
data class AuthResponse(val token: String, val user_id: Int, val role: String)
data class HomeCreate(val name: String, val city: String, val address: String, val description: String, val price_per_month: Double, val contact_name: String, val contact_phone: String)
data class HomeResponse(val id: Int, val owner_id: Int, val name: String, val city: String, val address: String, val description: String, val price_per_month: Double, val contact_name: String, val contact_phone: String, val is_approved: Boolean)
data class ApproveRequest(val is_approved: Boolean)

data class EnquiryRequest(val home_id: Int, val message: String)
data class EnquiryResponse(val id: Int, val user_id: Int, val home_id: Int, val message: String)

interface Api {
    @POST("auth/signup") suspend fun signup(@Body req: SignupRequest): AuthResponse
    @POST("auth/login") suspend fun login(@Body req: LoginRequest): AuthResponse
    @GET("homes") suspend fun homes(@Query("city") city: String? = null): List<HomeResponse>
    @POST("homes") suspend fun createHome(@Header("Authorization") token: String, @Body req: HomeCreate): HomeResponse
    @GET("admin/homes/pending") suspend fun pending(@Header("Authorization") token: String): List<HomeResponse>
    @PATCH("admin/homes/{id}") suspend fun approve(@Header("Authorization") token: String, @Path("id") id: Int, @Body body: ApproveRequest): HomeResponse
    @POST("enquiries") suspend fun createEnquiry(@Header("Authorization") token: String, @Body req: EnquiryRequest): EnquiryResponse
    @GET("enquiries") suspend fun enquiries(@Header("Authorization") token: String): List<EnquiryResponse>
    @POST("bookings") suspend fun createBooking(@Header("Authorization") token: String, @Body req: BookingRequest): BookingResponse
    @GET("bookings") suspend fun bookings(@Header("Authorization") token: String): List<BookingResponse>
}

object ApiClient {
    val api: Api = Retrofit.Builder()
        .baseUrl("http://10.0.2.2:8000/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(Api::class.java)
}


data class BookingRequest(val home_id: Int, val notes: String)
data class BookingResponse(val id: Int, val user_id: Int, val home_id: Int, val notes: String, val status: String)
