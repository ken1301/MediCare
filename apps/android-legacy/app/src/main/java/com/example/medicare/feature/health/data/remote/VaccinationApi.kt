package com.example.medicare.feature.health.data.remote

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.health.domain.model.AdministerDoseRequest
import com.example.medicare.feature.health.domain.model.CreateVaccinationRequest
import com.example.medicare.feature.health.domain.model.VaccinationRecordResponse
import com.example.medicare.feature.health.domain.model.UpdateScheduledDoseRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface VaccinationApi {
    @GET("/api/v1/health-profiles/{profileId}/vaccinations")
    suspend fun getVaccinations(
        @Path("profileId") profileId: Long
    ): Response<ApiResponse<List<VaccinationRecordResponse>>>

    @GET("/api/v1/health-profiles/{profileId}/vaccinations/v2")
    suspend fun getVaccinationsPage(
        @Path("profileId") profileId: Long,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 50
    ): Response<ApiResponse<PageResponse<VaccinationRecordResponse>>>

    @POST("/api/v1/health-profiles/{profileId}/vaccinations")
    suspend fun createVaccinationPlan(
        @Path("profileId") profileId: Long,
        @Body request: CreateVaccinationRequest
    ): Response<ApiResponse<VaccinationRecordResponse>>

    @PUT("/api/v1/vaccination-doses/{doseId}")
    suspend fun updateScheduledDose(
        @Path("doseId") doseId: Long,
        @Body request: UpdateScheduledDoseRequest
    ): Response<ApiResponse<VaccinationRecordResponse>>

    @PUT("/api/v1/vaccination-doses/{doseId}/administer")
    suspend fun administerDose(
        @Path("doseId") doseId: Long,
        @Body request: AdministerDoseRequest
    ): Response<ApiResponse<VaccinationRecordResponse>>
}
