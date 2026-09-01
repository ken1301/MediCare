package com.example.medicare.feature.booking.presentation

import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import java.lang.reflect.Proxy
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookingCenterViewModelTest {

    @Test
    fun confirmSchedule_rejectsOversizedNoteBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val bookingApi = Proxy.newProxyInstance(
                BookingApi::class.java.classLoader,
                arrayOf(BookingApi::class.java)
            ) { _, _, _ ->
                error("BookingApi should not be called for invalid schedule input")
            } as BookingApi
            val viewModel = BookingCenterViewModel(
                BookingRepository(bookingApi),
                unusedSessionManager()
            )

            viewModel.confirmSchedule(
                bookingId = 7L,
                scheduledAtIso = Instant.now().plusSeconds(3600).toString(),
                confirmedLocation = "Clinic 1",
                confirmedNote = "x".repeat(BookingScheduleValidation.MAX_NOTE_LENGTH + 1),
                canAccessDoctorWorkspace = true,
                requestType = BookingRequestType.OFFLINE_CLINIC
            )
            advanceUntilIdle()

            assertEquals(
                BookingScheduleValidation.NOTE_TOO_LONG_MESSAGE,
                viewModel.uiState.value.error
            )
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private fun unusedSessionManager(): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    return unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager
}
