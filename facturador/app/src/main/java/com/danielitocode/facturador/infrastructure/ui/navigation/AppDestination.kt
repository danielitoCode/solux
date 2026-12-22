package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface AppDestination : NavKey {

    sealed interface TopLevel : AppDestination {
        @Serializable
        data object Jobs : TopLevel

        @Serializable
        data object Finance : TopLevel

        @Serializable
        data object Projects : TopLevel

        @Serializable
        data object Catalog : TopLevel

        @Serializable
        data object Consumables : TopLevel

        @Serializable
        data object Account : TopLevel
    }

    @Serializable
    data class JobDetail(val id: String) : AppDestination

    @Serializable
    data object ReservationCreate : AppDestination

    @Serializable
    data class ChargeDetail(val id: String) : AppDestination

    @Serializable
    data object InvoiceHistory : AppDestination

    @Serializable
    data class CatalogItemEditor(val id: String? = null) : AppDestination

    @Serializable
    data object Consumables : AppDestination

    @Serializable
    data class ProjectEditor(val id: String? = null) : AppDestination
}

val TopLevelDestinations: List<AppDestination.TopLevel> = listOf(
    AppDestination.TopLevel.Jobs,
    AppDestination.TopLevel.Finance,
    AppDestination.TopLevel.Projects,
    AppDestination.TopLevel.Catalog,
    AppDestination.TopLevel.Consumables,
    AppDestination.TopLevel.Account
)
