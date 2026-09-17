package com.example.medicare.feature.booking.data.repository

import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.safeServerMessage
import com.example.medicare.core.data.network.userException
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.remote.CancelBookingRequest
import com.example.medicare.feature.booking.data.remote.ConfirmBookingScheduleRequest
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.CreateBookingRequest
import com.example.medicare.feature.booking.domain.model.ConsultationThreadInboxResponse
import com.example.medicare.feature.booking.domain.model.DuplicateActiveConsultationException
import com.example.medicare.feature.booking.domain.model.RejectBookingRequest
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import org.json.JSONObject

class BookingRepository(
    private val bookingApi: BookingApi
) : BookingDataSource {
    override suspend fun getDoctors(): List<DoctorSummary> {
        return fetchAllPages(PAGE_SIZE) { page, size ->
            bookingApi.getDoctorsPage(page, size).requireData("Không thể tải danh sách bác sĩ")
        }
    }

    override suspend fun getMyBookings(): List<BookingResponse> {
        return fetchAllPages(PAGE_SIZE) { page, size ->
            bookingApi.getPatientBookingsPage(page, size).requireData("Không thể tải lịch sử đặt khám")
        }
    }

    override suspend fun getDoctorBookings(): List<BookingResponse> {
        return fetchAllPages(PAGE_SIZE) { page, size ->
            bookingApi.getDoctorBookingsPage(page, size).requireData("Không thể tải danh sách yêu cầu của bác sĩ")
        }
    }

    suspend fun createBooking(
        doctorId: Long,
        healthProfileId: Long,
        type: BookingRequestType,
        preferredSchedule: String?,
        patientNote: String?
    ): BookingResponse {
        val response = bookingApi.createBookingRequest(
            CreateBookingRequest(
                doctorId = doctorId,
                healthProfileId = healthProfileId,
                requestType = type,
                preferredTimeNote = preferredSchedule?.takeIf { it.isNotBlank() },
                note = patientNote?.takeIf { it.isNotBlank() } ?: ""
            )
        )
        if (!response.isSuccessful) {
            val rawError = runCatching { response.errorBody()?.string() }.getOrNull()
            parseDuplicateConsultation(rawError)?.let { throw it }
            throw IllegalStateException(
                safeServerMessage(rawError, "Không thể gửi yêu cầu đặt lịch (${response.code()})")
            )
        }
        return response.body().requireData("Thiếu dữ liệu phản hồi khi tạo yêu cầu")
    }

    override suspend fun confirmSchedule(
        bookingId: Long,
        scheduledAtIso: String,
        confirmedLocation: String?,
        confirmedNote: String?
    ): BookingResponse {
        BookingScheduleValidation.validatePayload(
            scheduledAtIso = scheduledAtIso,
            confirmedLocation = confirmedLocation,
            confirmedNote = confirmedNote
        )?.let { throw IllegalStateException(it) }
        val response = bookingApi.confirmSchedule(
            id = bookingId,
            request = ConfirmBookingScheduleRequest(
                scheduledAt = scheduledAtIso,
                confirmedLocation = confirmedLocation?.trim()?.takeIf { it.isNotBlank() },
                confirmedNote = confirmedNote?.trim()?.takeIf { it.isNotBlank() }
            )
        )
        return response.requireData(
            "Không thể xác nhận lịch",
            "Thiếu dữ liệu phản hồi khi xác nhận lịch"
        )
    }

    override suspend fun rejectBooking(
        bookingId: Long,
        rejectionReason: String
    ): BookingResponse {
        val response = bookingApi.rejectBooking(
            id = bookingId,
            request = RejectBookingRequest(rejectionReason.trim())
        )
        return response.requireData("Không thể từ chối yêu cầu")
    }

    suspend fun cancelBooking(
        bookingId: Long,
        cancellationReason: String?
    ): BookingResponse {
        val response = bookingApi.cancelBooking(
            id = bookingId,
            request = CancelBookingRequest(cancellationReason?.takeIf { it.isNotBlank() })
        )
        return response.requireData(
            "Không thể hủy yêu cầu",
            "Thiếu dữ liệu phản hồi khi hủy yêu cầu"
        )
    }

    suspend fun getConsultationInboxPage(
        page: Int,
        size: Int
    ): Result<PageResponse<ConsultationThreadInboxResponse>> {
        return try {
            val response = bookingApi.getConsultationInboxPage(page = page, size = size)
            Result.success(response.requireData("Không thể tải danh sách tư vấn"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể tải danh sách tư vấn"))
        }
    }

    suspend fun getConsultationInbox(): Result<List<ConsultationThreadInboxResponse>> {
        return try {
            Result.success(fetchAllPages(CONSULTATION_INBOX_PAGE_SIZE) { page, size ->
                getConsultationInboxPage(page, size).getOrThrow()
            })
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể tải danh sách tư vấn"))
        }
    }

    override suspend fun approveBooking(bookingId: Long): Result<BookingResponse> {
        return try {
            val response = bookingApi.approveBooking(bookingId)
            Result.success(response.requireData("Không thể chấp nhận yêu cầu"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể chấp nhận yêu cầu"))
        }
    }

    override suspend fun provisionConsultationThread(bookingId: Long): Result<com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse> {
        return try {
            val response = bookingApi.provisionConsultationThread(bookingId)
            Result.success(response.requireData("Không thể mở phòng tư vấn"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể mở phòng tư vấn"))
        }
    }

    override suspend fun getConsultationMessages(threadId: Long): Result<List<com.example.medicare.feature.booking.domain.model.ConsultationMessage>> {
        return try {
            Result.success(fetchAllPages(MESSAGE_PAGE_SIZE) { page, size ->
                bookingApi.getConsultationMessagesPage(threadId, page, size)
                    .requireData("Không thể tải tin nhắn tư vấn")
            })
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể tải tin nhắn tư vấn"))
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
        const val CONSULTATION_INBOX_PAGE_SIZE = 30
        const val MESSAGE_PAGE_SIZE = 50
        const val MAX_PAGE_REQUESTS = 1000
    }

    private suspend fun <T> fetchAllPages(
        pageSize: Int,
        load: suspend (page: Int, size: Int) -> PageResponse<T>
    ): List<T> {
        val allItems = mutableListOf<T>()
        var requestedPage = 0
        repeat(MAX_PAGE_REQUESTS) {
            val response = load(requestedPage, pageSize)
            allItems += response.content
            if (response.last) return allItems

            val nextPage = response.page + 1
            if (nextPage <= requestedPage || response.content.isEmpty() ||
                (response.totalPages > 0 && nextPage >= response.totalPages)
            ) {
                throw IllegalStateException("Phản hồi phân trang không hợp lệ")
            }
            requestedPage = nextPage
        }
        throw IllegalStateException("Danh sách phân trang vượt quá giới hạn an toàn")
    }

    override suspend fun completeConsultation(bookingId: Long): Result<BookingResponse> {
        return try {
            val response = bookingApi.completeConsultation(bookingId)
            Result.success(response.requireData("Không thể kết thúc phiên tư vấn"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể kết thúc phiên tư vấn"))
        }
    }

    override suspend fun restrictMessaging(bookingId: Long): Result<BookingResponse> {
        return try {
            val response = bookingApi.restrictMessaging(bookingId)
            Result.success(response.requireData("Không thể hạn chế nhắn tin"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể hạn chế nhắn tin"))
        }
    }

    override suspend fun unrestrictMessaging(bookingId: Long): Result<BookingResponse> {
        return try {
            val response = bookingApi.unrestrictMessaging(bookingId)
            Result.success(response.requireData("Không thể bỏ hạn chế nhắn tin"))
        } catch (e: Exception) {
            Result.failure(e.userException("Không thể bỏ hạn chế nhắn tin"))
        }
    }
}

private fun parseDuplicateConsultation(rawError: String?): DuplicateActiveConsultationException? {
    if (rawError.isNullOrBlank()) return null
    return runCatching {
        val json = JSONObject(rawError)
        val data = json.optJSONObject("data") ?: return@runCatching null
        if (data.optString("code") != "DUPLICATE_CONSULTATION") return@runCatching null
        val existingBookingId = data.optLong("existingBookingId", -1L).takeIf { it > 0L }
            ?: return@runCatching null
        DuplicateActiveConsultationException(
            message = safeServerMessage(
                rawError,
                "Bạn đang có một yêu cầu hoặc phiên tư vấn đang hoạt động với bác sĩ này."
            ),
            existingBookingId = existingBookingId,
            status = data.optString("status").takeIf { it.isNotBlank() } ?: "ACTIVE"
        )
    }.getOrNull()
}
