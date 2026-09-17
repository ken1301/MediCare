package com.example.medicare.feature.health.data.remote

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.feature.health.domain.model.GrowthChartPointResponse
import com.example.medicare.feature.health.domain.model.GrowthRecordCreateRequest
import com.example.medicare.feature.health.domain.model.GrowthRecordResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface GrowthApi {
    @POST("/api/v1/health-profiles/{profileId}/growth-records")
    suspend fun addGrowthRecord(
        @Path("profileId") profileId: Long,
        @Body request: GrowthRecordCreateRequest
    ): Response<ApiResponse<GrowthRecordResponse>>

    @GET("/api/v1/health-profiles/{profileId}/growth-records")
    suspend fun getGrowthRecords(
        @Path("profileId") profileId: Long
    ): Response<ApiResponse<List<GrowthRecordResponse>>>

    @GET("/api/v1/health-profiles/{profileId}/growth-records")
    suspend fun getGrowthRecordsPage(
        @Path("profileId") profileId: Long,
        @retrofit2.http.Query("page") page: Int = 0,
        @retrofit2.http.Query("size") size: Int = 50
    ): Response<ApiResponse<PageResponse<GrowthRecordResponse>>>

    @GET("/api/v1/health-profiles/{profileId}/growth-chart")
    suspend fun getGrowthChart(
        @Path("profileId") profileId: Long
    ): Response<ApiResponse<List<GrowthChartPointResponse>>>

    @GET("/api/v1/health-profiles/{profileId}/growth-chart/v2")
    suspend fun getGrowthChartPage(
        @Path("profileId") profileId: Long,
        @retrofit2.http.Query("page") page: Int = 0,
        @retrofit2.http.Query("size") size: Int = 100
    ): Response<ApiResponse<PageResponse<GrowthChartPointResponse>>>
}
