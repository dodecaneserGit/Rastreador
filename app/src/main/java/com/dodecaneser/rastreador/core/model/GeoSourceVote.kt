package com.dodecaneser.rastreador.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GeoSourceVote(
    @SerialName("source") val source: String = "",
    @SerialName("lat") val lat: Double = 0.0,
    @SerialName("lon") val lon: Double = 0.0,
    @SerialName("city") val city: String = "",
    @SerialName("country_code") val countryCode: String = "",
    @SerialName("weight") val weight: Double = 1.0,
    @SerialName("inlier") val inlier: Boolean = true
)
