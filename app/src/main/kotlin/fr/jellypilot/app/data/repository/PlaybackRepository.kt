package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.domain.model.PlaybackPlan

interface PlaybackRepository {
    suspend fun prepare(itemId: String): AppResult<PlaybackPlan>
}
