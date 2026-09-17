package com.example.medicare.feature.family.data.repository

import com.example.medicare.feature.family.domain.model.*
import com.example.medicare.feature.family.data.remote.FamilyApi
import com.example.medicare.core.data.network.errorMessage
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.network.requireData
import com.example.medicare.core.data.network.requireList
import com.example.medicare.core.data.network.requireSuccess
import com.example.medicare.core.data.network.userException
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.family.domain.port.FamilyDataSource
import com.example.medicare.feature.profile.domain.port.MedicalProfileDataSource
import com.example.medicare.model.EmergencyContact
import com.example.medicare.model.HealthProfile
import com.example.medicare.model.MedicalCondition
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

internal fun Long?.requireValidProfileId(message: String): Long =
    this?.takeIf { it > 0L } ?: throw IllegalStateException(message)

internal fun Long.requireValidFamilyId(message: String): Long =
    takeIf { it > 0L } ?: throw IllegalStateException(message)

class FamilyRepository(
    private val familyApi: FamilyApi,
    private val dataStoreManager: SecureSessionManager
) : FamilyDataSource, MedicalProfileDataSource {
    override suspend fun getMyFamilyList(): Result<List<FamilySummary>> {
        return try {
            val families = fetchAllPages(FAMILY_PAGE_SIZE) { page, size ->
                familyApi.getMyFamilyListPage(page, size)
                    .requireData("Không thể tải danh sách gia đình")
            }
            families.forEach { it.id.requireValidFamilyId("Family response is missing a valid id") }
            Result.success(families)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFamilyById(familyId: Long): Result<FamilyDetailResponse> {
        return try {
            familyId.requireValidFamilyId("Family id must be positive")
            val response = familyApi.getFamilyById(familyId)
            val family = response.requireData("Không thể tải thông tin gia đình").also {
                it.id.requireValidFamilyId("Family response is missing a valid id")
            }
            Result.success(family.normalized())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    override suspend fun getFamilyProfile(profileId: Long): Result<HealthProfile> {
        return try {
            profileId.requireValidProfileId("Profile id must be positive")
            val response = familyApi.getFamilyProfile(profileId)
            val raw = response.requireData("Không thể tải hồ sơ sức khỏe")
            val bmiValue = if (raw.weight != null && raw.height != null && raw.height > 0) {
                val heightM = raw.height / 100f
                raw.weight / (heightM * heightM)
            } else null

            // Parse conditions
            val conditionsList = mutableListOf<MedicalCondition>()
            if (!raw.chronicDiseases.isNullOrEmpty()) {
                raw.chronicDiseases.split(";").forEach {
                    if (it.isNotBlank()) conditionsList.add(MedicalCondition(it.trim(), "Theo dõi định kỳ"))
                }
            }

            // Parse allergies
            val allergiesList = if (!raw.allergies.isNullOrEmpty()) {
                raw.allergies.split(",").map { it.trim() }.filter { it.isNotBlank() }
            } else emptyList()

            // Calculate Age
            val calcAge = calculateAge(raw.dateOfBirth)
            
            val profileId = raw.id.requireValidProfileId("Profile response is missing a valid id")

            val profile = HealthProfile(
                id = profileId,
                name = raw.fullName,
                role = raw.relationship.orEmpty(),
                age = calcAge,
                dateOfBirth = raw.dateOfBirth,
                gender = raw.gender,
                location = null,
                avatarUrl = raw.avatarUrl,
                isVerified = true,
                bloodType = raw.bloodType,
                allergies = allergiesList,
                height = raw.height,
                weight = raw.weight,
                bmi = bmiValue,
                medicalHistory = conditionsList,
                emergencyContact = if (!raw.emergencyContactName.isNullOrBlank() || !raw.emergencyContactPhone.isNullOrBlank()) {
                    EmergencyContact(
                        name = raw.emergencyContactName.orEmpty(),
                        phone = raw.emergencyContactPhone.orEmpty(),
                        relation = ""
                    )
                } else null
            )
            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMyHealthProfile(): Result<HealthProfile> {
        return try {
            val response = familyApi.getMyHealthProfile()
            val raw = response.requireData("Không thể tải hồ sơ cá nhân")
            val bmiValue = if (raw.weight != null && raw.height != null && raw.height > 0) {
                val heightM = raw.height / 100f
                raw.weight / (heightM * heightM)
            } else null

            val conditionsList = mutableListOf<MedicalCondition>()
            if (!raw.chronicDiseases.isNullOrEmpty()) {
                raw.chronicDiseases.split(";").forEach {
                    if (it.isNotBlank()) conditionsList.add(MedicalCondition(it.trim(), "Theo dõi định kỳ"))
                }
            }

            val allergiesList = if (!raw.allergies.isNullOrEmpty()) {
                raw.allergies.split(",").map { it.trim() }.filter { it.isNotBlank() }
            } else emptyList()

            val calcAge = calculateAge(raw.dateOfBirth)
            
            val profileId = raw.id.requireValidProfileId("Profile response is missing a valid id")

            val profile = HealthProfile(
                id = profileId,
                name = raw.fullName ?: "Không rõ",
                role = raw.relationship.orEmpty(),
                age = calcAge,
                dateOfBirth = raw.dateOfBirth,
                gender = raw.gender,
                location = null,
                avatarUrl = raw.avatarUrl,
                isVerified = true,
                bloodType = raw.bloodType,
                allergies = allergiesList,
                height = raw.height,
                weight = raw.weight,
                bmi = bmiValue,
                medicalHistory = conditionsList,
                emergencyContact = if (!raw.emergencyContactName.isNullOrBlank() || !raw.emergencyContactPhone.isNullOrBlank()) {
                    EmergencyContact(
                        name = raw.emergencyContactName.orEmpty(),
                        phone = raw.emergencyContactPhone.orEmpty(),
                        relation = ""
                    )
                } else null
            )
            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFamily(name: String): Result<FamilyResponse> {
        return try {
            val request = CreateFamilyRequest(name)
            val response = familyApi.createFamily(request)
            val family = response.requireData("Không thể tạo gia đình").also {
                it.id.requireValidFamilyId("Family response is missing a valid id")
            }
            Result.success(family)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    override suspend fun createDependentProfile(request: CreateDependentRequest): Result<HealthProfile> {
        return try {
            val response = familyApi.createDependentProfile(request)
            val raw = response.requireData("Không thể tạo hồ sơ người phụ thuộc")
            
            // Map RawHealthProfileResponse to HealthProfile
            val bmiValue = if (raw.weight != null && raw.height != null && raw.height > 0) {
                val heightM = raw.height / 100f
                raw.weight / (heightM * heightM)
            } else null

            val conditionsList = mutableListOf<MedicalCondition>()
            if (!raw.allergies.isNullOrBlank()) {
                conditionsList.add(MedicalCondition("Dị ứng", raw.allergies))
            }
            if (!raw.chronicDiseases.isNullOrBlank()) {
                conditionsList.add(MedicalCondition("Bệnh mãn tính", raw.chronicDiseases))
            }

            val profileId = raw.id.requireValidProfileId(
                "Dependent profile response is missing a valid id"
            )
            val profile = HealthProfile(
                id = profileId,
                name = raw.fullName,
                role = raw.relationship ?: "Thành viên",
                age = raw.dateOfBirth?.let { calculateAge(it) },
                dateOfBirth = raw.dateOfBirth,
                gender = raw.gender,
                location = null,
                avatarUrl = raw.avatarUrl,
                isVerified = true,
                bloodType = raw.bloodType,
                allergies = if (!raw.allergies.isNullOrBlank()) listOf(raw.allergies) else emptyList(),
                height = raw.height?.toFloat(),
                weight = raw.weight?.toFloat(),
                bmi = bmiValue?.toFloat(),
                medicalHistory = conditionsList,
                emergencyContact = null
            )
            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun joinFamilyByCode(code: String, role: String?): Result<FamilyDetailResponse> {
        return try {
            val response = familyApi.joinFamilyByCode(JoinFamilyByCodeRequest(code, role))
            val family = response.requireData("Không thể tham gia gia đình").also {
                it.id.requireValidFamilyId("Family response is missing a valid id")
            }
            Result.success(family)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    override suspend fun joinFamilyByQr(file: File, role: String): Result<FamilyDetailResponse> {
        return try {
            val reqFile = file.asRequestBody("image/*".toMediaTypeOrNull())
            val imagePart = MultipartBody.Part.createFormData("image", file.name, reqFile)
            val response = familyApi.joinFamilyByQr(imagePart, role)
            val family = response.requireData("Không thể tham gia gia đình bằng QR").also {
                it.id.requireValidFamilyId("Family response is missing a valid id")
            }
            Result.success(family)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    override suspend fun inviteMember(familyId: Long, email: String, role: String): Result<Unit> {
        return try {
            val response = familyApi.inviteMember(familyId, InviteMemberRequest(email, role))
            response.requireSuccess("Không thể gửi lời mời")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getReceivedInvitations(): Result<List<FamilyInvitationItem>> {
        return try {
            Result.success(fetchAllPages(INVITATION_PAGE_SIZE) { page, size ->
                familyApi.getReceivedInvitationsPage(page, size)
                    .requireData("Không thể tải lời mời đã nhận")
            })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getSentInvitations(): Result<List<FamilyInvitationItem>> {
        return try {
            Result.success(fetchAllPages(INVITATION_PAGE_SIZE) { page, size ->
                familyApi.getSentInvitationsPage(page, size)
                    .requireData("Không thể tải lời mời đã gửi")
            })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun acceptInvitation(inviteId: Long): Result<Unit> {
        return try {
            val response = familyApi.updateInvitationStatus(inviteId, UpdateInvitationRequest("ACCEPTED"))
            response.requireSuccess("Không thể chấp nhận lời mời")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rejectInvitation(inviteId: Long): Result<Unit> {
        return try {
            val response = familyApi.updateInvitationStatus(inviteId, UpdateInvitationRequest("REJECTED"))
            response.requireSuccess("Không thể từ chối lời mời")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFamilyJoinCode(): Result<FamilyJoinCodeResponse> {
        return try {
            val response = familyApi.getFamilyJoinCode()
            val code = response.requireData("Không thể tải mã gia đình").also {
                it.id.requireValidFamilyId("Family join-code response is missing a valid id")
            }
            Result.success(code)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rotateFamilyJoinCode(): Result<FamilyJoinCodeResponse> {
        return try {
            val response = familyApi.rotateFamilyJoinCode()
            val code = response.requireData("Không thể tạo lại mã gia đình").also {
                it.id.requireValidFamilyId("Family join-code response is missing a valid id")
            }
            Result.success(code)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveActiveFamilyId(id: String) {
        dataStoreManager.saveFamilyId(id)
    }

    override suspend fun getActiveFamilyId(): String? {
        return dataStoreManager.familyIdFlow.first()
    }

    override suspend fun updateProfile(
        profileId: Long,
        fullName: String,
        birthday: String?,
        gender: String?,
        relationship: String,
        height: Double?,
        weight: Double?,
        bloodType: String?,
        allergy: String?,
        medicalHistory: String?,
        emergencyContactName: String?,
        emergencyContactPhone: String?
    ): Result<Unit> {
        return try {
            val response = familyApi.updateFullProfile(
                profileId,
                UpdateFullProfileRequest(
                    fullName = fullName,
                    dateOfBirth = birthday.orEmpty(),
                    gender = gender.orEmpty(),
                    relationship = relationship,
                    height = height,
                    weight = weight,
                    bloodType = bloodType,
                    allergies = allergy,
                    chronicDiseases = medicalHistory,
                    emergencyContactName = emergencyContactName,
                    emergencyContactPhone = emergencyContactPhone
                )
            )
            if (!response.isSuccessful) {
                return Result.failure(Exception(response.errorMessage("Không thể cập nhật hồ sơ")))
            }
            runCatching {
                response.body().requireSuccess("Không thể cập nhật hồ sơ")
            }.onFailure { return Result.failure(it.userException("Không thể cập nhật hồ sơ")) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadAvatar(file: java.io.File): Result<String> {
        return try {
            val mimeType = java.net.URLConnection.guessContentTypeFromName(file.name) ?: "image/jpeg"
            val reqFile = file.asRequestBody(mimeType.toMediaTypeOrNull())
            val imagePart = okhttp3.MultipartBody.Part.createFormData("file", file.name, reqFile)
            val response = familyApi.uploadMedia(imagePart, "avatar")
            val data = response.requireData("Không thể tải ảnh lên server")
            Result.success(data.url)
        } catch(e: Exception) {
            Result.failure(e)
        }
    }

    private fun calculateAge(dob: String?): Int? {
        if (dob.isNullOrBlank()) return null
        return try {
            val birthDate = java.time.LocalDate.parse(dob)
            val today = LocalDate.now(BUSINESS_ZONE)
            java.time.Period.between(birthDate, today).years
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun <T> fetchAllPages(
        pageSize: Int,
        load: suspend (page: Int, size: Int) -> PageResponse<T>
    ): List<T> {
        val allItems = mutableListOf<T>()
        var requestedPage = 0

        repeat(MAX_INVITATION_PAGE_REQUESTS) {
            val response = load(requestedPage, pageSize)
            allItems += response.content
            if (response.last) return allItems

            val nextPage = response.page + 1
            if (
                nextPage <= requestedPage ||
                response.content.isEmpty() ||
                (response.totalPages > 0 && nextPage >= response.totalPages)
            ) {
                throw IllegalStateException("Phản hồi phân trang không hợp lệ")
            }
            requestedPage = nextPage
        }

        throw IllegalStateException("Danh sách phân trang vượt quá giới hạn an toàn")
    }

}

private const val INVITATION_PAGE_SIZE = 30
private const val FAMILY_PAGE_SIZE = 30
private const val MAX_INVITATION_PAGE_REQUESTS = 1000

internal fun FamilyDetailResponse.normalized(): FamilyDetailResponse {
    val normalizedMembers = members.map { member ->
        member.copy(
            familyMemberId = member.familyMemberId?.takeIf { it > 0L }
                ?: member.id?.takeIf { it > 0L },
            profileId = member.profileId?.takeIf { it > 0L },
            userId = (member.userId ?: member.user?.id)?.takeIf { it > 0L }
        )
    }
    return copy(
        memberCount = if (memberCount > 0) memberCount else normalizedMembers.size,
        members = normalizedMembers
    )
}
