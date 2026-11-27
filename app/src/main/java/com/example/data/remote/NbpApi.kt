package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET

@JsonClass(generateAdapter = true)
data class NbpExchangeResponseDto(
    val table: String,
    val currency: String,
    val code: String,
    val rates: List<NbpRateDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NbpRateDto(
    val no: String,
    val effectiveDate: String,
    val mid: Double
)

interface NbpApi {
    @GET("api/exchangerates/rates/a/eur/?format=json")
    suspend fun getEurMidRate(): NbpExchangeResponseDto
}
