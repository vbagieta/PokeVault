package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TcgdexSerieRefDto(
    val id: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexSetBriefDto(
    val id: String,
    val name: String,
    val logo: String? = null,
    val symbol: String? = null,
    val cardCount: TcgdexCardCountDto? = null,
    val serie: TcgdexSerieRefDto? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexCardCountDto(
    val total: Int = 0,
    val official: Int = 0
)

@JsonClass(generateAdapter = true)
data class TcgdexSetDetailDto(
    val id: String,
    val name: String,
    val logo: String? = null,
    val symbol: String? = null,
    val releaseDate: String? = null,
    val cardCount: TcgdexCardCountDto? = null,
    val serie: TcgdexSerieRefDto? = null,
    val cards: List<TcgdexCardBriefDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TcgdexCardBriefDto(
    val id: String,
    val localId: String,
    val name: String,
    val image: String? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexCardDetailDto(
    val id: String,
    val localId: String,
    val name: String,
    val image: String? = null,
    val rarity: String? = null,
    val category: String? = null,
    val set: TcgdexCardSetRefDto? = null,
    val variants: TcgdexVariantsDto? = null,
    val pricing: TcgdexPricingDto? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexCardSetRefDto(
    val id: String,
    val name: String,
    val cardCount: TcgdexCardCountDto? = null,
    val serie: TcgdexSerieRefDto? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexVariantsDto(
    val normal: Boolean = false,
    val reverse: Boolean = false,
    val holo: Boolean = false,
    val firstEdition: Boolean = false,
    val wPromo: Boolean = false
)

@JsonClass(generateAdapter = true)
data class TcgdexPricingDto(
    val cardmarket: TcgdexCardmarketPricingDto? = null,
    val tcgplayer: TcgdexTcgplayerPricingDto? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexTcgplayerPricingDto(
    val updated: String? = null,
    val unit: String? = null,
    val normal: TcgdexTcgplayerPriceEntryDto? = null,
    val holofoil: TcgdexTcgplayerPriceEntryDto? = null,
    @Json(name = "reverse-holofoil") val reverseHolofoil: TcgdexTcgplayerPriceEntryDto? = null
)

@JsonClass(generateAdapter = true)
data class TcgdexTcgplayerPriceEntryDto(
    val lowPrice: Double? = null,
    val midPrice: Double? = null,
    val highPrice: Double? = null,
    val marketPrice: Double? = null
)

@JsonClass(generateAdapter = true)
data class NbpRateTableDto(
    val rates: List<NbpRateEntryDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NbpRateEntryDto(
    val mid: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class TcgdexCardmarketPricingDto(
    val updated: String? = null,
    val unit: String? = null,
    val avg: Double? = null,
    val low: Double? = null,
    val trend: Double? = null,
    val avg1: Double? = null,
    val avg7: Double? = null,
    val avg30: Double? = null,
    @Json(name = "avg-holo") val avgHolo: Double? = null,
    @Json(name = "low-holo") val lowHolo: Double? = null,
    @Json(name = "trend-holo") val trendHolo: Double? = null,
    @Json(name = "avg1-holo") val avg1Holo: Double? = null,
    @Json(name = "avg7-holo") val avg7Holo: Double? = null,
    @Json(name = "avg30-holo") val avg30Holo: Double? = null
)
