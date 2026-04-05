package com.loop.app.data.network

import android.util.Log
import com.google.gson.annotations.SerializedName
import com.loop.app.domain.model.PostMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Singleton

data class IpifyResponse(
    @SerializedName("ip") val ip: String
)

interface IpAddressService {
    @GET("/")
    suspend fun getIp(@Query("format") format: String = "json"): IpifyResponse
}

class PostMetadataInterceptor @Inject constructor() : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val taggedRequest = chain.request().newBuilder()
            .header("X-Loop-Platform", "android")
            .header("X-Loop-Timestamp", System.currentTimeMillis().toString())
            .build()
        Log.d("LoopPostInterceptor", "${taggedRequest.method} ${taggedRequest.url}")
        return chain.proceed(taggedRequest)
    }
}

@Singleton
class NetworkPostMetadataLogger @Inject constructor(
    private val ipAddressService: IpAddressService
) {
    suspend fun captureMetadata(): PostMetadata = withContext(Dispatchers.IO) {
        try {
            val ip = ipAddressService.getIp().ip
            PostMetadata(
                ipAddress = ip,
                createdAtEpochMillis = System.currentTimeMillis(),
                requestSource = "android-app"
            )
        } catch (error: Exception) {
            Log.w("LoopPostMetadata", "Falling back to placeholder IP", error)
            PostMetadata(
                ipAddress = "0.0.0.0",
                createdAtEpochMillis = System.currentTimeMillis(),
                requestSource = "android-app"
            )
        }
    }
}