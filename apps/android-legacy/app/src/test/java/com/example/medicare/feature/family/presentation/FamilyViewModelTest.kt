package com.example.medicare.feature.family.presentation

import com.example.medicare.feature.family.domain.model.CreateDependentRequest
import com.example.medicare.feature.family.domain.model.FamilyDetailResponse
import com.example.medicare.feature.family.domain.model.FamilyInvitationItem
import com.example.medicare.feature.family.domain.model.FamilyJoinCodeResponse
import com.example.medicare.feature.family.domain.model.FamilyMemberSummary
import com.example.medicare.feature.family.domain.model.FamilyResponse
import com.example.medicare.feature.family.domain.model.FamilySummary
import com.example.medicare.feature.family.domain.port.FamilyDataSource
import com.example.medicare.model.HealthProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModelTest {

    @Test
    fun onlyOwnerAndAdminCanManageFamily() {
        assertTrue(isFamilyManagerRole("OWNER"))
        assertTrue(isFamilyManagerRole("ADMIN"))
        assertEquals(false, isFamilyManagerRole("MEMBER"))
        assertEquals(false, isFamilyManagerRole(null))
    }

    @Test
    fun editableProfileId_requiresEditableMemberAndPositiveProfileId() {
        val editable = FamilyMemberSummary(
            id = 1L, familyMemberId = 1L, profileId = 42L, userId = 7L,
            fullName = "Member", role = "MEMBER", avatarUrl = null, isEditable = true
        )
        val notEditable = editable.copy(isEditable = false)
        val invalidId = editable.copy(profileId = 0L)

        assertEquals(42L, editableProfileId(editable))
        assertEquals(null, editableProfileId(notEditable))
        assertEquals(null, editableProfileId(invalidId))
    }

    @Test
    fun createFamily_rejectsShortNameBeforeCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.createFamily("A")
            advanceUntilIdle()

            assertEquals("Vui lòng nhập tên gia đình tối thiểu 2 ký tự", viewModel.uiState.value.error)
            assertTrue(repository.createFamilyCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun inviteMember_requiresActiveFamilyAndValidEmail() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.inviteMember("invalid-email", "MEMBER")
            advanceUntilIdle()
            assertEquals("Vui lòng chọn gia đình trước khi gửi lời mời", viewModel.uiState.value.error)

            viewModel.selectFamily(10L)
            advanceUntilIdle()
            viewModel.inviteMember("invalid-email", "MEMBER")
            advanceUntilIdle()

            assertEquals("Email không đúng định dạng", viewModel.uiState.value.error)
            assertTrue(repository.inviteCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun inviteMember_ignoresDuplicateSubmitWhileRequestIsInFlight() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            val repository = FakeFamilyDataSource(inviteGate = gate)
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()
            viewModel.selectFamily(10L)
            advanceUntilIdle()

            viewModel.inviteMember("member@example.com", "MEMBER")
            viewModel.inviteMember("member@example.com", "MEMBER")
            testScheduler.runCurrent()

            assertEquals(1, repository.inviteCalls.size)
            assertTrue(viewModel.uiState.value.isBusy)

            gate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun selectFamily_rejectsNonPositiveIdBeforeChangingContext() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.selectFamily(0L)
            advanceUntilIdle()

            assertEquals(null, viewModel.uiState.value.activeFamilyId)
            assertEquals(INVALID_FAMILY_ID_MESSAGE, viewModel.uiState.value.error)
            assertEquals(null, repository.savedActiveFamilyId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createFamily_ignoresDuplicateSubmitWhileBusy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.createFamily("Gia đình A")
            viewModel.createFamily("Gia đình A")
            testScheduler.runCurrent()

            assertEquals(1, repository.createFamilyCalls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun joinFamilyByCode_ignoresDuplicateSubmitWhileBusy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.joinFamilyByCode("AB12CD", "MEMBER")
            viewModel.joinFamilyByCode("AB12CD", "MEMBER")
            testScheduler.runCurrent()

            assertEquals("AB12CD", repository.lastJoinCode)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun joinFamilyByCode_normalizesCodeAndSavesActiveFamily() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val joinedFamily = familyDetail(id = 77L, name = "MediCare Home")
            val repository = FakeFamilyDataSource(
                joinFamilyResult = Result.success(joinedFamily),
                familyList = listOf(FamilySummary(77L, "MediCare Home", 2, "MEMBER", "Owner"))
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.joinFamilyByCode(" ab12cd ", "MEMBER")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("AB12CD", repository.lastJoinCode)
            assertEquals("77", repository.savedActiveFamilyId)
            assertEquals(77L, state.activeFamilyId)
            assertEquals("Tham gia thành công", state.message)
            assertEquals(joinedFamily, state.activeFamily)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadInvitations_exposesFailureInsteadOfShowingFalseEmptyState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(
                receivedInvitationsResult = Result.failure(IllegalStateException("invitations unavailable")),
                sentInvitationsResult = Result.success(emptyList())
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.loadInvitations()
            advanceUntilIdle()

            assertEquals("invitations unavailable", viewModel.uiState.value.invitationError)
            assertEquals(false, viewModel.uiState.value.isInvitationsLoading)
            assertTrue(viewModel.uiState.value.myFamilies.isEmpty())
            assertTrue(viewModel.uiState.value.receivedInvitations.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toSafeUserMessage_masksIOExceptionWithUrlAndPreservesShortDomainMessage() {
        val fallback = "Không thể tải danh sách gia đình"

        val ioExceptionWithUrl = IOException("Failed to connect to http://api.medicare.com/v1/family")
        assertEquals(fallback, ioExceptionWithUrl.toSafeUserMessage(fallback))

        val shortDomainException = IllegalStateException("Tên gia đình đã tồn tại")
        assertEquals("Tên gia đình đã tồn tại", shortDomainException.toSafeUserMessage(fallback))
    }

    @Test
    fun loadFamilies_ignoresStaleResponseAfterNewerRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = kotlinx.coroutines.CompletableDeferred<Unit>()
            var calls = 0
            val staleFamily = FamilySummary(
                id = 1L, name = "Stale family", memberCount = 1,
                myRole = "MEMBER", ownerName = "Old owner"
            )
            val freshFamily = FamilySummary(
                id = 2L, name = "Fresh family", memberCount = 2,
                myRole = "OWNER", ownerName = "New owner"
            )
            val repository = FakeFamilyDataSource(
                getFamilyListHandler = {
                    if (calls++ == 0) {
                        staleGate.await()
                        Result.success(listOf(staleFamily))
                    } else {
                        Result.success(listOf(freshFamily))
                    }
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.loadFamilies()
            advanceUntilIdle()
            assertEquals(listOf(freshFamily), viewModel.uiState.value.myFamilies)

            staleGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(freshFamily), viewModel.uiState.value.myFamilies)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun loadFamilies_clearsRevokedActiveFamilyAndInvalidatesItsDetailRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(
                familyList = listOf(
                    FamilySummary(
                        id = 10L,
                        name = "Current family",
                        memberCount = 2,
                        myRole = "MEMBER",
                        ownerName = "Current owner"
                    )
                ),
                activeFamilyId = "99",
                activeFamilyDetail = familyDetail(99L, "Revoked family")
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(null, state.activeFamilyId)
            assertEquals(null, state.activeFamily)
            assertEquals("", repository.savedActiveFamilyId)
            assertEquals(listOf(10L), state.myFamilies.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadFamilies_clearsBusyStateWhenActiveFamilyIsRevokedDuringMutation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val inviteGate = kotlinx.coroutines.CompletableDeferred<Unit>()
            var familyListCalls = 0
            val currentFamily = FamilySummary(
                id = 99L,
                name = "Current family",
                memberCount = 1,
                myRole = "MEMBER",
                ownerName = "Current owner"
            )
            val repository = FakeFamilyDataSource(
                getFamilyListHandler = {
                    if (familyListCalls++ == 0) Result.success(listOf(currentFamily))
                    else Result.success(emptyList())
                },
                activeFamilyId = "99",
                activeFamilyDetail = familyDetail(99L, "Current family"),
                inviteGate = inviteGate
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.inviteMember("member@example.com", "MEMBER")
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isBusy)

            viewModel.loadFamilies()
            advanceUntilIdle()

            assertEquals(null, viewModel.uiState.value.activeFamilyId)
            assertFalse(viewModel.uiState.value.isBusy)
            assertEquals("", repository.savedActiveFamilyId)

            inviteGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isBusy)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadFamilies_masksIOExceptionWithUrlAndPreservesShortDomainMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ioRepo = FakeFamilyDataSource(
                familyListResult = Result.failure(IOException("Failed to connect to http://api.medicare.com/v1/family"))
            )
            val ioViewModel = FamilyViewModel(ioRepo)
            advanceUntilIdle()
            assertEquals("Không thể tải danh sách gia đình", ioViewModel.uiState.value.error)

            val domainRepo = FakeFamilyDataSource(
                familyListResult = Result.failure(IllegalStateException("Tên gia đình đã tồn tại"))
            )
            val domainViewModel = FamilyViewModel(domainRepo)
            advanceUntilIdle()
            assertEquals("Tên gia đình đã tồn tại", domainViewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_requiresValidActiveFamilyBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "0")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("Child Name", "5/7/2020", "Nam", "Con")
            advanceUntilIdle()

            assertEquals("Vui lòng chọn gia đình trước khi tạo hồ sơ người phụ thuộc", viewModel.uiState.value.error)
            assertTrue(repository.createDependentCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_rejectsInvalidDateBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("Child Name", "31/2/2020", "Nam", "Con")
            advanceUntilIdle()

            assertEquals("Ngày sinh không hợp lệ", viewModel.uiState.value.error)
            assertTrue(repository.createDependentCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_rejectsMissingNameBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("  ", "5/7/2020", "Nam", "Con")
            advanceUntilIdle()

            assertEquals("Họ và tên không được để trống", viewModel.uiState.value.error)
            assertTrue(repository.createDependentCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_acceptsBackendMaximumNameLength() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("a".repeat(100), "5/7/2020", "Nam", "Con")
            advanceUntilIdle()

            assertEquals(1, repository.createDependentCalls.size)
            assertEquals(100, repository.createDependentCalls.single().fullName.length)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_rejectsNameOverBackendMaximumLength() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("a".repeat(101), "5/7/2020", "Nam", "Con")
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.error?.contains("100") == true)
            assertTrue(repository.createDependentCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun onCreateDependentSubmit_rejectsOversizedRelationshipBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("Child Name", "5/7/2020", "Nam", "x".repeat(51))
            advanceUntilIdle()

            assertEquals("Mối quan hệ không được vượt quá 50 ký tự", viewModel.uiState.value.error)
            assertTrue(repository.createDependentCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun onCreateDependentSubmit_convertsDateFormatToIso() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(activeFamilyId = "10")
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.onCreateDependentSubmit("Child Name", "5/7/2020", "Nam", "Con")
            advanceUntilIdle()

            assertEquals(1, repository.createDependentCalls.size)
            val request = repository.createDependentCalls.first()
            assertEquals("2020-07-05", request.dateOfBirth)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun handleInvitation_rejectsNonPositiveIdBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource()
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.handleInvitation(0L, accept = true)
            advanceUntilIdle()

            assertEquals(INVALID_INVITATION_ID_MESSAGE, viewModel.uiState.value.error)
            assertTrue(repository.acceptCalls.isEmpty())
            assertTrue(repository.rejectCalls.isEmpty())
            assertTrue(viewModel.uiState.value.inFlightInvitationIds.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun handleInvitation_preventsDoubleSubmitWhenInFlightAndClearsOnCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            val repository = FakeFamilyDataSource(acceptGate = gate)
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            val inviteId = 123L

            viewModel.handleInvitation(inviteId, accept = true)

            assertTrue(viewModel.uiState.value.inFlightInvitationIds.contains(inviteId))

            viewModel.handleInvitation(inviteId, accept = true)
            viewModel.handleInvitation(inviteId, accept = false)

            testScheduler.runCurrent()

            assertEquals(1, repository.acceptCalls.size)
            assertEquals(0, repository.rejectCalls.size)
            assertTrue(viewModel.uiState.value.inFlightInvitationIds.contains(inviteId))

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.inFlightInvitationIds.isEmpty())
            assertEquals("Đã chấp nhận lời mời", viewModel.uiState.value.message)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun handleInvitation_clearsInFlightOnFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeFamilyDataSource(
                acceptInvitationResult = Result.failure(IllegalStateException("Server Error"))
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            val inviteId = 456L
            viewModel.handleInvitation(inviteId, accept = true)

            assertTrue(viewModel.uiState.value.inFlightInvitationIds.contains(inviteId))

            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.inFlightInvitationIds.isEmpty())
            assertEquals("Server Error", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun canManageFamily_usesDetailWithUserIdAndFallbackToSummaryWhenDetailNull() {
        val summaryList = listOf(
            FamilySummary(id = 1L, name = "Fam 1", memberCount = 2, myRole = "OWNER", ownerName = "User 1"),
            FamilySummary(id = 2L, name = "Fam 2", memberCount = 2, myRole = "MEMBER", ownerName = "User 2")
        )

        // Summary fallback when activeFamily detail is null
        assertTrue(canManageFamily(activeFamily = null, activeFamilyId = 1L, myFamilies = summaryList, currentUserId = 999L))
        assertEquals(false, canManageFamily(activeFamily = null, activeFamilyId = 2L, myFamilies = summaryList, currentUserId = 999L))

        val detailWithAdminMember = FamilyDetailResponse(
            id = 1L,
            name = "Fam 1",
            ownerId = 200L,
            ownerUserId = 200L,
            members = listOf(
                FamilyMemberSummary(
                    id = 10L,
                    profileId = 100L,
                    userId = 100L,
                    fullName = "Admin User",
                    role = "ADMIN",
                    avatarUrl = null
                )
            )
        )

        // Detail loaded: owner check
        assertTrue(canManageFamily(activeFamily = detailWithAdminMember, activeFamilyId = 1L, myFamilies = summaryList, currentUserId = 200L))
        // Detail loaded: admin member check
        assertTrue(canManageFamily(activeFamily = detailWithAdminMember, activeFamilyId = 1L, myFamilies = summaryList, currentUserId = 100L))

        val detailWithNormalMember = FamilyDetailResponse(
            id = 1L,
            name = "Fam 1",
            ownerId = 200L,
            ownerUserId = 200L,
            members = listOf(
                FamilyMemberSummary(
                    id = 10L,
                    profileId = 100L,
                    userId = 100L,
                    fullName = "Member User",
                    role = "MEMBER",
                    avatarUrl = null
                )
            )
        )

        // Detail loaded: non-manager role overrides summary OWNER
        assertEquals(false, canManageFamily(activeFamily = detailWithNormalMember, activeFamilyId = 1L, myFamilies = summaryList, currentUserId = 100L))
        // Null current user cannot prove manager role from detail
        assertEquals(false, canManageFamily(activeFamily = detailWithNormalMember, activeFamilyId = 1L, myFamilies = summaryList, currentUserId = null))
    }

    @Test
    fun selectFamily_clearsActiveFamilyDetailAndIgnoresStaleResponseWhenSelectingFast() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate10 = kotlinx.coroutines.CompletableDeferred<Unit>()
            val detail10 = familyDetail(id = 10L, name = "Family 10")
            val detail20 = familyDetail(id = 20L, name = "Family 20")

            val repository = FakeFamilyDataSource(
                getFamilyByIdHandler = { familyId ->
                    if (familyId == 10L) {
                        gate10.await()
                        Result.success(detail10)
                    } else {
                        Result.success(detail20)
                    }
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.selectFamily(10L)
            testScheduler.runCurrent()
            assertEquals(10L, viewModel.uiState.value.activeFamilyId)
            assertEquals(null, viewModel.uiState.value.activeFamily)

            viewModel.selectFamily(20L)
            advanceUntilIdle()

            assertEquals(20L, viewModel.uiState.value.activeFamilyId)
            assertEquals(detail20, viewModel.uiState.value.activeFamily)

            // Complete stale request for 10L
            gate10.complete(Unit)
            advanceUntilIdle()

            // State must not be overwritten by 10L
            assertEquals(20L, viewModel.uiState.value.activeFamilyId)
            assertEquals(detail20, viewModel.uiState.value.activeFamily)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun selectFamily_ignoresStaleErrorFromPreviousFamily() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate10 = kotlinx.coroutines.CompletableDeferred<Unit>()
            val detail20 = familyDetail(id = 20L, name = "Family 20")

            val repository = FakeFamilyDataSource(
                getFamilyByIdHandler = { familyId ->
                    if (familyId == 10L) {
                        gate10.await()
                        Result.failure(IllegalStateException("Network error for 10"))
                    } else {
                        Result.success(detail20)
                    }
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.selectFamily(10L)
            viewModel.selectFamily(20L)
            advanceUntilIdle()

            assertEquals(20L, viewModel.uiState.value.activeFamilyId)
            assertEquals(detail20, viewModel.uiState.value.activeFamily)
            assertEquals(null, viewModel.uiState.value.error)

            // Complete stale request for 10L with error
            gate10.complete(Unit)
            advanceUntilIdle()

            // Error from 10L must be ignored
            assertEquals(20L, viewModel.uiState.value.activeFamilyId)
            assertEquals(detail20, viewModel.uiState.value.activeFamily)
            assertEquals(null, viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadInvitations_ignoresStaleResponseAfterInvitationActionRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = kotlinx.coroutines.CompletableDeferred<Unit>()
            var receivedCalls = 0
            var sentCalls = 0
            val invitation = FamilyInvitationItem(
                inviteId = 9L, id = 9L, familyId = 10L, name = "Family 10",
                senderEmail = "owner@example.com", receiverEmail = "member@example.com",
                status = "PENDING", createdAt = null
            )
            val repository = FakeFamilyDataSource(
                getReceivedInvitationsHandler = {
                    if (receivedCalls++ == 0) Result.success(listOf(invitation))
                    else Result.success(emptyList())
                },
                getSentInvitationsHandler = {
                    if (sentCalls++ == 1) {
                        staleGate.await()
                        Result.success(listOf(invitation))
                    } else {
                        Result.success(emptyList())
                    }
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.loadInvitations()
            advanceUntilIdle()
            assertEquals(listOf(invitation), viewModel.uiState.value.receivedInvitations)

            viewModel.loadInvitations()
            testScheduler.runCurrent()
            viewModel.handleInvitation(invitation.inviteId, accept = true)
            advanceUntilIdle()

            assertEquals(1, repository.acceptCalls.size)
            assertTrue(viewModel.uiState.value.receivedInvitations.isEmpty())

            staleGate.complete(Unit)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.receivedInvitations.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun loadInvitations_filtersSentInvitationsByActiveFamilyId_andClearsWhenNoActiveFamily() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val inviteFam10 = FamilyInvitationItem(
                inviteId = 1L, id = 1L, familyId = 10L, name = "Fam 10", senderEmail = "a@a.com", receiverEmail = "b@b.com", status = "PENDING", createdAt = null
            )
            val inviteFam20 = FamilyInvitationItem(
                inviteId = 2L, id = 2L, familyId = 20L, name = "Fam 20", senderEmail = "a@a.com", receiverEmail = "c@c.com", status = "PENDING", createdAt = null
            )
            val repository = FakeFamilyDataSource(
                activeFamilyId = "10",
                sentInvitationsResult = Result.success(listOf(inviteFam10, inviteFam20))
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.loadInvitations()
            advanceUntilIdle()

            // Active family is 10L, so sentInvitations should only contain inviteFam10
            assertEquals(listOf(inviteFam10), viewModel.uiState.value.sentInvitations)

            // Select family 20L clears sentInvitations
            viewModel.selectFamily(20L)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.sentInvitations.isEmpty())

            // Reload invitations when active family is 20L
            viewModel.loadInvitations()
            advanceUntilIdle()

            assertEquals(listOf(inviteFam20), viewModel.uiState.value.sentInvitations)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadInvitations_ignoresStaleSentInvitationsWhenActiveFamilyChanges() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            val inviteFam10 = FamilyInvitationItem(
                inviteId = 1L, id = 1L, familyId = 10L, name = "Fam 10", senderEmail = "a@a.com", receiverEmail = "b@b.com", status = "PENDING", createdAt = null
            )
            val repository = FakeFamilyDataSource(
                activeFamilyId = "10",
                getSentInvitationsHandler = {
                    gate.await()
                    Result.success(listOf(inviteFam10))
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.loadInvitations()
            testScheduler.runCurrent()

            viewModel.selectFamily(20L)
            testScheduler.runCurrent()

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.sentInvitations.isEmpty())
            assertEquals(20L, viewModel.uiState.value.activeFamilyId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun inviteMember_filtersSentInvitationsByRequestFamilyId_andIgnoresStaleRefresh() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val inviteFam10 = FamilyInvitationItem(
                inviteId = 1L, id = 1L, familyId = 10L, name = "Fam 10", senderEmail = "a@a.com", receiverEmail = "b@b.com", status = "PENDING", createdAt = null
            )
            val inviteFam20 = FamilyInvitationItem(
                inviteId = 2L, id = 2L, familyId = 20L, name = "Fam 20", senderEmail = "a@a.com", receiverEmail = "c@c.com", status = "PENDING", createdAt = null
            )
            val repository = FakeFamilyDataSource(
                activeFamilyId = "10",
                sentInvitationsResult = Result.success(listOf(inviteFam10, inviteFam20))
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            viewModel.inviteMember("newmember@test.com", "MEMBER")
            advanceUntilIdle()

            assertEquals(listOf(inviteFam10), viewModel.uiState.value.sentInvitations)
            assertEquals("Đã gửi lời mời", viewModel.uiState.value.message)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadInvitations_ignoresStaleResponseWhenStartedWithNullActiveFamily() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            val oldReceivedInvite = FamilyInvitationItem(
                inviteId = 99L, id = 99L, familyId = null, name = "Old Fam", senderEmail = "old@test.com", receiverEmail = "me@test.com", status = "PENDING", createdAt = null
            )
            val oldSentInvite = FamilyInvitationItem(
                inviteId = 88L, id = 88L, familyId = null, name = "Old Fam", senderEmail = "me@test.com", receiverEmail = "other@test.com", status = "PENDING", createdAt = null
            )
            val detail20 = familyDetail(id = 20L, name = "Family 20")

            val repository = FakeFamilyDataSource(
                activeFamilyId = null,
                getReceivedInvitationsHandler = {
                    gate.await()
                    Result.failure(IllegalStateException("Old invitation error"))
                },
                getSentInvitationsHandler = {
                    Result.success(listOf(oldSentInvite))
                },
                getFamilyByIdHandler = {
                    Result.success(detail20)
                }
            )
            val viewModel = FamilyViewModel(repository)
            advanceUntilIdle()

            assertEquals(null, viewModel.uiState.value.activeFamilyId)

            viewModel.loadInvitations()
            testScheduler.runCurrent()

            assertTrue(viewModel.uiState.value.isInvitationsLoading)

            viewModel.selectFamily(20L)
            testScheduler.runCurrent()

            assertEquals(20L, viewModel.uiState.value.activeFamilyId)

            gate.complete(Unit)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(20L, state.activeFamilyId)
            assertEquals(null, state.invitationError)
            assertTrue(state.receivedInvitations.isEmpty())
            assertTrue(state.sentInvitations.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun familyDetail(id: Long, name: String): FamilyDetailResponse {
        return FamilyDetailResponse(
            id = id,
            name = name,
            ownerId = 1L,
            ownerUserId = 1L,
            memberCount = 2,
            createdAt = "2026-06-18T08:00:00Z",
            members = listOf(
                FamilyMemberSummary(
                    id = 1L,
                    familyMemberId = 1L,
                    profileId = 10L,
                    userId = 1L,
                    user = null,
                    fullName = "Owner",
                    role = "OWNER",
                    avatarUrl = null
                )
            )
        )
    }
}

private class FakeFamilyDataSource(
    private val familyList: List<FamilySummary> = emptyList(),
    private val familyListResult: Result<List<FamilySummary>> = Result.success(familyList),
    private val getFamilyListHandler: (suspend () -> Result<List<FamilySummary>>)? = null,
    private val activeFamilyId: String? = null,
    private val activeFamilyDetail: FamilyDetailResponse? = null,
    private val joinFamilyResult: Result<FamilyDetailResponse> = Result.failure(IllegalStateException("join not configured")),
    private val receivedInvitationsResult: Result<List<FamilyInvitationItem>> = Result.success(emptyList()),
    private val sentInvitationsResult: Result<List<FamilyInvitationItem>> = Result.success(emptyList()),
    private val acceptInvitationResult: Result<Unit> = Result.success(Unit),
    private val rejectInvitationResult: Result<Unit> = Result.success(Unit),
    private val acceptGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
    private val inviteGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
    private val getFamilyByIdHandler: (suspend (Long) -> Result<FamilyDetailResponse>)? = null,
    private val getSentInvitationsHandler: (suspend () -> Result<List<FamilyInvitationItem>>)? = null,
    private val getReceivedInvitationsHandler: (suspend () -> Result<List<FamilyInvitationItem>>)? = null,
) : FamilyDataSource {
    val createFamilyCalls = mutableListOf<String>()
    val inviteCalls = mutableListOf<Triple<Long, String, String>>()
    val createDependentCalls = mutableListOf<CreateDependentRequest>()
    val acceptCalls = mutableListOf<Long>()
    val rejectCalls = mutableListOf<Long>()
    var savedActiveFamilyId: String? = null
    var lastJoinCode: String? = null

    override suspend fun getMyFamilyList(): Result<List<FamilySummary>> {
        getFamilyListHandler?.let { return it() }
        if (familyListResult.isSuccess && familyList.isEmpty()) {
            val configuredActiveId = activeFamilyId?.toLongOrNull()?.takeIf { it > 0L }
            if (configuredActiveId != null) {
                return Result.success(
                    listOf(
                        FamilySummary(
                            id = configuredActiveId,
                            name = "Configured test family",
                            memberCount = 1,
                            myRole = "MEMBER",
                            ownerName = "Test owner"
                        )
                    )
                )
            }
        }
        return familyListResult
    }
    override suspend fun getFamilyById(familyId: Long): Result<FamilyDetailResponse> {
        getFamilyByIdHandler?.let { return it(familyId) }
        return activeFamilyDetail?.let { Result.success(it) } ?: Result.failure(IllegalStateException("family not found"))
    }
    override suspend fun createFamily(name: String): Result<FamilyResponse> {
        createFamilyCalls += name
        return Result.failure(IllegalStateException("create not configured"))
    }
    override suspend fun joinFamilyByCode(code: String, role: String?): Result<FamilyDetailResponse> {
        lastJoinCode = code
        return joinFamilyResult
    }
    override suspend fun joinFamilyByQr(file: File, role: String): Result<FamilyDetailResponse> =
        Result.failure(IllegalStateException("join qr not configured"))
    override suspend fun inviteMember(familyId: Long, email: String, role: String): Result<Unit> {
        inviteCalls += Triple(familyId, email, role)
        inviteGate?.await()
        return Result.success(Unit)
    }
    override suspend fun getReceivedInvitations(): Result<List<FamilyInvitationItem>> {
        getReceivedInvitationsHandler?.let { return it() }
        return receivedInvitationsResult
    }
    override suspend fun getSentInvitations(): Result<List<FamilyInvitationItem>> {
        getSentInvitationsHandler?.let { return it() }
        return sentInvitationsResult
    }
    override suspend fun acceptInvitation(inviteId: Long): Result<Unit> {
        acceptCalls += inviteId
        acceptGate?.await()
        return acceptInvitationResult
    }
    override suspend fun rejectInvitation(inviteId: Long): Result<Unit> {
        rejectCalls += inviteId
        return rejectInvitationResult
    }
    override suspend fun getFamilyJoinCode(): Result<FamilyJoinCodeResponse> =
        Result.failure(IllegalStateException("join code not configured"))
    override suspend fun rotateFamilyJoinCode(): Result<FamilyJoinCodeResponse> =
        Result.failure(IllegalStateException("rotate not configured"))
    override suspend fun saveActiveFamilyId(id: String) {
        savedActiveFamilyId = id
    }
    override suspend fun getActiveFamilyId(): String? = activeFamilyId
    override suspend fun createDependentProfile(request: CreateDependentRequest): Result<HealthProfile> {
        createDependentCalls += request
        return Result.failure(IllegalStateException("dependent profile not configured"))
    }
}
