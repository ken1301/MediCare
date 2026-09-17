package com.example.medicare.feature.family.data.repository

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.PageResponse
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.feature.family.data.remote.FamilyApi
import com.example.medicare.feature.family.domain.model.FamilyInvitationItem
import com.example.medicare.feature.family.domain.model.FamilySummary
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class FamilyRepositoryPaginationTest {

    @Test
    fun invitations_fetchEveryPageInStableOrder() = runBlocking {
        val received = invitation(1L, "received-1")
        val receivedSecond = invitation(2L, "received-2")
        val sent = invitation(3L, "sent-1")
        val family = FamilySummary(10L, "Family 1", 1, "OWNER", "Owner")
        val familySecond = FamilySummary(11L, "Family 2", 2, "MEMBER", "Owner 2")
        val pageRequests = mutableListOf<String>()
        val api = familyApi { method, args ->
            when (method) {
                "getMyFamilyListPage" -> {
                    val page = args[0] as Int
                    pageRequests += "family:$page"
                    Response.success(
                        pageResponse(
                            if (page == 0) listOf(family) else listOf(familySecond),
                            page,
                            args[1] as Int,
                            2L,
                            2,
                            page == 1
                        )
                    )
                }
                "getReceivedInvitationsPage" -> {
                    val page = args[0] as Int
                    pageRequests += "received:$page"
                    Response.success(
                        pageResponse(
                            if (page == 0) listOf(received) else listOf(receivedSecond),
                            page,
                            args[1] as Int,
                            2L,
                            2,
                            page == 1
                        )
                    )
                }
                "getSentInvitationsPage" -> {
                    pageRequests += "sent:${args[0] as Int}"
                    Response.success(pageResponse(listOf(sent), args[0] as Int, args[1] as Int, 1L, 1, true))
                }
                else -> error("Unexpected FamilyApi method: $method")
            }
        }

        val repository = FamilyRepository(api, unusedSessionManager())

        assertEquals(Result.success(listOf(family, familySecond)), repository.getMyFamilyList())
        assertEquals(Result.success(listOf(received, receivedSecond)), repository.getReceivedInvitations())
        assertEquals(Result.success(listOf(sent)), repository.getSentInvitations())
        assertEquals(listOf("family:0", "family:1", "received:0", "received:1", "sent:0"), pageRequests)
    }

    private fun familyApi(
        handler: (method: String, args: Array<out Any?>) -> Any
    ): FamilyApi = Proxy.newProxyInstance(
        FamilyApi::class.java.classLoader,
        arrayOf(FamilyApi::class.java)
    ) { _, method, args -> handler(method.name, args ?: emptyArray()) } as FamilyApi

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

    private fun invitation(id: Long, name: String) = FamilyInvitationItem(
        inviteId = id,
        id = id,
        familyId = 10L,
        name = name,
        senderEmail = "sender@example.test",
        receiverEmail = "receiver@example.test",
        role = "MEMBER",
        status = "PENDING",
        createdAt = "2026-09-18T00:00:00Z"
    )

    private fun unusedSessionManager(): SecureSessionManager {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        return (unsafeField.get(null) as sun.misc.Unsafe)
            .allocateInstance(SecureSessionManager::class.java) as SecureSessionManager
    }
}
