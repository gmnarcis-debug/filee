package com.filee.pro.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class ConvertRoute(
    val presetId: String? = null,
    val initialCategoryName: String? = null
)

@Serializable
data object QueueRoute

@Serializable
data object PresetsRoute

@Serializable
data object HistoryRoute

@Serializable
data object FormatsRoute

@Serializable
data object EnginesRoute

@Serializable
data object SettingsRoute
