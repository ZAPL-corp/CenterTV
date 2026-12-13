package ru.centertv.app.data

import android.graphics.Color

/**
 * Список каналов. Все источники — официальные CDN вещателей
 * (ВГТРК/Смотрим, НТВ, ТВ Центр, Звезда, Мир, Карусель, Спас, Первый канал).
 *
 * Приложение не хранит и не ретранслирует контент: плеер открывает
 * официальный поток напрямую.
 */
object ChannelRepository {

    private const val SMOTRIM_REFERER = "https://smotrim.ru/"
    private const val NTV_REFERER = "https://www.ntv.ru/"

    private fun smotrim(url: String) = StreamSource.Direct(
        url = url,
        headers = mapOf("Referer" to SMOTRIM_REFERER, "Origin" to "https://smotrim.ru")
    )

    private fun ntv(url: String) = StreamSource.Direct(
        url = url,
        headers = mapOf("Referer" to NTV_REFERER, "Origin" to "https://www.ntv.ru")
    )

    val channels: List<Channel> = listOf(
        Channel(
            id = "1tv",
            name = "Первый канал",
            shortName = "ПЕРВЫЙ",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#1D4F9E"),
            colorEnd = Color.parseColor("#0A1F42"),
            sources = listOf(StreamSource.OneTv)
        ),
        Channel(
            id = "russia1",
            name = "Россия 1",
            shortName = "РОССИЯ 1",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#0B63C5"),
            colorEnd = Color.parseColor("#082E5C"),
            sources = listOf(smotrim("https://live.smotrim.ru/vgtrk/0/russia1-hd/index.m3u8"))
        ),
        Channel(
            id = "russia24",
            name = "Россия 24",
            shortName = "РОССИЯ 24",
            nowPlaying = "Новости и аналитика",
            colorStart = Color.parseColor("#12467B"),
            colorEnd = Color.parseColor("#071D33"),
            sources = listOf(smotrim("https://live-gtrk.smotrim.ru/vgtrk/0/russia24-hd/index.m3u8"))
        ),
        Channel(
            id = "russiaK",
            name = "Россия К",
            shortName = "РОССИЯ К",
            nowPlaying = "Культура и искусство",
            colorStart = Color.parseColor("#6B4E9B"),
            colorEnd = Color.parseColor("#241238"),
            sources = listOf(smotrim("https://live.smotrim.ru/vgtrk/0/kultura-hd/index.m3u8"))
        ),
        Channel(
            id = "domashniy",
            name = "Домашний",
            shortName = "ДОМАШНИЙ",
            nowPlaying = "Сериалы и шоу",
            colorStart = Color.parseColor("#C2185B"),
            colorEnd = Color.parseColor("#3A0618"),
            sources = listOf(
                // Официальный сайт отдаёт эфир только через защищённый плеер,
                // поэтому здесь публичный HLS-поток канала.
                StreamSource.Direct(
                    url = "https://zabava-htlive.cdn.ngenix.net/hls/CH_DOMASHNIY/variant.m3u8"
                )
            )
        ),
        Channel(
            id = "ntv",
            name = "НТВ",
            shortName = "НТВ",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#00A651"),
            colorEnd = Color.parseColor("#003B1D"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://cdn.ntv.ru/ntv0/playlist.m3u8",
                    headers = mapOf("Referer" to NTV_REFERER, "Origin" to "https://www.ntv.ru")
                ),
                ntv("https://cdn.ntv.ru/ntv0_hd/index.m3u8")
            )
        ),
        Channel(
            id = "tvc",
            name = "ТВ Центр",
            shortName = "ТВЦ",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#C8102E"),
            colorEnd = Color.parseColor("#4A0510"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://tvc-hls.cdnvideo.ru/tvc-res/smil:vd9221.smil/playlist.m3u8",
                    headers = mapOf("Referer" to "https://www.tvc.ru/", "Origin" to "https://www.tvc.ru")
                )
            )
        ),
        Channel(
            id = "zvezda",
            name = "Звезда",
            shortName = "ЗВЕЗДА",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#7A1F2B"),
            colorEnd = Color.parseColor("#2A070D"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://tvchannelstream1.tvzvezda.ru/cdn/tvzvezda/playlist.m3u8",
                    headers = mapOf("Referer" to "https://tvzvezda.ru/")
                ),
                StreamSource.Direct("https://tvzvezda.bonus-tv.ru/cdn/tvzvezda/playlist.m3u8")
            )
        ),
        Channel(
            id = "mir",
            name = "Мир",
            shortName = "МИР",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#0E7C7B"),
            colorEnd = Color.parseColor("#04302F"),
            sources = listOf(
                StreamSource.Direct(
                    url = "http://hls.mirtv.cdnvideo.ru/mirtv-parampublish/mirtv_2500/playlist.m3u8",
                    headers = mapOf("Referer" to "https://mirtv.ru/")
                )
            )
        ),
        Channel(
            id = "karusel",
            name = "Карусель",
            shortName = "КАРУСЕЛЬ",
            nowPlaying = "Детские программы",
            colorStart = Color.parseColor("#F36F21"),
            colorEnd = Color.parseColor("#7A2A05"),
            sources = listOf(smotrim("https://stream.smotrim.ru/hls2/karusel/playlist_3.m3u8"))
        ),
        Channel(
            id = "spas",
            name = "Спас",
            shortName = "СПАС",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#8B5E3C"),
            colorEnd = Color.parseColor("#2E1B0F"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://tvspas.mediacdn.ru/cdn/spas/playlist.m3u8",
                    headers = mapOf("Referer" to "https://spastv.ru/")
                )
            )
        ),
        Channel(
            id = "ntvserial",
            name = "НТВ Сериал",
            shortName = "НТВ СЕРИАЛ",
            nowPlaying = "Сериалы",
            colorStart = Color.parseColor("#1F6F8B"),
            colorEnd = Color.parseColor("#0A2630"),
            sources = listOf(ntv("https://cdn.ntv.ru/th_serial/playlist.m3u8"))
        ),
        Channel(
            id = "ntvpravo",
            name = "НТВ Право",
            shortName = "НТВ ПРАВО",
            nowPlaying = "Детективы",
            colorStart = Color.parseColor("#5B4B8A"),
            colorEnd = Color.parseColor("#1D1730"),
            sources = listOf(ntv("https://cdn.ntv.ru/th_pravo/playlist.m3u8"))
        ),
        Channel(
            id = "mir24",
            name = "Мир 24",
            shortName = "МИР 24",
            nowPlaying = "Новости",
            colorStart = Color.parseColor("#1769AA"),
            colorEnd = Color.parseColor("#062741"),
            sources = listOf(
                StreamSource.Direct(
                    url = "http://hls.mirtv.cdnvideo.ru/mirtv-parampublish/mir24_2500/playlist.m3u8",
                    headers = mapOf("Referer" to "https://mirtv.ru/")
                )
            )
        ),
        Channel(
            id = "solovievlive",
            name = "Соловьёв Лайв",
            shortName = "СОЛОВЬЁВ",
            nowPlaying = "Прямой эфир",
            colorStart = Color.parseColor("#B3261E"),
            colorEnd = Color.parseColor("#3B0B08"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://stream.smotrim.ru/hls/solovievlive/playlist.m3u8?entity=channel&id=292&sign=83652f1317ad220efe74a7606d9a7f37",
                    headers = mapOf("Referer" to SMOTRIM_REFERER)
                )
            )
        ),
        Channel(
            id = "tntmusic",
            name = "ТНТ Music",
            shortName = "ТНТ MUSIC",
            nowPlaying = "Музыка",
            colorStart = Color.parseColor("#D81B60"),
            colorEnd = Color.parseColor("#3E071B"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://tntm.mediacdn.ru/cdn/tntmusic/playlist.m3u8",
                    headers = mapOf("Referer" to "https://tntmusic.ru/")
                )
            )
        ),
        Channel(
            id = "ntvstyle",
            name = "НТВ Стиль",
            shortName = "НТВ СТИЛЬ",
            nowPlaying = "Стиль жизни",
            colorStart = Color.parseColor("#2E7D6E"),
            colorEnd = Color.parseColor("#0C2B25"),
            sources = listOf(ntv("https://cdn.ntv.ru/th_style/playlist.m3u8"))
        ),
        Channel(
            id = "moscow24",
            name = "Москва 24",
            shortName = "МОСКВА 24",
            nowPlaying = "Новости Москвы",
            colorStart = Color.parseColor("#0E4C92"),
            colorEnd = Color.parseColor("#06203D"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://stream.smotrim.ru/hls2/moscow_24/playlist_3.m3u8",
                    headers = mapOf("Referer" to SMOTRIM_REFERER)
                ),
                StreamSource.Direct(
                    url = "https://stream.smotrim.ru/hls/moscow_24/playlist.m3u8?entity=channel&id=76&sign=e8e1bc15ce94ee7718ef8948500e5d21",
                    headers = mapOf("Referer" to SMOTRIM_REFERER)
                )
            )
        ),
        Channel(
            id = "tv360",
            name = "360",
            shortName = "360",
            nowPlaying = "Новости Подмосковья",
            colorStart = Color.parseColor("#E64A19"),
            colorEnd = Color.parseColor("#4A1407"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://live-vgtrksmotrim.cdnvideo.ru/vgtrksmotrim/smotrim-live-03-srt.smil/playlist.m3u8",
                    headers = mapOf("Referer" to "https://360tv.ru/")
                )
            )
        ),
        Channel(
            id = "tv360news",
            name = "360 Новости",
            shortName = "360 НОВОСТИ",
            nowPlaying = "Новости",
            colorStart = Color.parseColor("#B71C1C"),
            colorEnd = Color.parseColor("#3A0505"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://live-vgtrksmotrim.cdnvideo.ru/vgtrksmotrim/smotrim-live-04-srt.smil/playlist.m3u8",
                    headers = mapOf("Referer" to "https://360tv.ru/")
                )
            )
        ),
        Channel(
            id = "dumatv",
            name = "Дума ТВ",
            shortName = "ДУМА ТВ",
            nowPlaying = "Парламентские новости",
            colorStart = Color.parseColor("#1B5E20"),
            colorEnd = Color.parseColor("#06220A"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://dumatv.iptv2022.com/index.m3u8",
                    headers = mapOf("Referer" to "https://dumatv.ru/")
                )
            )
        ),
        Channel(
            id = "bigasia",
            name = "Большая Азия",
            shortName = "БОЛЬШАЯ АЗИЯ",
            nowPlaying = "Путешествия и культура",
            colorStart = Color.parseColor("#00695C"),
            colorEnd = Color.parseColor("#00251F"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://live-bigasia.cdnvideo.ru/bigasia/bigasia.smil/playlist.m3u8"
                )
            )
        ),
        Channel(
            id = "tolk",
            name = "Толк",
            shortName = "ТОЛК",
            nowPlaying = "Новости Челябинска",
            colorStart = Color.parseColor("#455A64"),
            colorEnd = Color.parseColor("#111A1F"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://live-tolknews.cdnvideo.ru/tolknews/stream/playlist.m3u8",
                    headers = mapOf("Referer" to "https://tolknews.ru/")
                )
            )
        ),
        Channel(
            id = "ugra",
            name = "Югра",
            shortName = "ЮГРА",
            nowPlaying = "Север и люди",
            colorStart = Color.parseColor("#283593"),
            colorEnd = Color.parseColor("#0A0F33"),
            sources = listOf(
                StreamSource.Direct(
                    url = "https://live-ugratv.cdnvideo.ru/ugratv/ugratv/playlist.m3u8",
                    headers = mapOf("Referer" to "https://ugra-tv.ru/")
                )
            )
        )
    )

    fun find(id: String?): Channel? = channels.firstOrNull { it.id == id }
}
