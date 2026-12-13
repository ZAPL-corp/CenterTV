package ru.centertv.app.connect

object YouTube {

    fun videoId(input: String): String? {
        val value = input.trim()
        if (value.isEmpty()) return null
        if (value.matches(Regex("^[A-Za-z0-9_-]{11}$"))) return value

        val patterns = listOf(
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/embed/([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/shorts/([A-Za-z0-9_-]{11})"),
            Regex("youtube\\.com/live/([A-Za-z0-9_-]{11})"),
            Regex("youtube-nocookie\\.com/embed/([A-Za-z0-9_-]{11})")
        )
        for (pattern in patterns) {
            val match = pattern.find(value) ?: continue
            return match.groupValues[1]
        }
        return null
    }

    fun embedUrl(input: String): String? {
        val id = videoId(input) ?: return null
        return "https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&rel=0&modestbranding=1"
    }
}
