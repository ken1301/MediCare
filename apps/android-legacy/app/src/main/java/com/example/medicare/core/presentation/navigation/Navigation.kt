package com.example.medicare.core.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.collectAsState
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import com.example.medicare.MediCareApplication
import com.example.medicare.core.data.storage.SessionEvent
import com.example.medicare.feature.admin.presentation.AdminMainScreen
import com.example.medicare.feature.auth.domain.model.AppRole
import com.example.medicare.feature.auth.presentation.LoginScreen
import com.example.medicare.feature.auth.presentation.GoogleAuthClient
import com.example.medicare.feature.auth.presentation.RegisterScreen
import com.example.medicare.feature.main.presentation.MainScreen
import com.example.medicare.feature.main.presentation.MainTabTarget
import com.example.medicare.feature.medical.presentation.AddMedicineScreen
import com.example.medicare.feature.medical.presentation.AddMedicineScheduleScreen
import com.example.medicare.feature.medical.presentation.MedicineScheduleScreen
import com.example.medicare.feature.medical.presentation.OcrScannerScreen
import com.example.medicare.feature.auth.presentation.AuthViewModel
import com.example.medicare.feature.auth.presentation.AuthViewModelFactory
import com.example.medicare.feature.auth.presentation.ForgotPasswordScreen
import com.example.medicare.feature.onboarding.presentation.OnboardingScreen
import com.example.medicare.feature.notifications.presentation.NotificationDestination
import com.example.medicare.feature.notifications.presentation.NotificationsCenterScreen
import com.example.medicare.feature.notifications.presentation.NotificationOpenResult
import com.example.medicare.feature.notifications.presentation.NotificationsCenterViewModel
import com.example.medicare.feature.notifications.presentation.NotificationsCenterViewModelFactory
import com.example.medicare.feature.notifications.presentation.resolveNotificationRouting
import com.example.medicare.feature.notifications.domain.model.NotificationItem
import com.example.medicare.feature.ekyc.presentation.DoctorVerificationScreen
import com.example.medicare.feature.profile.presentation.UserMedicalScreen
import com.example.medicare.feature.profile.presentation.UserMedicalViewModel
import com.example.medicare.feature.profile.presentation.UserMedicalViewModelFactory
import com.example.medicare.feature.profile.presentation.PolicyScreen
import com.example.medicare.feature.ekyc.presentation.EkycViewModel
import com.example.medicare.feature.ekyc.presentation.EkycViewModelFactory
import com.example.medicare.feature.dashboard.presentation.DashboardViewModel
import com.example.medicare.feature.dashboard.presentation.DashboardViewModelFactory
import com.example.medicare.feature.medical.presentation.MedicineViewModel
import com.example.medicare.feature.medical.presentation.MedicineViewModelFactory
import com.example.medicare.feature.chat.presentation.ChatScreen
import android.widget.Toast
import android.util.Log

import kotlinx.coroutines.launch

@Composable
fun MainNavigation() {
  val context = LocalContext.current
  val application = context.applicationContext as MediCareApplication
  val storedRole = application.secureSessionManager.getUserRole().toAppRole()
  val startDestination = remember {
    if (application.secureSessionManager.isOnboardingDone()) {
      if (application.secureSessionManager.getAccessToken()?.isNotBlank() == true) {
        val isComplete = application.secureSessionManager.isProfileComplete()
        if (!isComplete && storedRole != AppRole.ADMIN && storedRole != AppRole.DOCTOR) {
           ProfileSetup(application.secureSessionManager.getProfileId())
        } else {
           authenticatedRootFor(storedRole)
        }
      } else {
        Login
      }
    } else {
      Onboarding
    }
  }
  val backStack = rememberNavBackStack(startDestination)
  val scope = rememberCoroutineScope()
  var mainTabTarget by remember { mutableStateOf<MainTabTarget?>(null) }

  LaunchedEffect(application.secureSessionManager) {
    application.secureSessionManager.sessionEvents.collect { event ->
      when (event) {
        SessionEvent.Expired -> {
          mainTabTarget = null
          backStack.clear()
          backStack.add(Login)
          Toast.makeText(
            context,
            "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
            Toast.LENGTH_LONG,
          ).show()
        }
      }
    }
  }

  // Setup ViewModels using Context
  val authViewModel: AuthViewModel = viewModel(
    factory = AuthViewModelFactory(application.authApi, application.secureSessionManager)
  )
  val currentUserRole by authViewModel.currentUserRole.collectAsState()
  val vaccinationViewModel: com.example.medicare.feature.health.presentation.VaccinationViewModel = viewModel(
    factory = com.example.medicare.feature.health.presentation.VaccinationViewModelFactory(application.vaccinationApi)
  )
  val dashboardViewModel: DashboardViewModel = viewModel(
    factory = DashboardViewModelFactory(
      application.dashboardApi,
      application.authApi,
      application.familyRepository,
      application.secureSessionManager
    )
  )
  val medicineViewModel: MedicineViewModel = viewModel(
    factory = MedicineViewModelFactory(
      application.medicineApi,
      application.secureSessionManager
    )
  )

  fun closeNotificationsCenterIfVisible() {
    if (backStack.lastOrNull() == NotificationsCenter) {
      backStack.removeLastOrNull()
    }
  }

  fun routeToMainTab(target: MainTabTarget) {
    mainTabTarget = target
    closeNotificationsCenterIfVisible()
    if (backStack.lastOrNull() != MainDashboard) {
      backStack.add(MainDashboard)
    }
  }

  val openNotificationTarget: (NotificationItem) -> NotificationOpenResult = { notification ->
    val role = currentUserRole ?: application.secureSessionManager.getUserRole().toAppRole()
    val decision = resolveNotificationRouting(notification, role)

    if (decision.shouldRefreshUser) {
      authViewModel.refreshCurrentUser()
    }

    val handled = when (decision.destination) {
      NotificationDestination.DOCTOR_VERIFICATION -> {
        closeNotificationsCenterIfVisible()
        backStack.add(DoctorVerification)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.DOCTOR_WORKSPACE -> {
        closeNotificationsCenterIfVisible()
        backStack.add(DoctorWorkspace)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.PATIENT_BOOKINGS -> {
        closeNotificationsCenterIfVisible()
        backStack.add(PatientBookingCenter)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.GROUP_CHAT -> {
        val groupId = notification.referenceId
        if (groupId != null && groupId > 0L) {
          closeNotificationsCenterIfVisible()
          backStack.add(ChatRoom(groupId, "Nhóm"))
          NotificationOpenResult.OPENED
        } else {
          NotificationOpenResult.UNHANDLED
        }
      }
      NotificationDestination.GROUP_POST -> {
        val groupId = notification.referenceId
        if (groupId != null && groupId > 0L) {
          closeNotificationsCenterIfVisible()
          backStack.add(GroupPostDetail(groupId, "Nhóm"))
          NotificationOpenResult.OPENED
        } else {
          NotificationOpenResult.UNHANDLED
        }
      }
      NotificationDestination.FAMILY_TAB -> {
        routeToMainTab(MainTabTarget.FAMILY)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.MEDICINE_SCHEDULE -> {
        closeNotificationsCenterIfVisible()
        backStack.add(MedicineSchedule)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.HOME_TAB -> {
        routeToMainTab(MainTabTarget.HOME)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.PROFILE_TAB -> {
        routeToMainTab(MainTabTarget.PROFILE)
        NotificationOpenResult.OPENED
      }
      NotificationDestination.NONE -> {
        if (decision.consumeOnly) {
          val message = when (notification.referenceType?.uppercase()) {
            "ADMIN_USER_ROLE" -> "Quyền tài khoản của bạn đã được cập nhật"
            "ADMIN_USER_STATUS" -> "Trạng thái tài khoản của bạn đã được cập nhật"
            else -> "Thông báo đã được cập nhật"
          }
          Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
          NotificationOpenResult.CONSUMED
        } else {
          Toast.makeText(context, "Thông báo này chưa có màn hình mở trực tiếp", Toast.LENGTH_SHORT).show()
          NotificationOpenResult.UNHANDLED
        }
      }
    }
    if (handled == NotificationOpenResult.OPENED) {
      dashboardViewModel.fetchDashboard()
    }
    handled
  }

  LaunchedEffect(currentUserRole, application.secureSessionManager.getAccessToken()) {
    val token = application.secureSessionManager.getAccessToken()
    val currentTop = backStack.lastOrNull()
    if (token.isNullOrBlank()) return@LaunchedEffect

    val expectedRoot = authenticatedRootFor(currentUserRole)
    if (currentTop == MainDashboard && expectedRoot == AdminMain) {
      backStack.clear()
      backStack.add(AdminMain)
    } else if (currentTop == AdminMain && expectedRoot == MainDashboard) {
      backStack.clear()
      backStack.add(MainDashboard)
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Onboarding> {
          OnboardingScreen(
            onComplete = {
              scope.launch {
                application.secureSessionManager.completeOnboarding()
                backStack.clear()
                backStack.add(Login)
              }
            }
          )
        }
        entry<Login> {
          LoginScreen(
            viewModel = authViewModel,
            onNavigateToRegister = { backStack.add(Register) },
            onLoginSuccess = { 
                backStack.clear()
                val isComplete = application.secureSessionManager.isProfileComplete()
                if (!isComplete && authViewModel.currentUserRole.value != AppRole.ADMIN) {
                    backStack.add(ProfileSetup(application.secureSessionManager.getProfileId()))
                } else {
                    backStack.add(authenticatedRootFor(authViewModel.currentUserRole.value)) 
                }
            },
            onNavigateToForgotPassword = { backStack.add(ForgotPassword) }
          )
        }
        entry<Register> {
            RegisterScreen(
                viewModel = authViewModel,
                onNavigateToLogin = { backStack.removeLastOrNull() },
                onNavigateToPolicy = { backStack.add(Policy) }
            )
        }
        entry<ForgotPassword> {
            ForgotPasswordScreen(
                viewModel = authViewModel,
                onNavigateToLogin = { backStack.removeLastOrNull() }
            )
        }
        entry<ProfileSetup> {
            val key = it as ProfileSetup
            val setupViewModel: com.example.medicare.feature.auth.presentation.ProfileSetupViewModel = viewModel(
                factory = com.example.medicare.feature.auth.presentation.ProfileSetupViewModelFactory(
                    application.familyApi,
                    application.secureSessionManager,
                    key.profileId
                )
            )
            com.example.medicare.feature.auth.presentation.ProfileSetupScreen(
                viewModel = setupViewModel,
                userName = application.secureSessionManager.getUserName() ?: "",
                onSetupComplete = {
                    backStack.clear()
                    backStack.add(authenticatedRootFor(authViewModel.currentUserRole.value))
                }
            )
        }
        entry<MedicalAppointment> {
            val key = it as MedicalAppointment
            GuardedProfileRoute(
                profileId = key.profileId,
                onInvalid = { backStack.removeLastOrNull() }
            ) { validProfileId ->
                com.example.medicare.feature.appointment.presentation.AppointmentListScreen(
                    profileId = validProfileId,
                    onBack = { backStack.removeLastOrNull() },
                    onAddAppointment = { backStack.add(AddAppointment(validProfileId)) }
                )
            }
        }
        entry<AddAppointment> {
            val key = it as AddAppointment
            GuardedProfileRoute(
                profileId = key.profileId,
                onInvalid = { backStack.removeLastOrNull() }
            ) { validProfileId ->
                com.example.medicare.feature.appointment.presentation.AddAppointmentScreen(
                    profileId = validProfileId,
                    onBack = { backStack.removeLastOrNull() }
                )
            }
        }
        entry<VaccinationTracker> {
            val key = it as VaccinationTracker
            GuardedProfileRoute(
                profileId = key.profileId,
                onInvalid = { backStack.removeLastOrNull() }
            ) { validProfileId ->
                com.example.medicare.feature.health.presentation.VaccinationTrackerScreen(
                    profileId = validProfileId,
                    viewModel = vaccinationViewModel,
                    onNavigateBack = { backStack.removeLastOrNull() },
                    onAddVaccination = { profileId -> backStack.add(AddVaccinationSchedule(profileId = profileId)) },
                    onEditDose = { profileId, recordId, doseId ->
                        backStack.add(AddVaccinationSchedule(profileId = profileId, vaccineId = recordId, doseId = doseId))
                    }
                )
            }
        }
        entry<AddVaccinationSchedule> {
            val key = it as AddVaccinationSchedule
            GuardedProfileRoute(
                profileId = key.profileId,
                onInvalid = { backStack.removeLastOrNull() }
            ) { validProfileId ->
                com.example.medicare.feature.health.presentation.AddVaccinationScheduleScreen(
                    profileId = validProfileId,
                    vaccineId = key.vaccineId,
                    doseId = key.doseId,
                    viewModel = vaccinationViewModel,
                    onNavigateBack = { backStack.removeLastOrNull() }
                )
            }
        }
        entry<MainDashboard> {
          MainScreen(
              onItemClick = { backStack.add(it as NavKey) },
              onNavigateToAddMedicine = { backStack.add(AddMedicine) },
              onNavigateToMedicineSchedule = { backStack.add(MedicineSchedule) },
              onNavigateToAddMedicineSchedule = { backStack.add(AddMedicineSchedule) },
              onNavigateToOcrScanner = { backStack.add(OcrScanner) },
              onNavigateToAppointments = { profileId -> backStack.add(MedicalAppointment(profileId)) },
              onNavigateToVaccinations = { profileId -> backStack.add(VaccinationTracker(profileId)) },
              onNavigateToNotifications = { backStack.add(NotificationsCenter) },
              onNavigateToDoctorVerification = { backStack.add(DoctorVerification) },
              onNavigateToDoctorWorkspace = { backStack.add(DoctorWorkspace) },
              onNavigateToPatientBookingCenter = { backStack.add(PatientBookingCenter) },
              onNavigateToConsultationRoom = { bookingId -> backStack.add(ConsultationRoom(bookingId)) },
              onNavigateToPolicy = { backStack.add(Policy) },
              onNavigateToMedicalRecord = { profileId -> backStack.add(UserMedical(profileId)) },
              onNavigateToFamilyChat = { familyId, familyName, memberCount ->
                  backStack.add(FamilyChatRoom(familyId, familyName, memberCount))
              },
              onNavigateToDoctorProfile = { doctorId -> 
                  backStack.add(DoctorProfile(doctorId)) 
              },
              tabTarget = mainTabTarget,
              onTabTargetHandled = { mainTabTarget = null },
              onLogout = {
                scope.launch {
                      authViewModel.logout()
                      try {
                          GoogleAuthClient(application).signOut()
                      } catch (_: Exception) {
                          Log.w("MainNavigation", "Google sign-out failed")
                      }
                      backStack.clear()
                      backStack.add(Login)
                  }
              },
              authViewModel = authViewModel,
              dashboardViewModel = dashboardViewModel,
              medicineViewModel = medicineViewModel,
              modifier = Modifier
          )
        }
        entry<AdminMain> {
          val resolvedRole = currentUserRole ?: application.secureSessionManager.getUserRole().toAppRole()
          val token = application.secureSessionManager.getAccessToken()
          if (resolvedRole != AppRole.ADMIN) {
            LaunchedEffect(resolvedRole, token) {
              backStack.clear()
              backStack.add(if (token.isNullOrBlank()) Login else MainDashboard)
            }
          } else {
            AdminMainScreen(
              onLogout = {
                scope.launch {
                  authViewModel.logout()
                  try {
                      GoogleAuthClient(application).signOut()
                  } catch (_: Exception) {
                      Log.w("MainNavigation", "Google sign-out failed")
                  }
                  backStack.clear()
                  backStack.add(Login)
                }
              },
              onNavigateToGroupRequests = { backStack.add(AdminGroupRequests) }
            )
          }
        }
        entry<AddMedicine> {
          AddMedicineScreen(
            viewModel = medicineViewModel,
            onBack = { backStack.removeLastOrNull() },
            onOpenOcrScanner = { backStack.add(OcrScanner) }
          )
        }
        entry<MedicineSchedule> {
          MedicineScheduleScreen(
            onBack = { backStack.removeLastOrNull() },
            onAddSchedule = { backStack.add(AddMedicineSchedule) },
            viewModel = medicineViewModel
          )
        }
        entry<AddMedicineSchedule> {
          AddMedicineScheduleScreen(
            dashboardViewModel = dashboardViewModel,
            medicineViewModel = medicineViewModel,
            onBack = { backStack.removeLastOrNull() }
          )
        }
        entry<ChatRoom> {
          val key = it as ChatRoom
          ChatScreen(
            groupId = key.id,
            groupName = key.name,
            onBack = { backStack.removeLastOrNull() }
          )
        }
        entry<DoctorProfile> {
            val key = it as DoctorProfile
            com.example.medicare.feature.doctor.presentation.DoctorProfileScreen(
                doctorId = key.doctorId,
                onNavigateToConsultationRoom = { bookingId -> backStack.add(ConsultationRoom(bookingId)) },
                onNavigateToPatientBookingCenter = { backStack.add(PatientBookingCenter) },
                onBack = { backStack.removeLastOrNull() }
            )
        }
        
        entry<GroupPostDetail> {
          val key = it as GroupPostDetail
          com.example.medicare.feature.community.presentation.GroupPostDetailScreen(
            groupId = key.groupId,
            groupName = key.groupName,
            onBack = { backStack.removeLastOrNull() },
            onNavigateToCreatePost = { id -> backStack.add(CreateGroupPost(id)) },
            onNavigateToManageGroup = { id, name -> backStack.add(GroupGovernance(id, name)) },
            onNavigateToDoctorProfile = { doctorId -> backStack.add(DoctorProfile(doctorId)) }
          )
        }
        entry<CreateGroupPost> {
          val key = it as CreateGroupPost
          com.example.medicare.feature.community.presentation.CreateGroupPostScreen(
            groupId = key.groupId,
            onBack = { backStack.removeLastOrNull() },
            onPostSuccess = { backStack.removeLastOrNull() }
          )
        }
        entry<CreateGroupRequest> {
            com.example.medicare.feature.community.presentation.CreateGroupRequestScreen(
                onNavigateBack = { backStack.removeLastOrNull() }
            )
        }
        entry<GroupGovernance> {
            val key = it as GroupGovernance
            com.example.medicare.feature.community.presentation.GroupGovernanceScreen(
                groupId = key.groupId,
                groupName = key.groupName,
                onBack = { backStack.removeLastOrNull() }
            )
        }
        entry<AdminGroupRequests> {
            com.example.medicare.feature.admin.presentation.AdminGroupRequestsScreen(
                onNavigateBack = { backStack.removeLastOrNull() }
            )
        }
        entry<FamilyChatRoom> {
          val key = it as FamilyChatRoom
          com.example.medicare.feature.chat.presentation.FamilyChatPane(
            familyId = key.id,
            familyName = key.name,
            memberCount = key.memberCount,
            onBack = { backStack.removeLastOrNull() }
          )
        }
        entry<OcrScanner> {
          OcrScannerScreen(
            dashboardViewModel = dashboardViewModel,
            medicineViewModel = medicineViewModel,
            onBack = { backStack.removeLastOrNull() }
          )
        }
        entry<NotificationsCenter> {
            val viewModel: NotificationsCenterViewModel = viewModel(
                factory = NotificationsCenterViewModelFactory(application.notificationApi)
            )
            NotificationsCenterScreen(
                profileId = null,
                viewModel = viewModel,
                onBack = {
                    dashboardViewModel.fetchDashboard()
                    backStack.removeLastOrNull()
                },
                onOpenNotification = openNotificationTarget
            )
        }
        entry<DoctorVerification> {
            val viewModel: EkycViewModel = viewModel(
                factory = EkycViewModelFactory(application.ekycRepository)
            )
            LaunchedEffect(Unit) {
                authViewModel.refreshCurrentUser()
            }
            DoctorVerificationScreen(
                viewModel = viewModel,
                onBack = { backStack.removeLastOrNull() }
            )
        }
        entry<UserMedical> {
            val key = it as UserMedical
            val viewModel: UserMedicalViewModel = viewModel(
                factory = UserMedicalViewModelFactory(application.familyRepository, application.growthApi)
            )
            GuardedProfileRoute(
                profileId = key.profileId,
                onInvalid = { backStack.removeLastOrNull() }
            ) { validProfileId ->
                UserMedicalScreen(
                    profileId = validProfileId,
                    viewModel = viewModel,
                    onBack = { backStack.removeLastOrNull() },
                    onNavigateToMedicineSchedule = { backStack.add(MedicineSchedule) },
                    onNavigateToAppointmentList = { backStack.add(MedicalAppointment(validProfileId)) },
                    onNavigateToVaccinationTracker = { backStack.add(VaccinationTracker(validProfileId)) }
                )
            }
        }
        entry<Policy> {
            PolicyScreen(
                onBack = { backStack.removeLastOrNull() }
            )
        }
        entry<DoctorWorkspace> {
            com.example.medicare.feature.booking.presentation.doctorworkspace.DoctorWorkspaceScreen(
                onBack = { backStack.removeLastOrNull() },
                onNavigateToConsultationRoom = { bookingId -> backStack.add(ConsultationRoom(bookingId)) }
            )
        }
        entry<PatientBookingCenter> {
            com.example.medicare.feature.booking.presentation.patient.PatientBookingCenterScreen(
                onBack = { backStack.removeLastOrNull() },
                onNavigateToConsultationRoom = { bookingId -> backStack.add(ConsultationRoom(bookingId)) },
                onNavigateToAppointments = { profileId -> backStack.add(MedicalAppointment(profileId)) }
            )
        }
        entry<ConsultationRoom> { args ->
            val viewModel: com.example.medicare.feature.booking.presentation.consultation.ConsultationRoomViewModel = viewModel(
                factory = com.example.medicare.feature.booking.presentation.consultation.ConsultationRoomViewModelFactory(
                    repository = application.bookingRepository,
                    webSocketClient = com.example.medicare.feature.booking.data.remote.ConsultationWebSocketClient(application.secureSessionManager),
                    networkStateProvider = application.networkStateMonitor
                )
            )
            com.example.medicare.feature.booking.presentation.consultation.ConsultationRoomScreen(
                bookingId = args.bookingId,
                viewModel = viewModel,
                onBack = { backStack.removeLastOrNull() }
            )
        }
      },
  )
}

private fun authenticatedRootFor(role: AppRole?): NavKey {
  return if (role == AppRole.ADMIN) AdminMain else MainDashboard
}

@Composable
private fun GuardedProfileRoute(
  profileId: Long,
  onInvalid: () -> Unit,
  content: @Composable (Long) -> Unit
) {
  val context = LocalContext.current
  val validProfileId = profileId.validHealthProfileIdOrNull()
  if (validProfileId != null) {
    content(validProfileId)
  } else {
    LaunchedEffect(profileId) {
      Toast.makeText(context, MISSING_HEALTH_PROFILE_MESSAGE, Toast.LENGTH_SHORT).show()
      onInvalid()
    }
  }
}

private fun String?.toAppRole(): AppRole? {
  val normalized = this?.trim()?.removePrefix("ROLE_")?.uppercase() ?: return null
  return AppRole.entries.firstOrNull { it.name == normalized }
}
