package app.plume.draw.ui.atelier

import app.plume.draw.AppSettings
import app.plume.draw.AtelierSeasonMode
import java.time.LocalDate
import java.time.ZoneId

enum class Season { SPRING, SUMMER, AUTUMN, WINTER }

enum class Hemisphere { NORTH, SOUTH, TROPICS }

/**
 * Works out the season without location access: the hemisphere comes from the
 * device's time zone, the season from today's date.
 */
object SeasonClock {
    private val southPrefixes = listOf(
        "Australia/", "Antarctica/", "America/Argentina/", "America/Buenos_Aires", "America/Sao_Paulo",
        "America/Montevideo", "America/Santiago", "America/Asuncion", "America/Punta_Arenas", "America/Campo_Grande",
        "America/Cuiaba", "America/La_Paz", "Pacific/Auckland", "Pacific/Chatham", "Pacific/Fiji", "Pacific/Tongatapu",
        "Pacific/Noumea", "Pacific/Efate", "Africa/Johannesburg", "Africa/Maputo", "Africa/Harare", "Africa/Lusaka",
        "Africa/Windhoek", "Africa/Gaborone", "Africa/Maseru", "Africa/Mbabane", "Africa/Blantyre", "Indian/Mauritius",
        "Indian/Reunion", "Indian/Antananarivo", "Atlantic/Stanley", "Brazil/East", "Chile/", "NZ",
    )

    /** Places near the equator, where the four seasons barely show. */
    private val tropics = listOf(
        "America/Manaus", "America/Belem", "America/Fortaleza", "America/Recife", "America/Bahia", "America/Maceio",
        "America/Araguaina", "America/Santarem", "America/Porto_Velho", "America/Rio_Branco", "America/Boa_Vista",
        "America/Noronha", "America/Bogota", "America/Caracas", "America/Guayaquil", "America/Lima", "America/Panama",
        "America/Costa_Rica", "America/Managua", "America/Tegucigalpa", "America/El_Salvador", "America/Guatemala",
        "America/Paramaribo", "America/Cayenne", "America/Guyana", "Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Jakarta",
        "Asia/Makassar", "Asia/Jayapura", "Asia/Manila", "Asia/Ho_Chi_Minh", "Asia/Bangkok", "Asia/Phnom_Penh",
        "Asia/Colombo", "Asia/Brunei", "Asia/Dili", "Africa/Lagos", "Africa/Accra", "Africa/Abidjan", "Africa/Nairobi",
        "Africa/Kampala", "Africa/Addis_Ababa", "Africa/Dar_es_Salaam", "Africa/Kinshasa", "Africa/Luanda",
        "Africa/Douala", "Africa/Kigali", "Indian/Maldives", "Pacific/Port_Moresby", "Pacific/Honolulu",
    )

    fun hemisphere(zone: String = ZoneId.systemDefault().id): Hemisphere = when {
        tropics.any { zone == it } -> Hemisphere.TROPICS
        southPrefixes.any { zone.startsWith(it) } -> Hemisphere.SOUTH
        else -> Hemisphere.NORTH
    }

    /** Astronomical seasons (equinoxes and solstices); null in the tropics. */
    fun current(date: LocalDate = LocalDate.now(), zone: String = ZoneId.systemDefault().id): Season? {
        val h = hemisphere(zone)
        if (h == Hemisphere.TROPICS) return null
        val md = date.monthValue * 100 + date.dayOfMonth
        val north = when {
            md in 320..620 -> Season.SPRING
            md in 621..921 -> Season.SUMMER
            md in 922..1220 -> Season.AUTUMN
            else -> Season.WINTER
        }
        if (h == Hemisphere.NORTH) return north
        return when (north) {
            Season.SPRING -> Season.AUTUMN
            Season.SUMMER -> Season.WINTER
            Season.AUTUMN -> Season.SPRING
            Season.WINTER -> Season.SUMMER
        }
    }
}

/** The season the atelier shows now, given the setting and whether it is night (dark mode). */
fun atelierSeason(night: Boolean): Season {
    val default = if (night) Season.SUMMER else Season.SPRING
    return when (AppSettings.seasonMode) {
        AtelierSeasonMode.FIXED -> default
        AtelierSeasonMode.AUTO -> SeasonClock.current() ?: default
        AtelierSeasonMode.SPRING -> Season.SPRING
        AtelierSeasonMode.SUMMER -> Season.SUMMER
        AtelierSeasonMode.AUTUMN -> Season.AUTUMN
        AtelierSeasonMode.WINTER -> Season.WINTER
    }
}
