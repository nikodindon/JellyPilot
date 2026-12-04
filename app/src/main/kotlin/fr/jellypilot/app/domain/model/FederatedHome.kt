package fr.jellypilot.app.domain.model

import fr.jellypilot.app.core.common.AppError

data class FederatedHomeData(
    val data: HomeData,
    val partial: Boolean = false,
)

data class HomeAccountRows(
    val account: SearchAccount,
    val data: HomeData? = null,
    val loading: Boolean = true,
    val error: AppError? = null,
    val partial: Boolean = false,
)
