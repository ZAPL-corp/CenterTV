package ru.centertv.app.data

/**
 * Канал, который можно смотреть в приложении.
 *
 * [sources] перечислены в порядке приоритета: если первый источник
 * недоступен, плеер пробует следующий.
 */
data class Channel(
    val id: String,
    val name: String,
    val shortName: String,
    val nowPlaying: String,
    val colorStart: Int,
    val colorEnd: Int,
    val sources: List<StreamSource>
)

sealed interface StreamSource {

    /** Прямая ссылка на HLS/DASH-поток официального CDN вещателя. */
    data class Direct(
        val url: String,
        val headers: Map<String, String> = emptyMap()
    ) : StreamSource

    /**
     * Официальный API Первого канала: отдаёт свежий подписанный HLS-адрес,
     * который использует их собственный плеер на 1tv.ru/live.
     */
    data object OneTv : StreamSource
}

data class ResolvedStream(
    val url: String,
    val headers: Map<String, String>,
    val sourceIndex: Int
)
