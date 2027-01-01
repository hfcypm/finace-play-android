package io.finaceplay.sample.kotlinhost

import com.finaceplay.android.core.config.FrameworkConfig
import com.finaceplay.android.core.kernel.state.DataState
import com.finaceplay.android.core.network.core.NetworkRequest

/**
 * Compile-only consumer contract. The explicit nullable assignments are intentional:
 * strict Kotlin/JSpecify mode must not silently treat these Java values as non-null.
 */
object KotlinNullabilityContract {
    @JvmStatic
    fun inspect(state: DataState<String, String>, request: NetworkRequest): String? {
        val data: String? = state.data
        val failure: String? = state.failure
        val updatedAt: Long? = state.updatedAt
        val body: ByteArray? = request.body()
        val status: DataState.Status = state.status

        val config: FrameworkConfig = FrameworkConfig.builder().build()
        val logger: FrameworkConfig.Logger = config.logger()
        logger.log(FrameworkConfig.LogLevel.DEBUG, "KotlinHost", status.name, null)

        val nullableBodyRequest = NetworkRequest.builder("POST", "https://example.invalid")
            .body(null)
            .build()
        return data ?: failure ?: if (updatedAt == null || body == null) null else nullableBodyRequest.method()
    }
}
