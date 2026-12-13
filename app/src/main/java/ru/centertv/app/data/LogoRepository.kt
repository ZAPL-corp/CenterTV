package ru.centertv.app.data

import ru.centertv.app.R

/**
 * Статичные логотипы каналов, лежащие в res/drawable-nodpi.
 * Для белых логотипов используется тёмная подложка.
 */
object LogoRepository {

    fun logoRes(id: String): Int = when (id) {
        "1tv" -> R.drawable.logo_1tv
        "russia1" -> R.drawable.logo_russia1
        "russia24" -> R.drawable.logo_russia24
        "russiaK" -> R.drawable.logo_russiak
        "domashniy" -> R.drawable.logo_domashniy
        "ntv" -> R.drawable.logo_ntv
        "tvc" -> R.drawable.logo_tvc
        "zvezda" -> R.drawable.logo_zvezda
        "mir" -> R.drawable.logo_mir
        "karusel" -> R.drawable.logo_karusel
        "spas" -> R.drawable.logo_spas
        "ntvserial" -> R.drawable.logo_ntvserial
        "ntvpravo" -> R.drawable.logo_ntvpravo
        "mir24" -> R.drawable.logo_mir24
        "solovievlive" -> R.drawable.logo_soloviev
        "tntmusic" -> R.drawable.logo_tntmusic
        "ntvstyle" -> R.drawable.logo_ntvstyle
        "moscow24" -> R.drawable.logo_moscow24
        "tv360" -> R.drawable.logo_tv360
        "tv360news" -> R.drawable.logo_tv360news
        "dumatv" -> R.drawable.logo_dumatv
        "bigasia" -> R.drawable.logo_bigasia
        "tolk" -> R.drawable.logo_tolk
        "ugra" -> R.drawable.logo_ugra
        else -> 0
    }

    fun useDarkPlate(id: String): Boolean =
        id == "tv360" || id == "tolk" || id == "solovievlive"
}
