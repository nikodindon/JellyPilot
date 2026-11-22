package fr.jellypilot.app.core.common

/** Result of an operation crossing the data/domain boundary. */
sealed interface AppResult<out T> {
    data class Success<T>(
        val data: T,
    ) : AppResult<T>

    data class Failure(
        val error: AppError,
        val cause: Throwable? = null,
    ) : AppResult<Nothing>
}

/**
 * User-facing error categories; screens translate them with
 * [fr.jellypilot.app.core.designsystem.component.ErrorState].
 */
enum class AppError {
    Network,
    Unauthorized,
    NotFound,
    InvalidUrl,
    NotPrivateAddress,
    NotJellyfin,
    ServerTooOld,
    Tls,
    Unknown,
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Success -> AppResult.Success(transform(data))
        is AppResult.Failure -> this
    }
