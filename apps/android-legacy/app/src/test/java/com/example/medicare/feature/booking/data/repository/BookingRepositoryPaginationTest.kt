package com.example.medicare.feature.booking.data.repository

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.ConsultationMessage
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingRepositoryPaginationTest {

    @Test
    fun getMyBookings_fetchesEveryPageInOrder() = runBlocking {
        val first = booking(1L)
        val second = booking(2L)
        val api = bookingApi { method, args ->
            assertEquals("getPatientBookingsPage", method)
            val page = args[0] as Int
            val size = args[1] as Int
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = if (page == 0) listOf(first) else listOf(second),
                    page = page,
                    size = size,
                    totalElements = 2L,
                    totalPages = 2,
                    last = page == 1
                ),
                message = "ok"
            )
        }

        assertEquals(listOf(first, second), BookingRepository(api).getMyBookings())
    }

    @Test
    fun getMyBookings_doesNotReturnPartialListWhenMiddlePageFails() = runBlocking {
        val api = bookingApi { method, args ->
            assertEquals("getPatientBookingsPage", method)
            val page = args[0] as Int
            if (page == 0) {
                ApiResponse(
                    success = true,
                    data = PageResponse(listOf(booking(1L)), 0, args[1] as Int, 2L, 2, false),
                    message = "ok"
                )
            } else {
                throw IllegalStateException("synthetic middle-page failure")
            }
        }

        val result = runCatching { BookingRepository(api).getMyBookings() }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("synthetic middle-page failure") == true)
    }

    @Test
    fun getMyBookings_acceptsAnEmptyLastPage() = runBlocking {
        val first = booking(1L)
        val api = bookingApi { method, args ->
            assertEquals("getPatientBookingsPage", method)
            val page = args[0] as Int
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = if (page == 0) listOf(first) else emptyList(),
                    page = page,
                    size = args[1] as Int,
                    totalElements = 1L,
                    totalPages = 2,
                    last = page == 1
                ),
                message = "ok"
            )
        }

        assertEquals(listOf(first), BookingRepository(api).getMyBookings())
    }

    @Test
    fun getDoctors_usesPagedContract() = runBlocking {
        val doctor = DoctorSummary(
            id = 7L,
            email = "doctor@example.test",
            fullName = "Doctor",
            avatarUrl = null,
            certificationNumber = null,
            specialty = "General",
            hospitalName = "Clinic",
            documentUrl = null,
            approvedAt = null
        )
        val api = bookingApi { method, args ->
            assertEquals("getDoctorsPage", method)
            ApiResponse(
                success = true,
                data = PageResponse(listOf(doctor), args[0] as Int, args[1] as Int, 1L, 1, true),
                message = "ok"
            )
        }

        assertEquals(listOf(doctor), BookingRepository(api).getDoctors())
    }

    @Test
    fun getConsultationMessages_preservesPagedOrder() = runBlocking {
        val first = message(1L, "first")
        val second = message(2L, "second")
        val api = bookingApi { method, args ->
            assertEquals("getConsultationMessagesPage", method)
            assertEquals(77L, args[0])
            val page = args[1] as Int
            ApiResponse(
                success = true,
                data = PageResponse(
                    content = if (page == 0) listOf(first) else listOf(second),
                    page = page,
                    size = args[2] as Int,
                    totalElements = 2L,
                    totalPages = 2,
                    last = page == 1
                ),
                message = "ok"
            )
        }

        assertEquals(
            listOf(first, second),
            BookingRepository(api).getConsultationMessages(77L).getOrThrow()
        )
    }

    private fun bookingApi(
        handler: (method: String, args: Array<out Any?>) -> Any
    ): BookingApi = Proxy.newProxyInstance(
        BookingApi::class.java.classLoader,
        arrayOf(BookingApi::class.java)
    ) { _, method, args -> handler(method.name, args ?: emptyArray()) } as BookingApi

    private fun booking(id: Long) = BookingResponse(
        id = id,
        patientId = 10L,
        patientFullName = "Patient",
        patientAvatarUrl = null,
        doctorId = 20L,
        requestType = BookingRequestType.ONLINE_CHAT,
        status = com.example.medicare.feature.booking.domain.model.BookingStatus.PENDING,
        note = "Need care"
    )

    private fun message(id: Long, content: String) = ConsultationMessage(
        id = id,
        roomId = 77L,
        senderId = 20L,
        senderName = "Doctor",
        senderAvatarUrl = null,
        content = content,
        createdAt = "2026-09-18T00:00:0${id}Z"
    )
}
