package com.example.medicare.feature.community.data.repository

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.core.data.network.MediaUploadResponse
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.community.domain.model.PageResponse
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class CommunityRepositoryPaginationTest {

    @Test
    fun discoverGroups_fetchesEveryPageInOrder() = runBlocking {
        val first = ChatGroup(id = 1L, name = "First")
        val second = ChatGroup(id = 2L, name = "Second")
        val api = Proxy.newProxyInstance(
            CommunityApi::class.java.classLoader,
            arrayOf(CommunityApi::class.java)
        ) { _, method, arguments ->
            when (method.name) {
                "discoverGroupsPage" -> {
                    val page = arguments!![1] as Int
                    val size = arguments[2] as Int
                    Response.success(
                        ApiResponse(
                            true,
                            PageResponse(
                                content = if (page == 0) listOf(first) else listOf(second),
                                page = page,
                                size = size,
                                totalElements = 2L,
                                totalPages = 2,
                                last = page == 1,
                            ),
                            "ok"
                        )
                    )
                }
                else -> error("Unexpected CommunityApi method: ${method.name}")
            }
        } as CommunityApi

        assertEquals(
            listOf(first, second),
            CommunityRepository(api, unusedMediaApi()).discoverGroups(null)
        )
    }

    private fun unusedMediaApi(): MediaApi = Proxy.newProxyInstance(
        MediaApi::class.java.classLoader,
        arrayOf(MediaApi::class.java)
    ) { _, method, _ ->
        when (method.name) {
            "upload" -> Response.success<ApiResponse<MediaUploadResponse>>(null)
            else -> error("Unexpected MediaApi method: ${method.name}")
        }
    } as MediaApi
}
