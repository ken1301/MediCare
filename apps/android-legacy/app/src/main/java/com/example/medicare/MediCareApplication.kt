package com.example.medicare

import android.app.Application
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.data.network.NetworkStateMonitor
import com.example.medicare.feature.chat.data.remote.AiChatApi
import com.example.medicare.feature.chat.data.remote.ChatWebSocketClient
import com.example.medicare.feature.chat.data.repository.ChatRepository
import com.example.medicare.feature.admin.data.AdminApi
import com.example.medicare.feature.admin.data.repository.AdminRepository
import com.example.medicare.feature.booking.data.remote.BookingApi
import com.example.medicare.feature.booking.data.repository.BookingRepository
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.auth.data.remote.AuthApi
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.dashboard.data.remote.DashboardApi
import com.example.medicare.core.data.network.RetrofitClient
import com.example.medicare.feature.ekyc.data.remote.EkycApi
import com.example.medicare.feature.ekyc.data.repository.EkycRepository
import com.example.medicare.feature.medical.data.remote.MedicineApi
import com.example.medicare.feature.appointment.data.remote.AppointmentApi
import com.example.medicare.feature.notifications.data.remote.NotificationApi
import com.example.medicare.feature.doctor.data.remote.DoctorApi
import com.example.medicare.feature.doctor.data.repository.DoctorRepository

class MediCareApplication : Application() {
    lateinit var secureSessionManager: SecureSessionManager
    lateinit var authApi: AuthApi
    lateinit var dashboardApi: DashboardApi
    lateinit var vaccinationApi: com.example.medicare.feature.health.data.remote.VaccinationApi
    lateinit var growthApi: com.example.medicare.feature.health.data.remote.GrowthApi
    lateinit var communityRepository: CommunityRepository
    lateinit var familyApi: com.example.medicare.feature.family.data.remote.FamilyApi
    lateinit var familyRepository: com.example.medicare.feature.family.data.repository.FamilyRepository
    lateinit var chatRepository: ChatRepository
    lateinit var familyChatRepository: com.example.medicare.feature.chat.data.repository.FamilyChatRepository
    lateinit var ekycRepository: EkycRepository
    lateinit var medicineApi: MedicineApi
    lateinit var appointmentApi: AppointmentApi
    lateinit var notificationApi: NotificationApi
    lateinit var adminRepository: AdminRepository
    lateinit var doctorApi: DoctorApi
    lateinit var doctorRepository: DoctorRepository
    lateinit var bookingApi: BookingApi
    lateinit var bookingRepository: BookingRepository
    lateinit var aiChatApi: AiChatApi
    lateinit var networkStateMonitor: NetworkStateMonitor

    override fun onCreate() {
        super.onCreate()
        secureSessionManager = SecureSessionManager(this)
        networkStateMonitor = NetworkStateMonitor(this)
        val retrofit = RetrofitClient.create(secureSessionManager)
        val communityApi = retrofit.create(CommunityApi::class.java)
        val ekycApi = retrofit.create(EkycApi::class.java)
        val mediaApi = retrofit.create(MediaApi::class.java)
        authApi = retrofit.create(AuthApi::class.java)
        aiChatApi = retrofit.create(AiChatApi::class.java)
        dashboardApi = retrofit.create(DashboardApi::class.java)
        vaccinationApi = retrofit.create(com.example.medicare.feature.health.data.remote.VaccinationApi::class.java)
        growthApi = retrofit.create(com.example.medicare.feature.health.data.remote.GrowthApi::class.java)
        communityRepository = CommunityRepository(communityApi, mediaApi)
        familyApi = retrofit.create(com.example.medicare.feature.family.data.remote.FamilyApi::class.java)
        familyRepository = com.example.medicare.feature.family.data.repository.FamilyRepository(familyApi, secureSessionManager)
        chatRepository = ChatRepository(communityApi, ChatWebSocketClient(secureSessionManager), secureSessionManager)
        familyChatRepository = com.example.medicare.feature.chat.data.repository.FamilyChatRepository(
            familyApi,
            com.example.medicare.feature.chat.data.remote.FamilyChatWebSocketClient(secureSessionManager),
            secureSessionManager
        )
        ekycRepository = EkycRepository(ekycApi, mediaApi)
        medicineApi = retrofit.create(MedicineApi::class.java)
        appointmentApi = retrofit.create(AppointmentApi::class.java)
        notificationApi = retrofit.create(NotificationApi::class.java)
        val adminApi = retrofit.create(AdminApi::class.java)
        val bookingApi = retrofit.create(BookingApi::class.java)
        adminRepository = AdminRepository(adminApi)
        doctorApi = retrofit.create(DoctorApi::class.java)
        doctorRepository = DoctorRepository(doctorApi)
        bookingRepository = BookingRepository(bookingApi)

    }
}
