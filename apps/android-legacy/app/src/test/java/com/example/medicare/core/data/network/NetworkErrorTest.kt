package com.example.medicare.core.data.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class NetworkErrorTest {

    private val defaultFallback = "Đã có lỗi xảy ra"

    @Test
    fun userMessage_preservesShortDomainMessage() {
        val shortDomainException = IllegalStateException("Tên gia đình đã tồn tại")
        assertEquals("Tên gia đình đã tồn tại", shortDomainException.userMessage(defaultFallback))

        val customException = RuntimeException("Mã xác thực không chính xác")
        assertEquals("Mã xác thực không chính xác", customException.userMessage(defaultFallback))
    }

    @Test
    fun userMessage_masksIOExceptionWithUrl() {
        val ioExceptionWithUrl = IOException("Failed to connect to http://api.medicare.com/v1/family")
        assertEquals(defaultFallback, ioExceptionWithUrl.userMessage(defaultFallback))

        val genericIoException = IOException("Socket closed")
        assertEquals(defaultFallback, genericIoException.userMessage(defaultFallback))
    }

    @Test
    fun userMessage_masksThrowableWithSqlOrException() {
        val sqlException = RuntimeException("SQL error: SELECT * FROM users WHERE id = 1")
        assertEquals(defaultFallback, sqlException.userMessage(defaultFallback))

        val npeException = IllegalStateException("java.lang.NullPointerException: null pointer in service")
        assertEquals(defaultFallback, npeException.userMessage(defaultFallback))

        val genericException = Exception("Internal Exception occurred in worker thread")
        assertEquals(defaultFallback, genericException.userMessage(defaultFallback))

        val stackTraceException = RuntimeException("Error at com.example.medicare.Main.run(Main.kt:42)")
        assertEquals(defaultFallback, stackTraceException.userMessage(defaultFallback))

        val blankException = RuntimeException("")
        assertEquals(defaultFallback, blankException.userMessage(defaultFallback))
    }

    @Test
    fun userMessage_httpExceptionFallbackPreservesStatusCodeWhenRequired() {
        val http500UnsafeResponse = Response.error<Any>(
            500,
            """{"error":"Internal Server Error: java.sql.SQLException: connection failure"}""".toResponseBody("application/json".toMediaType())
        )
        val http500UnsafeException = HttpException(http500UnsafeResponse)
        assertEquals("Tải dữ liệu thất bại (500)", http500UnsafeException.userMessage("Tải dữ liệu thất bại"))

        val http404EmptyResponse = Response.error<Any>(
            404,
            "".toResponseBody("application/json".toMediaType())
        )
        val http404EmptyException = HttpException(http404EmptyResponse)
        assertEquals("Không tìm thấy (404)", http404EmptyException.userMessage("Không tìm thấy"))

        val http400SafeResponse = Response.error<Any>(
            400,
            """{"message":"Số điện thoại đã được đăng ký"}""".toResponseBody("application/json".toMediaType())
        )
        val http400SafeException = HttpException(http400SafeResponse)
        assertEquals("Số điện thoại đã được đăng ký", http400SafeException.userMessage("Đăng ký thất bại"))
    }

    @Test
    fun errorMessage_returnsSafeEnvelopeAndHttpBodyMessage() {
        val safeEnvelopeResponse = Response.success(
            ApiResponse<String>(success = false, message = "Số điện thoại đã được đăng ký")
        )
        assertEquals("Số điện thoại đã được đăng ký", safeEnvelopeResponse.errorMessage(defaultFallback))

        val safeHttpBodyResponse = Response.error<Any>(
            400,
            """{"message":"Mã xác thực không chính xác"}""".toResponseBody("application/json".toMediaType())
        )
        assertEquals("Mã xác thực không chính xác", safeHttpBodyResponse.errorMessage(defaultFallback))
    }

    @Test
    fun errorMessage_masksUnsafeEnvelopeAndHttpBodyMessagesWithStatusCode() {
        val unsafeUrlEnvelopeResponse = Response.error<ApiResponse<String>>(
            500,
            """{"message":"Failed to connect to http://internal.api.com/v1"}""".toResponseBody("application/json".toMediaType())
        )
        assertEquals("Tải dữ liệu thất bại (500)", unsafeUrlEnvelopeResponse.errorMessage("Tải dữ liệu thất bại"))

        val unsafeSqlBodyResponse = Response.error<Any>(
            500,
            """{"error":"SQL syntax error in query SELECT * FROM users"}""".toResponseBody("application/json".toMediaType())
        )
        assertEquals("Tải dữ liệu thất bại (500)", unsafeSqlBodyResponse.errorMessage("Tải dữ liệu thất bại"))

        val unsafeInternalExceptionResponse = Response.error<Any>(
            502,
            """{"detail":"Internal Exception: java.lang.NullPointerException at com.example.Service.run(Service.kt:10)"}""".toResponseBody("application/json".toMediaType())
        )
        assertEquals("Lỗi máy chủ (502)", unsafeInternalExceptionResponse.errorMessage("Lỗi máy chủ"))
    }

    @Test
    fun apiResponseExtensions_maskUnsafeMessagesAndPreserveSafeMessages() {
        // requireData safe & unsafe
        val safeDataEnvelope = ApiResponse<String>(success = false, message = "Dữ liệu không hợp lệ")
        val ex1 = assertThrows(IllegalStateException::class.java) {
            safeDataEnvelope.requireData(defaultFallback)
        }
        assertEquals("Dữ liệu không hợp lệ", ex1.message)

        val unsafeUrlDataEnvelope = ApiResponse<String>(success = false, message = "Error calling http://db.local/data")
        val ex2 = assertThrows(IllegalStateException::class.java) {
            unsafeUrlDataEnvelope.requireData(defaultFallback)
        }
        assertEquals(defaultFallback, ex2.message)

        val nullDataUnsafeSqlEnvelope = ApiResponse<String>(success = true, data = null, message = "SQL query returned null")
        val ex3 = assertThrows(IllegalStateException::class.java) {
            nullDataUnsafeSqlEnvelope.requireData(defaultFallback, "Thiếu dữ liệu phản hồi")
        }
        assertEquals(defaultFallback, ex3.message)

        val nullDataNullMessageEnvelope = ApiResponse<String>(success = true, data = null, message = null)
        val ex3b = assertThrows(IllegalStateException::class.java) {
            nullDataNullMessageEnvelope.requireData(defaultFallback, "Thiếu dữ liệu phản hồi")
        }
        assertEquals("Thiếu dữ liệu phản hồi", ex3b.message)

        val nullDataBlankMessageEnvelope = ApiResponse<String>(success = true, data = null, message = "   ")
        val ex3c = assertThrows(IllegalStateException::class.java) {
            nullDataBlankMessageEnvelope.requireData(defaultFallback, "Thiếu dữ liệu phản hồi")
        }
        assertEquals("Thiếu dữ liệu phản hồi", ex3c.message)

        val nullDataSafeEnvelope = ApiResponse<String>(success = true, data = null, message = "Không tìm thấy hồ sơ")
        val ex4 = assertThrows(IllegalStateException::class.java) {
            nullDataSafeEnvelope.requireData(defaultFallback, "Thiếu dữ liệu phản hồi")
        }
        assertEquals("Không tìm thấy hồ sơ", ex4.message)

        val successEnvelope = ApiResponse(success = true, data = "Data OK")
        assertEquals("Data OK", successEnvelope.requireData(defaultFallback))

        // requireList safe & unsafe
        val safeListEnvelope = ApiResponse<List<String>>(success = false, message = "Không có quyền truy cập")
        val ex5 = assertThrows(IllegalStateException::class.java) {
            safeListEnvelope.requireList(defaultFallback)
        }
        assertEquals("Không có quyền truy cập", ex5.message)

        val unsafeExceptionListEnvelope = ApiResponse<List<String>>(success = false, message = "Internal Exception in service")
        val ex6 = assertThrows(IllegalStateException::class.java) {
            unsafeExceptionListEnvelope.requireList(defaultFallback)
        }
        assertEquals(defaultFallback, ex6.message)

        val successListEnvelope = ApiResponse(success = true, data = listOf("item1", "item2"))
        assertEquals(listOf("item1", "item2"), successListEnvelope.requireList(defaultFallback))

        // requireSuccess safe & unsafe
        val safeSuccessEnvelope = ApiResponse<Unit>(success = false, message = "Tài khoản bị khóa")
        val ex7 = assertThrows(IllegalStateException::class.java) {
            safeSuccessEnvelope.requireSuccess(defaultFallback)
        }
        assertEquals("Tài khoản bị khóa", ex7.message)

        val unsafeSqlSuccessEnvelope = ApiResponse<Unit>(success = false, message = "SQL error: syntax error near FROM")
        val ex8 = assertThrows(IllegalStateException::class.java) {
            unsafeSqlSuccessEnvelope.requireSuccess(defaultFallback)
        }
        assertEquals(defaultFallback, ex8.message)

        assertEquals(
            "Số điện thoại đã được đăng ký",
            safeServerMessage(
                """{"message":"Số điện thoại đã được đăng ký"}""",
                defaultFallback
            )
        )
        assertEquals(
            defaultFallback,
            safeServerMessage(
                """{"message":"Connection refused to http://internal.api"}""",
                defaultFallback
            )
        )

        val okSuccessEnvelope = ApiResponse<Unit>(success = true)
        okSuccessEnvelope.requireSuccess(defaultFallback)
    }

    @Test
    fun safeUserMessage_masksTechnicalOrOversizedSocketMessages() {
        val fallback = "Không thể gửi tin nhắn"

        assertEquals(fallback, safeUserMessage("Failed to connect to https://internal.api", fallback))
        assertEquals(fallback, safeUserMessage("x".repeat(241), fallback))
        assertEquals("Phiên tư vấn đang bị hạn chế.", safeUserMessage("  Phiên tư vấn đang bị hạn chế.  ", fallback))
    }
}
