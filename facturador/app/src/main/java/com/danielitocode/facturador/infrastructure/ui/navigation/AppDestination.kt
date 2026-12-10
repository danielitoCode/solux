package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Destinos de la app operativa (post-login).
 * Top-level = tabs del shell adaptive.
 * Nested = panes list-detail / flujos internos.
 */
sealed interface AppDestination : NavKey {

    /** Tabs principales del shell. */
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
        data object Account : TopLevel
    }

    /** Detalle de trabajo (pane detail en list-detail). */
    @Serializable
    data class JobDetail(val id: String) : AppDestination
}

val TopLevelDestinations: List<AppDestination.TopLevel> = listOf(
    AppDestination.TopLevel.Jobs,
    AppDestination.TopLevel.Finance,
    AppDestination.TopLevel.Projects,
    AppDestination.TopLevel.Catalog,
    AppDestination.TopLevel.Account
)
