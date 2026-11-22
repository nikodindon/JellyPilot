package fr.jellypilot.app.core.network

import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.core.common.DefaultDispatcher
import fr.jellypilot.app.core.common.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class JellyfinOkHttp

private const val CONNECT_TIMEOUT_SECONDS = 12L
private const val READ_TIMEOUT_SECONDS = 30L
private const val CALL_TIMEOUT_SECONDS = 45L

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    @JellyfinOkHttp
    fun provideOkHttpClient(): OkHttpClient {
        val logging =
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
                redactHeader("Authorization")
                redactHeader("Cookie")
            }
        return OkHttpClient
            .Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        @JellyfinOkHttp okHttpClient: OkHttpClient,
        authInterceptor: JellyfinAuthInterceptor,
    ): ImageLoader {
        val client =
            okHttpClient
                .newBuilder()
                .addInterceptor(authInterceptor)
                .build()
        return ImageLoader
            .Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .crossfade(true)
            .build()
    }

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}

/** Adds the MediaBrowser Authorization header to image requests targeting the active server. */
@Singleton
class JellyfinAuthInterceptor
    @javax.inject.Inject
    constructor(
        private val sessionManager: fr.jellypilot.app.core.security.SessionManager,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val session = sessionManager.current()
            val request = chain.request()
            if (session == null || !ImageUrls.belongsToServer(request.url.toString(), session.serverUrl)) {
                return chain.proceed(request)
            }
            val header = ImageUrls.authHeader(session.token, session.deviceId, Build.MODEL ?: "Android device")
            return chain.proceed(request.newBuilder().header("Authorization", header).build())
        }
    }
