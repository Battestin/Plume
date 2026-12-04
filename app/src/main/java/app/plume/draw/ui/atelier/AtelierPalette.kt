package app.plume.draw.ui.atelier

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import app.plume.draw.AppSettings

/** What drifts past the window. */
enum class Drift { NONE, PETALS, LEAVES, SNOW, FIREFLIES }

/**
 * Colors of the atelier for one season, by day (light theme) or by night (dark theme).
 * The studio keeps one warm palette (steel and glass, oak shelves, plaster, concrete);
 * the season shows through the glass, in the garden, the flowers and the light.
 */
data class AtelierPalette(
    val night: Boolean,
    val season: Season,
    // Room
    val wallTop: Color,
    val wallBottom: Color,
    val panel: Color,
    val moldLight: Color,
    val moldDark: Color,
    val trim: Color,
    val floorA: Color,
    val floorB: Color,
    val floorSeam: Color,
    val rug: Color,
    val rugField: Color,
    val rugBorder: Color,
    val curtain: Color,
    val curtainShade: Color,
    // Outside
    val skyTop: Color,
    val skyBottom: Color,
    val orb: Color,
    val orbGlow: Color,
    val hillFar: Color,
    val hillNear: Color,
    val leaf: Color,
    val leafDark: Color,
    val bloom: Color,
    val branch: Color,
    val ground: Color,
    val bareTrees: Boolean,
    val drift: Drift,
    val driftColor: Color,
    // Light
    val sunPatch: Color,
    val lampGlow: Color,
    val lampOn: Boolean,
    // Furniture and objects
    val brass: Color,
    val brassDark: Color,
    val wood: Color,
    val woodDark: Color,
    val marble: Color,
    val marbleVein: Color,
    val urn: Color,
    val urnShade: Color,
    val olive: Color,
    val oliveDark: Color,
    val shade: Color,
    val flowers: List<Color>,
    val stems: Color,
    val books: List<Color>,
    val frame: Color,
    val frameDark: Color,
    val mat: Color,
    val canvas: Color,
    // Text and labels
    val ink: Color,
    val inkSoft: Color,
    val placard: Color,
    // The glass studio: steel frames, plaster, oak shelves, concrete floor
    val steel: Color = Color(0xFF2E3236),
    val steelHi: Color = Color(0xFF4A5056),
    val plaster: Color = Color(0xFFF2EEE7),
    val plasterShade: Color = Color(0xFFDCD5CA),
    val oak: Color = Color(0xFFC9A273),
    val oakDark: Color = Color(0xFF9C7548),
    val concreteA: Color = Color(0xFFC9C4BB),
    val concreteB: Color = Color(0xFFB3ADA3),
    val tableTop: Color = Color(0xFFEFE9DF),
    val crate: Color = Color(0xFFB98C5A),
    val crateDark: Color = Color(0xFF8A6239),
    val leather: Color = Color(0xFF9A6A40),
    val terracotta: Color = Color(0xFFC0754F),
    val rugA: Color = Color(0xFFD8CDBB),
    val rugB: Color = Color(0xFF9C7F66),
    val rugC: Color = Color(0xFF6F8C8E),
)

@Composable
fun rememberAtelierPalette(): AtelierPalette {
    val night = isSystemInDarkTheme()
    val mode = AppSettings.seasonMode
    val season = remember(night, mode) { atelierSeason(night) }
    return remember(night, season) { atelierPalette(night, season) }
}

private val dayRoom = AtelierPalette(
    night = false, season = Season.SPRING,
    wallTop = Color(0xFFF1EADF), wallBottom = Color(0xFFE6DCCD), panel = Color(0xFFF4EEE4),
    moldLight = Color(0xFFFFFCF6), moldDark = Color(0xFFCFC2AE), trim = Color(0xFFF7F2EA),
    floorA = Color(0xFFC0915F), floorB = Color(0xFFAE7F51), floorSeam = Color(0xFF8A6240),
    rug = Color(0xFF6A7891), rugField = Color(0xFFC79C86), rugBorder = Color(0xFFEDE2CC),
    curtain = Color(0xFFF3ECE0), curtainShade = Color(0xFFDCCFBC),
    skyTop = Color(0xFF94C3E8), skyBottom = Color(0xFFF1EEE2), orb = Color(0xFFFFF6DC), orbGlow = Color(0x80FFE7AC),
    hillFar = Color(0xFFAFC9A6), hillNear = Color(0xFF88B076), leaf = Color(0xFF8DBE6A), leafDark = Color(0xFF5E8F48),
    bloom = Color(0xFFF7CAD6), branch = Color(0xFF6B5444), ground = Color(0xFF9CC46E), bareTrees = false,
    drift = Drift.PETALS, driftColor = Color(0xFFF9D5DF),
    sunPatch = Color(0x52FFEEC4), lampGlow = Color(0x00FFC27A), lampOn = false,
    brass = Color(0xFFCCA75E), brassDark = Color(0xFF8E6E36), wood = Color(0xFF8A5E3B), woodDark = Color(0xFF5C3D26),
    marble = Color(0xFFF0EDE7), marbleVein = Color(0xFFCFC9BF), urn = Color(0xFFD9CDBB), urnShade = Color(0xFFB9AA94),
    olive = Color(0xFF9DAE8C), oliveDark = Color(0xFF6E8463), shade = Color(0xFFF4ECDD),
    flowers = listOf(Color(0xFFF2A7B8), Color(0xFFF8D7DF), Color(0xFFFFFFFF), Color(0xFFF4BFA0)),
    stems = Color(0xFF6E9B54),
    books = listOf(Color(0xFF3F5A4C), Color(0xFF7A2E2E), Color(0xFFD8CBB3), Color(0xFF2F3E5C)),
    frame = Color(0xFFC9A65F), frameDark = Color(0xFF8C6C34), mat = Color(0xFFFBF8F1), canvas = Color(0xFFFCFAF5),
    ink = Color(0xFF3A322A), inkSoft = Color(0xFF786C5E), placard = Color(0xFFFBF8F2),
)

private val nightRoom = dayRoom.copy(
    night = true, season = Season.SUMMER,
    wallTop = Color(0xFF544639), wallBottom = Color(0xFF3F342A), panel = Color(0xFF594A3C),
    moldLight = Color(0xFF6A5D50), moldDark = Color(0xFF2C2520), trim = Color(0xFF5A4E43),
    floorA = Color(0xFF6E4E34), floorB = Color(0xFF61442D), floorSeam = Color(0xFF45301F),
    rug = Color(0xFF3E4A60), rugField = Color(0xFF7A5848), rugBorder = Color(0xFF9A8C74),
    curtain = Color(0xFF6C6052), curtainShade = Color(0xFF4A4037),
    skyTop = Color(0xFF16264A), skyBottom = Color(0xFF3C5280), orb = Color(0xFFF6F2E2), orbGlow = Color(0x55C9D8F2),
    hillFar = Color(0xFF223452), hillNear = Color(0xFF1C2E44), leaf = Color(0xFF2B4B3B), leafDark = Color(0xFF1B3428),
    bloom = Color(0xFF5E7FB8), branch = Color(0xFF2A2520), ground = Color(0xFF203B2C), bareTrees = false,
    drift = Drift.FIREFLIES, driftColor = Color(0xFFFFE58A),
    sunPatch = Color(0x1FBCD0F2), lampGlow = Color(0x70FFC27A), lampOn = true,
    brass = Color(0xFFD9B26A), brassDark = Color(0xFF8E6E36), wood = Color(0xFF6E4A2E), woodDark = Color(0xFF45301E),
    marble = Color(0xFFBDB6AA), marbleVein = Color(0xFF948B7E), urn = Color(0xFF8E8372), urnShade = Color(0xFF6A6052),
    olive = Color(0xFF6A7A5E), oliveDark = Color(0xFF465641), shade = Color(0xFFFFE2B0),
    flowers = listOf(Color(0xFF8FA6D8), Color(0xFFB9C6E6), Color(0xFFE9E4D8), Color(0xFF7E8FC4)),
    stems = Color(0xFF4A6A42),
    books = listOf(Color(0xFF2E4238), Color(0xFF5E2828), Color(0xFFA89A82), Color(0xFF26324A)),
    frame = Color(0xFFD4B06A), frameDark = Color(0xFF7E6230), mat = Color(0xFFEDE6D8), canvas = Color(0xFFF2EEE6),
    ink = Color(0xFFF3EADF), inkSoft = Color(0xFFCBBDAA), placard = Color(0xFF3B332C),
    steel = Color(0xFF1B1E21), steelHi = Color(0xFF33383D), plaster = Color(0xFF6E655A), plasterShade = Color(0xFF544C43),
    oak = Color(0xFF8E6A45), oakDark = Color(0xFF66492D), concreteA = Color(0xFF5E5850), concreteB = Color(0xFF4C4740),
    tableTop = Color(0xFFB9AF9F), crate = Color(0xFF7E5E3C), crateDark = Color(0xFF5A4028), leather = Color(0xFF6E4A2C),
    terracotta = Color(0xFF8E553A), rugA = Color(0xFF8E8474), rugB = Color(0xFF64503F), rugC = Color(0xFF465E60),
)

/** The palette for a season; the room stays the same, the garden and the details change. */
fun atelierPalette(night: Boolean, season: Season): AtelierPalette {
    val base = if (night) nightRoom else dayRoom
    return when (season) {
        Season.SPRING -> if (!night) base else base.copy(
            season = Season.SPRING,
            skyTop = Color(0xFF1B2A4C), skyBottom = Color(0xFF46557E), leaf = Color(0xFF34503F), leafDark = Color(0xFF223A2D),
            bloom = Color(0xFFC4A5B8), ground = Color(0xFF253F30), drift = Drift.PETALS, driftColor = Color(0xFFD9BACB),
            flowers = listOf(Color(0xFFD99AAB), Color(0xFFEBC7D0), Color(0xFFE9E4D8), Color(0xFFD9A38A)),
        )
        Season.SUMMER -> if (night) base else base.copy(
            season = Season.SUMMER,
            skyTop = Color(0xFF6BB0E6), skyBottom = Color(0xFFDDEFF4), orbGlow = Color(0x99FFE9A0),
            hillFar = Color(0xFF93B98A), hillNear = Color(0xFF6E9F59), leaf = Color(0xFF5E9E45), leafDark = Color(0xFF3E7430),
            bloom = Color(0xFF93AEE3), ground = Color(0xFF7DB257), drift = Drift.NONE,
            sunPatch = Color(0x5CFFEBB8),
            flowers = listOf(Color(0xFF9DB4E8), Color(0xFFC9D6F2), Color(0xFFFFFFFF), Color(0xFFB7A3DD)),
            stems = Color(0xFF5E8E4A),
        )
        Season.AUTUMN -> base.copy(
            season = Season.AUTUMN,
            skyTop = if (night) Color(0xFF1F2238) else Color(0xFFA7C1D6),
            skyBottom = if (night) Color(0xFF48405A) else Color(0xFFF2DDBF),
            orbGlow = if (night) base.orbGlow else Color(0x99FFD49A),
            hillFar = if (night) Color(0xFF2C2E44) else Color(0xFFC3B58A),
            hillNear = if (night) Color(0xFF2B2A36) else Color(0xFFA8925E),
            leaf = if (night) Color(0xFF6A4128) else Color(0xFFD98B3A),
            leafDark = if (night) Color(0xFF452A1A) else Color(0xFFA55A26),
            bloom = if (night) Color(0xFF8E5A2A) else Color(0xFFE3B04B),
            ground = if (night) Color(0xFF2E2A22) else Color(0xFFB4A26A),
            drift = Drift.LEAVES, driftColor = if (night) Color(0xFF9A5E30) else Color(0xFFD7782F),
            sunPatch = if (night) base.sunPatch else Color(0x5CFFD8A0),
            flowers = if (night) listOf(Color(0xFFA85A38), Color(0xFFC88A50), Color(0xFFB8A27C), Color(0xFF8E4A30))
            else listOf(Color(0xFFC8643B), Color(0xFFE6A15A), Color(0xFFD9C08F), Color(0xFFA9452E)),
            stems = if (night) Color(0xFF5A5A3A) else Color(0xFF8A8A4E),
        )
        Season.WINTER -> base.copy(
            season = Season.WINTER,
            skyTop = if (night) Color(0xFF18213A) else Color(0xFFBFD0E0),
            skyBottom = if (night) Color(0xFF3A4862) else Color(0xFFEFF2F4),
            orbGlow = if (night) base.orbGlow else Color(0x66FFF4DC),
            hillFar = if (night) Color(0xFF55627A) else Color(0xFFD8E0E8),
            hillNear = if (night) Color(0xFF6E7A90) else Color(0xFFE6ECF1),
            leaf = if (night) Color(0xFF26382E) else Color(0xFF4E6B58),
            leafDark = if (night) Color(0xFF1A2820) else Color(0xFF34503F),
            bloom = Color(0xFFB33A3A), branch = if (night) Color(0xFF2C2A2E) else Color(0xFF6E5E52),
            ground = if (night) Color(0xFF9DA9BE) else Color(0xFFF4F6F8), bareTrees = true,
            drift = Drift.SNOW, driftColor = Color(0xFFFFFFFF),
            sunPatch = if (night) base.sunPatch else Color(0x40FFF6E6),
            flowers = listOf(Color(0xFFFFFFFF), Color(0xFFF1E6E6), Color(0xFFB33A3A), Color(0xFFE9E2D2)),
            stems = Color(0xFF8FA59A),
        )
    }
}
