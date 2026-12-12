package com.gymfit.app.core

import kotlinx.serialization.json.Json

/** Shared JSON configuration: tolerant when reading, explicit when writing. */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = true
    coerceInputValues = true
}
