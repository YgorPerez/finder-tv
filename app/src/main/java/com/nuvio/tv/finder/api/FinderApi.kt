package com.nuvio.tv.finder.api

import com.nuvio.tv.finder.watch.Viewing
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class FinderFilm(
    val id: String,
    val title: String,
    val year: Int? = null,
    val poster: String? = null,
    val originalTitle: String? = null,
    val runtimeMinutes: Int? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val imdbRating: Double? = null,
    /** `film` or `show`. The shelves only carry films today; a show opens its details to resume. */
    val kind: String = "film",
    @Transient val session: String? = null
)

@JsonClass(generateAdapter = true)
data class FinderProfile(
    val person: String,
    val name: String,
    val avatar: Avatar,
    val playbackProfile: PlaybackProfile
)

@JsonClass(generateAdapter = true)
data class Avatar(val initial: String, val color: Int)

/** A Pessoa's Perfil de reprodução (filmes #1811). Languages are the Finder's codes (`pt-BR`, `en`...). */
@JsonClass(generateAdapter = true)
data class PlaybackProfile(
    val preferredAudioLanguage: String,
    val fallbackAudioLanguage: String,
    val subtitleLanguage: String,
    val subtitlesOnlyWhenAudioDiffers: Boolean,
    val subtitleSize: String,
    val subtitleStyle: String
)

@JsonClass(generateAdapter = true)
internal class PairCode(val code: String, val url: String, val qrSvg: String, val interval: Long, val pollToken: String)

@JsonClass(generateAdapter = true)
internal class Grant(val deviceToken: String? = null)

@JsonClass(generateAdapter = true)
internal class Household(val name: String, val profiles: List<FinderProfile>)

@JsonClass(generateAdapter = true)
internal class Shelves(val shelves: List<Shelf>)

@JsonClass(generateAdapter = true)
internal class Shelf(val title: String, val films: List<FinderFilm>)

@JsonClass(generateAdapter = true)
internal class Session(val session: String, val films: List<FinderFilm>)

internal interface FinderApi {
    @POST("api/tv/assistida")
    suspend fun watched(@Header("Authorization") bearer: String, @Body body: Viewing): Response<Unit>

    @POST("api/tv/codigo")
    suspend fun code(): PairCode

    @POST("api/tv/token")
    suspend fun poll(@Header("Authorization") bearer: String): Response<Grant>

    @GET("api/tv/perfis")
    suspend fun profiles(@Header("Authorization") bearer: String): Household

    @POST("api/tv/prateleiras")
    suspend fun shelves(@Header("Authorization") bearer: String, @Body body: Map<String, String>): Shelves

    @POST("api/tv/sessao")
    suspend fun session(@Header("Authorization") bearer: String, @Body body: Map<String, @JvmSuppressWildcards List<String>>): Session

    companion object {
        // No account cookies, request logging, redirects or automatic replay of a session POST.
        fun create(origin: String): FinderApi = Retrofit.Builder()
            .baseUrl(origin.trimEnd('/') + "/")
            .client(OkHttpClient.Builder()
                .followRedirects(false)
                .retryOnConnectionFailure(false)
                .readTimeout(90, TimeUnit.SECONDS)
                .build())
            .addConverterFactory(MoshiConverterFactory.create())
            .build().create(FinderApi::class.java)
    }
}
