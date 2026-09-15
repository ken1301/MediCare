package com.example.medicare.feature.booking.presentation.consultation

import com.example.medicare.feature.booking.data.remote.ConsultationSocketEvent
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.ConsultationMessage
import com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse
import com.example.medicare.feature.booking.domain.port.BookingDataSource
import com.example.medicare.feature.booking.domain.port.ConsultationSocketGateway
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConsultationRoomViewModelTest {

    @Test
    fun loadRoom_connectsSocketAndDeduplicatesIncomingMessages() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.APPROVED)
            val existingMessage = message(id = 11L, content = "hello")
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(listOf(existingMessage))
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)

            viewModel.loadRoom(bookingId = 700L)
            advanceUntilIdle()

            socket.emit(ConsultationSocketEvent.Connected)
            socket.emit(ConsultationSocketEvent.MessageReceived(jsonMessage(id = 11L, content = "duplicate")))
            socket.emit(ConsultationSocketEvent.MessageReceived(jsonMessage(id = 12L, content = "new message")))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(thread.id, state.thread?.id)
            assertTrue(state.isConnected)
            assertEquals(listOf(11L, 12L), state.messages.map { it.id })
            assertEquals(700L, repository.provisionBookingId)
            assertEquals(thread.id, socket.connectedThreadId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadRoom_rejectsInvalidBookingIdWithoutRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.failure(AssertionError("provision should not be called")),
                messagesResult = Result.success(emptyList())
            )
            val viewModel = ConsultationRoomViewModel(repository, FakeConsultationSocketGateway())

            viewModel.loadRoom(bookingId = 0L)
            advanceUntilIdle()

            assertEquals("Yêu cầu đặt lịch không hợp lệ", viewModel.state.value.error)
            assertFalse(viewModel.state.value.isLoading)
            assertEquals(null, repository.provisionBookingId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadRoom_rejectsInvalidThreadResponseBeforeLoadingMessagesOrSocket() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val socket = FakeConsultationSocketGateway()
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread(status = BookingStatus.ACTIVE, id = 0L)),
                messagesResult = Result.failure(AssertionError("messages should not be loaded"))
            )
            val viewModel = ConsultationRoomViewModel(repository, socket)

            viewModel.loadRoom(bookingId = 700L)
            advanceUntilIdle()

            assertEquals("Dữ liệu phòng tư vấn không hợp lệ", viewModel.state.value.error)
            assertFalse(viewModel.state.value.isLoading)
            assertEquals(null, viewModel.state.value.thread)
            assertEquals(null, socket.connectedThreadId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadRoom_ignoresStaleProvisionAfterOpeningAnotherRoom() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<Result<ConsultationThreadResponse>>()
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread(status = BookingStatus.ACTIVE, id = 901L)),
                messagesResult = Result.success(emptyList())
            ).apply {
                provisionHandler = { bookingId ->
                    if (bookingId == 700L) staleGate.await() else Result.success(thread(status = BookingStatus.ACTIVE, id = 901L))
                }
            }
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)

            viewModel.loadRoom(700L)
            runCurrent()
            viewModel.loadRoom(701L)
            advanceUntilIdle()

            assertEquals(901L, viewModel.state.value.thread?.id)
            staleGate.complete(Result.success(thread(status = BookingStatus.ACTIVE, id = 900L)))
            advanceUntilIdle()

            assertEquals(901L, viewModel.state.value.thread?.id)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun sendMessage_validatesBlankAndDisconnectedStates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList())
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 701L)
            advanceUntilIdle()

            val blankResult = viewModel.sendMessage("   ")
            assertFalse(blankResult)
            assertEquals("Nội dung tin nhắn không được để trống", viewModel.state.value.error)

            viewModel.clearError()
            val disconnectedResult = viewModel.sendMessage("Xin chào")
            assertFalse(disconnectedResult)
            assertEquals("Phòng tư vấn đang mất kết nối, vui lòng thử lại sau", viewModel.state.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun errorReceived_updatesErrorWithoutMutatingMessagesOrConnection() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val existingMessage = message(id = 11L, content = "existing")
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(listOf(existingMessage))
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 701L)
            advanceUntilIdle()
            socket.emit(ConsultationSocketEvent.Connected)
            advanceUntilIdle()

            socket.emit(
                ConsultationSocketEvent.ErrorReceived(
                    threadId = thread.id,
                    code = "CONSULTATION_MESSAGE_REJECTED",
                    message = "Phiên tư vấn đang bị hạn chế.",
                    retryable = false,
                )
            )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("Phiên tư vấn đang bị hạn chế.", state.error)
            assertEquals(listOf(11L), state.messages.map { it.id })
            assertTrue(state.isConnected)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun errorReceivedForAnotherThreadIsIgnored() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList())
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 701L)
            advanceUntilIdle()
            socket.emit(ConsultationSocketEvent.Connected)
            socket.emit(
                ConsultationSocketEvent.ErrorReceived(
                    threadId = thread.id + 1,
                    code = "CONSULTATION_INTERNAL_ERROR",
                    message = "wrong room",
                    retryable = true,
                )
            )
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.error)
            assertTrue(viewModel.state.value.isConnected)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completeConsultation_updatesThreadStatusAndSuccessMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList()),
                completeResult = Result.success(booking(status = BookingStatus.COMPLETED))
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 702L)
            advanceUntilIdle()

            var onDoneCalled = false
            viewModel.completeConsultation(702L) { onDoneCalled = true }
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(BookingStatus.COMPLETED, state.thread?.status)
            assertEquals("Phiên tư vấn đã kết thúc.", state.actionSuccess)
            assertTrue(onDoneCalled)
            assertFalse(state.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completeConsultation_ignoresDuplicateSubmission() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList()),
                completeResult = Result.success(booking(status = BookingStatus.COMPLETED))
            )
            val viewModel = ConsultationRoomViewModel(repository, FakeConsultationSocketGateway())
            viewModel.loadRoom(702L)
            advanceUntilIdle()

            viewModel.completeConsultation(702L) {}
            viewModel.completeConsultation(702L) {}
            advanceUntilIdle()

            assertEquals(1, repository.completeCalls)
            assertFalse(viewModel.state.value.isActionLoading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun restrictMessaging_rejectsInvalidBookingIdWithoutRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread(status = BookingStatus.ACTIVE)),
                messagesResult = Result.success(emptyList())
            )
            val viewModel = ConsultationRoomViewModel(repository, FakeConsultationSocketGateway())

            viewModel.restrictMessaging(0L)

            assertEquals("Yêu cầu đặt lịch không hợp lệ", viewModel.state.value.error)
            assertEquals(0, repository.restrictCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun completeConsultation_releasesActionClaimAfterThrownException() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread(status = BookingStatus.ACTIVE)),
                messagesResult = Result.success(emptyList()),
                completeResult = Result.success(booking(status = BookingStatus.COMPLETED))
            ).apply {
                completeException = IllegalStateException("temporary failure")
            }
            val viewModel = ConsultationRoomViewModel(repository, FakeConsultationSocketGateway())
            viewModel.loadRoom(702L)
            advanceUntilIdle()

            viewModel.completeConsultation(702L) {}
            advanceUntilIdle()
            repository.completeException = null
            viewModel.completeConsultation(702L) {}
            advanceUntilIdle()

            assertEquals(2, repository.completeCalls)
            assertEquals("Phiên tư vấn đã kết thúc.", viewModel.state.value.actionSuccess)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun completeConsultation_userMessage_masksIOExceptionWithUrlAndPreservesShortDomainError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val ioException = IOException("Failed to connect to http://api.medicare.com/v1/consultations/702/complete")
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList()),
                completeResult = Result.failure(ioException)
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 702L)
            advanceUntilIdle()

            viewModel.completeConsultation(702L) {}
            advanceUntilIdle()

            assertEquals("Không thể kết thúc phiên tư vấn", viewModel.state.value.error)

            repository.completeResult = Result.failure(IllegalStateException("Phiên tư vấn đã bị khóa"))
            viewModel.completeConsultation(702L) {}
            advanceUntilIdle()

            assertEquals("Phiên tư vấn đã bị khóa", viewModel.state.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun errorReceived_masksTechnicalServerMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val thread = thread(status = BookingStatus.ACTIVE)
            val repository = FakeConsultationBookingDataSource(
                provisionResult = Result.success(thread),
                messagesResult = Result.success(emptyList())
            )
            val socket = FakeConsultationSocketGateway()
            val viewModel = ConsultationRoomViewModel(repository, socket)
            viewModel.loadRoom(bookingId = 703L)
            advanceUntilIdle()

            socket.emit(
                ConsultationSocketEvent.ErrorReceived(
                    threadId = thread.id,
                    code = "CONSULTATION_INTERNAL_ERROR",
                    message = "Failed at com.example.Service.run(Service.kt:10)",
                    retryable = false,
                )
            )
            advanceUntilIdle()

            assertEquals("Không thể gửi tin nhắn. Vui lòng thử lại sau.", viewModel.state.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun thread(status: BookingStatus, id: Long = 900L): ConsultationThreadResponse {
        return ConsultationThreadResponse(
            id = id,
            bookingRequestId = 700L,
            patientId = 10L,
            patientFullName = "Patient",
            patientAvatarUrl = null,
            doctorId = 20L,
            doctorFullName = "Doctor",
            doctorAvatarUrl = null,
            status = status
        )
    }

    private fun booking(status: BookingStatus): BookingResponse {
        return BookingResponse(
            id = 702L,
            patientId = 10L,
            patientFullName = "Patient",
            patientAvatarUrl = null,
            doctorId = 20L,
            requestType = BookingRequestType.ONLINE_CHAT,
            status = status,
            note = "Need care",
            createdAt = "2026-06-18T08:00:00Z"
        )
    }

    private fun message(id: Long, content: String): ConsultationMessage {
        return ConsultationMessage(
            id = id,
            roomId = 900L,
            senderId = 20L,
            senderName = "Doctor",
            senderAvatarUrl = null,
            content = content,
            createdAt = "2026-06-18T08:00:00Z"
        )
    }

    private fun jsonMessage(id: Long, content: String): String {
        return """
            {"id":$id,"roomId":900,"senderId":20,"senderName":"Doctor","senderAvatarUrl":null,"content":"$content","createdAt":"2026-06-18T08:00:00Z"}
        """.trimIndent()
    }
}

private class FakeConsultationBookingDataSource(
    private val provisionResult: Result<ConsultationThreadResponse>,
    private val messagesResult: Result<List<ConsultationMessage>>,
    var completeResult: Result<BookingResponse> = Result.failure(IllegalStateException("complete not configured")),
) : BookingDataSource {
    var provisionBookingId: Long? = null
    var provisionHandler: (suspend (Long) -> Result<ConsultationThreadResponse>)? = null
    var completeCalls = 0
    var restrictCalls = 0
    var completeException: Throwable? = null

    override suspend fun getDoctors(): List<DoctorSummary> = emptyList()
    override suspend fun getMyBookings(): List<BookingResponse> = emptyList()
    override suspend fun getDoctorBookings(): List<BookingResponse> = emptyList()
    override suspend fun approveBooking(bookingId: Long): Result<BookingResponse> = error("approveBooking not expected")
    override suspend fun confirmSchedule(
        bookingId: Long,
        scheduledAtIso: String,
        confirmedLocation: String?,
        confirmedNote: String?
    ): BookingResponse = error("confirmSchedule not expected")
    override suspend fun rejectBooking(bookingId: Long, rejectionReason: String): BookingResponse =
        error("rejectBooking not expected")
    override suspend fun provisionConsultationThread(bookingId: Long): Result<ConsultationThreadResponse> {
        provisionBookingId = bookingId
        return provisionHandler?.invoke(bookingId) ?: provisionResult
    }
    override suspend fun getConsultationMessages(threadId: Long): Result<List<ConsultationMessage>> = messagesResult
    override suspend fun completeConsultation(bookingId: Long): Result<BookingResponse> {
        completeCalls++
        completeException?.let { throw it }
        return completeResult
    }
    override suspend fun restrictMessaging(bookingId: Long): Result<BookingResponse> {
        restrictCalls++
        return error("restrictMessaging not expected")
    }
    override suspend fun unrestrictMessaging(bookingId: Long): Result<BookingResponse> =
        error("unrestrictMessaging not expected")
}

private class FakeConsultationSocketGateway : ConsultationSocketGateway {
    var connectedThreadId: Long? = null
    private var callback: ((ConsultationSocketEvent) -> Unit)? = null

    override fun connect(threadId: Long, onEvent: (ConsultationSocketEvent) -> Unit) {
        connectedThreadId = threadId
        callback = onEvent
    }

    override fun send(threadId: Long, payload: String, onError: (Throwable) -> Unit): Boolean = true

    override fun disconnect() = Unit

    fun emit(event: ConsultationSocketEvent) {
        callback?.invoke(event)
    }
}
