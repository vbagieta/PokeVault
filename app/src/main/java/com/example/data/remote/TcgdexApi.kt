package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface TcgdexApi {
    @GET("v2/{lang}/sets")
    suspend fun getSets(@Path("lang") lang: String): List<TcgdexSetBriefDto>

    @GET("v2/{lang}/sets/{setId}")
    suspend fun getSetDetail(
        @Path("lang") lang: String,
        @Path("setId") setId: String
    ): TcgdexSetDetailDto

    @GET("v2/{lang}/cards/{cardId}")
    suspend fun getCardDetail(
        @Path("lang") lang: String,
        @Path("cardId") cardId: String
    ): TcgdexCardDetailDto

    @GET("v2/{lang}/cards")
    suspend fun searchCardsByName(
        @Path("lang") lang: String,
        @Query("name") name: String
    ): List<TcgdexCardBriefDto>

    @GET("v2/{lang}/cards")
    suspend fun searchCardsByLocalId(
        @Path("lang") lang: String,
        @Query("localId") localId: String
    ): List<TcgdexCardBriefDto>
}
