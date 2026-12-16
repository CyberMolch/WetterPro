package de.wetterpro.android.data.remote

import android.content.Context
import de.wetterpro.android.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Cache
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.io.File
import java.util.concurrent.TimeUnit

/** Einheitlicher Zugriff auf alle Dienste. Jeder Endpunkt ist öffentlich dokumentiert und benötigt keinen Schlüssel. */
interface Api {
    @GET suspend fun json(@Url url: String, @QueryMap q: Map<String, String> = emptyMap()): JsonObject
    @GET suspend fun element(@Url url: String, @QueryMap q: Map<String, String> = emptyMap()): kotlinx.serialization.json.JsonElement
    @Streaming @GET suspend fun raw(@Url url: String, @QueryMap q: Map<String, String> = emptyMap()): ResponseBody
    @GET suspend fun status(@Url url: String, @Query("_") x: String? = null): Response<ResponseBody>
}

class Http(context: Context) {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true; encodeDefaults = false }

    /** OkHttp beachtet Expires/Last-Modified (Vorgabe von MET Norway) über den Platten-Cache. */
    val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 30L * 1024 * 1024))
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS)
        .addInterceptor { c -> val r = c.request().newBuilder().header("User-Agent", USER_AGENT).build()
            // Abgerissene Verbindungen einmal still wiederholen (nur lesende Abrufe)
            try { c.proceed(r) } catch (e: java.io.IOException) { if (c.call().isCanceled() || e is java.net.UnknownHostException || e is java.net.ConnectException) throw e; Thread.sleep(400); c.proceed(r) } }
        .build()

    val api: Api = Retrofit.Builder().baseUrl("https://api.open-meteo.com/").client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build().create(Api::class.java)

    companion object { val USER_AGENT = "WetterPro/${BuildConfig.VERSION_NAME} ${BuildConfig.CONTACT}" }
}
