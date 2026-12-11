package com.example.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.util.concurrent.ConcurrentHashMap

enum class EditorFontCategory(val label: String) {
    ALL("Todas"),
    SANS("Modernas"),
    IMPACT("Impacto"),
    CINE("Cine"),
    SCRIPT("Manuscritas"),
    GAMER("Tech / Street")
}

data class VyroFontOption(
    val id: String,
    val displayName: String,
    val category: EditorFontCategory,
    @FontRes val fontRes: Int
)

object VyroFontCatalog {
    val allFonts: List<VyroFontOption> = listOf(
        // Modernas / Sans
        VyroFontOption("space_grotesk", "Space Grotesk", EditorFontCategory.SANS, R.font.space_grotesk),
        VyroFontOption("plus_jakarta_sans", "Jakarta Sans", EditorFontCategory.SANS, R.font.plus_jakarta_sans),
        VyroFontOption("montserrat", "Montserrat", EditorFontCategory.SANS, R.font.montserrat),
        VyroFontOption("poppins", "Poppins", EditorFontCategory.SANS, R.font.poppins),
        VyroFontOption("syne", "Syne", EditorFontCategory.SANS, R.font.syne),
        // Impacto / Titulares Reels
        VyroFontOption("bebas_neue", "Bebas Neue", EditorFontCategory.IMPACT, R.font.bebas_neue),
        VyroFontOption("anton", "Anton", EditorFontCategory.IMPACT, R.font.anton),
        VyroFontOption("oswald", "Oswald", EditorFontCategory.IMPACT, R.font.oswald),
        VyroFontOption("bangers", "Bangers", EditorFontCategory.IMPACT, R.font.bangers),
        // Cine / Editorial
        VyroFontOption("playfair_display", "Playfair", EditorFontCategory.CINE, R.font.playfair_display),
        VyroFontOption("cinzel", "Cinzel", EditorFontCategory.CINE, R.font.cinzel),
        VyroFontOption("cormorant_garamond", "Cormorant", EditorFontCategory.CINE, R.font.cormorant_garamond),
        // Manuscritas / Script
        VyroFontOption("pacifico", "Pacifico", EditorFontCategory.SCRIPT, R.font.pacifico),
        VyroFontOption("dancing_script", "Dancing Script", EditorFontCategory.SCRIPT, R.font.dancing_script),
        VyroFontOption("caveat", "Caveat", EditorFontCategory.SCRIPT, R.font.caveat),
        VyroFontOption("lobster", "Lobster", EditorFontCategory.SCRIPT, R.font.lobster),
        // Tech / Gamer / Street
        VyroFontOption("jetbrains_mono", "JetBrains Mono", EditorFontCategory.GAMER, R.font.jetbrains_mono),
        VyroFontOption("orbitron", "Orbitron", EditorFontCategory.GAMER, R.font.orbitron),
        VyroFontOption("press_start_2p", "Pixel 2P", EditorFontCategory.GAMER, R.font.press_start_2p),
        VyroFontOption("permanent_marker", "Marker", EditorFontCategory.GAMER, R.font.permanent_marker)
    )

    private val optionById: Map<String, VyroFontOption> = allFonts.associateBy { it.id }

    private val composeFamilyCache = ConcurrentHashMap<String, FontFamily>()
    private val androidTypefaceCache = ConcurrentHashMap<String, Typeface>()

    fun findById(fontId: String): VyroFontOption =
        optionById[fontId] ?: allFonts.first()

    fun resolveComposeFontFamily(fontId: String): FontFamily {
        return when (fontId) {
            "space_grotesk" -> SpaceGroteskFontFamily
            "plus_jakarta_sans" -> PlusJakartaSansFontFamily
            "jetbrains_mono" -> JetBrainsMonoFontFamily
            else -> composeFamilyCache.getOrPut(fontId) {
                val res = findById(fontId).fontRes
                FontFamily(
                    Font(res, FontWeight.Normal),
                    Font(res, FontWeight.Bold)
                )
            }
        }
    }

    fun resolveAndroidTypeface(context: Context, fontId: String): Typeface {
        return androidTypefaceCache.getOrPut(fontId) {
            val res = findById(fontId).fontRes
            runCatching { ResourcesCompat.getFont(context, res) }
                .getOrNull()
                ?: Typeface.SANS_SERIF
        }
    }
}
