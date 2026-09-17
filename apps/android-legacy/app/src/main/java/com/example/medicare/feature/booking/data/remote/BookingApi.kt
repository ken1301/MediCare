package com.example.medicare.feature.booking.data.remote

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.ConsultationThreadInboxResponse
import com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse
import com.example.medicare.feature.booking.domain.model.CreateBookingRequest
import com.example.medicare.feature.booking.domain.model.RejectBookingRequest
import com.example.medicare.feature.booking.domain.model.ConsultationMessage
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class ConfirmBookingScheduleRequest(
    @SerializedName("scheduledAt") val scheduledAt: String,
    @SerializedName("confirmedLocation") val confirmedLocation: String?,
    @SerializedName("confirmedNote") val confirmedNote: String?
)

data class CancelBookingRequest(
    @SerializedName("cancellationReason") val cancellationReason: String?
)

interface BookingApi {

    @GET("/api/v1/bookings/doctors")
    suspend fun getDoctors(): Response<ApiResponse<List<DoctorSummary>>>

    @GET("/api/v1/bookings/doctors/v2")
    suspend fun getDoctorsPage(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): ApiResponse<PageResponse<DoctorSummary>>

    @POST("/api/v1/bookings")
    suspend fun createBookingRequest(
        @Body request: CreateBookingRequest
    ): Response<ApiResponse<BookingResponse>>

    @GET("/api/v1/bookings/doctor")
    suspend fun getDoctorBookings(): ApiResponse<List<BookingResponse>>

    @GET("/api/v1/bookings/doctor/v2")
    suspend fun getDoctorBookingsPage(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): ApiResponse<PageResponse<BookingResponse>>

    @GET("/api/v1/bookings/patient")
    suspend fun getPatientBookings(): ApiResponse<List<BookingResponse>>

    @GET("/api/v1/bookings/patient/v2")
    suspend fun getPatientBookingsPage(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): ApiResponse<PageResponse<BookingResponse>>

    @GET("/api/v1/bookings/consultation-inbox")
    suspend fun getConsultationInbox(): ApiResponse<List<ConsultationThreadInboxResponse>>

    @GET("/api/v1/bookings/consultation-inbox/v2")
    suspend fun getConsultationInboxPage(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30
    ): ApiResponse<PageResponse<ConsultationThreadInboxResponse>>

    @POST("/api/v1/bookings/{id}/approve")
    suspend fun approveBooking(
        @Path("id") id: Long
    ): ApiResponse<BookingResponse>

    @POST("/api/v1/bookings/{id}/confirm-schedule")
    suspend fun confirmSchedule(
        @Path("id") id: Long,
        @Body request: ConfirmBookingScheduleRequest
    ): Response<ApiResponse<BookingResponse>>

    @POST("/api/v1/bookings/{id}/reject")
    suspend fun rejectBooking(
        @Path("id") id: Long,
        @Body request: RejectBookingRequest
    ): ApiResponse<BookingResponse>

    @POST("/api/v1/bookings/{id}/cancel")
    suspend fun cancelBooking(
        @Path("id") id: Long,
        @Body request: CancelBookingRequest
    ): Response<ApiResponse<BookingResponse>>

    @POST("/api/v1/bookings/{id}/complete")
    suspend fun completeConsultation(
        @Path("id") id: Long
    ): ApiResponse<BookingResponse>

    @POST("/api/v1/bookings/{id}/restrict")
    suspend fun restrictMessaging(
        @Path("id") id: Long
    ): ApiResponse<BookingResponse>

    @POST("/api/v1/bookings/{id}/unrestrict")
    suspend fun unrestrictMessaging(
        @Path("id") id: Long
    ): ApiResponse<BookingResponse>

    @POST("/api/v1/bookings/{id}/consultation-thread")
    suspend fun provisionConsultationThread(
        @Path("id") id: Long
    ): ApiResponse<ConsultationThreadResponse>

    @GET("/api/v1/consultations/threads/{threadId}/messages")
    suspend fun getConsultationMessages(
        @Path("threadId") threadId: Long
    ): ApiResponse<List<ConsultationMessage>>

    @GET("/api/v1/consultations/threads/{threadId}/messages/v2")
    suspend fun getConsultationMessagesPage(
        @Path("threadId") threadId: Long,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 50
    ): ApiResponse<PageResponse<ConsultationMessage>>
}
