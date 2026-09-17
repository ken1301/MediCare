package com.example.medicare.feature.community.data.repository

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.community.domain.model.Article
import com.example.medicare.feature.community.domain.model.ArticleComment
import com.example.medicare.feature.community.domain.model.GroupMember
import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.PageResponse
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class CommunityContentPaginationTest {

    @Test
    fun posts_fetchesEveryPageInOrder() = runBlocking {
        val first = post(1L)
        val second = post(2L)
        val api = communityApi { method, args ->
            assertEquals("posts", method)
            val page = args[1] as Int
            Response.success(pageResponse(if (page == 0) listOf(first) else listOf(second), page, args[2] as Int, 2L, 2, page == 1))
        }

        assertEquals(listOf(first, second), CommunityRepository(api, unusedMediaApi()).posts(10L))
    }

    @Test
    fun articlesAndComments_fetchEveryPage() = runBlocking {
        val article = Article(id = 1L, title = "Title", content = "Content")
        val comment = ArticleComment(id = 2L, articleId = 1L, content = "Comment")
        val api = communityApi { method, args ->
            when (method) {
                "getArticlesPage" -> Response.success(
                    pageResponse(listOf(article), args[0] as Int, args[1] as Int, 1L, 1, true)
                )
                "getArticleCommentsPage" -> {
                    val page = args[1] as Int
                    Response.success(
                        pageResponse(if (page == 0) listOf(comment) else emptyList(), page, args[2] as Int, 1L, 2, page == 1)
                    )
                }
                else -> error("Unexpected CommunityApi method: $method")
            }
        }

        val repository = CommunityRepository(api, unusedMediaApi())
        assertEquals(listOf(article), repository.getArticles())
        assertEquals(listOf(comment), repository.getArticleComments(1L))
    }

    @Test
    fun members_fetchesEveryPageInOrder() = runBlocking {
        val first = GroupMember(1L, "First", null, "MEMBER", "2026-09-18T00:00:00Z")
        val second = GroupMember(2L, "Second", null, "MEMBER", "2026-09-18T00:00:01Z")
        val api = communityApi { method, args ->
            assertEquals("getMembersPage", method)
            val page = args[1] as Int
            Response.success(pageResponse(if (page == 0) listOf(first) else listOf(second), page, args[2] as Int, 2L, 2, page == 1))
        }

        assertEquals(listOf(first, second), CommunityRepository(api, unusedMediaApi()).getMembers(10L))
    }

    private fun communityApi(
        handler: (method: String, args: Array<out Any?>) -> Any
    ): CommunityApi = Proxy.newProxyInstance(
        CommunityApi::class.java.classLoader,
        arrayOf(CommunityApi::class.java)
    ) { _, method, args -> handler(method.name, args ?: emptyArray()) } as CommunityApi

    private fun <T> pageResponse(
        content: List<T>,
        page: Int,
        size: Int,
        totalElements: Long,
        totalPages: Int,
        last: Boolean
    ) = ApiResponse(
        success = true,
        data = PageResponse(content, page, size, totalElements, totalPages, last),
        message = "ok"
    )

    private fun unusedMediaApi(): MediaApi = Proxy.newProxyInstance(
        MediaApi::class.java.classLoader,
        arrayOf(MediaApi::class.java)
    ) { _, method, _ -> error("Unexpected MediaApi method: ${method.name}") } as MediaApi

    private fun post(id: Long) = GroupPost(id = id, socialGroupId = 10L, content = "Post $id")
}
