package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Immutable

@Immutable
data class AdInitResult(
    val success: Boolean,
    val error: AdError? = null
)
