package com.example.medicare.core.data.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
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
}
