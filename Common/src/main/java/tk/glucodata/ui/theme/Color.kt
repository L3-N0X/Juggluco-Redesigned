package tk.glucodata.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import tk.glucodata.ui.model.LogType

// Material 3 Expressive Brand Palette (warm editorial indigo-slate, non-clinical)
val PrimaryLight = Color(0xFF3E5AA9)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFDCE4FF)
val OnPrimaryContainerLight = Color(0xFF0A1D56)

val SecondaryLight = Color(0xFF575E71)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFDBE2F9)
val OnSecondaryContainerLight = Color(0xFF141B2C)

val TertiaryLight = Color(0xFF735572)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFED7F9)
val OnTertiaryContainerLight = Color(0xFF2B132C)

val BackgroundLight = Color(0xFFFAF9F7)
val OnBackgroundLight = Color(0xFF1A1B1F)
val SurfaceLight = Color(0xFFFAF9F7)
val OnSurfaceLight = Color(0xFF1A1B1F)
val SurfaceVariantLight = Color(0xFFE3E2EA)
val OnSurfaceVariantLight = Color(0xFF45464F)
val OutlineLight = Color(0xFF757780)
val OutlineVariantLight = Color(0xFFC5C6D0)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF4F3F1)
val SurfaceContainerLight = Color(0xFFEEEDE9)
val SurfaceContainerHighLight = Color(0xFFE8E7E3)
val SurfaceContainerHighestLight = Color(0xFFE2E1DD)

// Dark Theme Colors (rich tonal charcoal surfaces, never stark black or clinical blue)
val PrimaryDark = Color(0xFFB5C7FF)
val OnPrimaryDark = Color(0xFF102A6E)
val PrimaryContainerDark = Color(0xFF27428E)
val OnPrimaryContainerDark = Color(0xFFDCE4FF)

val SecondaryDark = Color(0xFFBFC6DC)
val OnSecondaryDark = Color(0xFF293042)
val SecondaryContainerDark = Color(0xFF3F4659)
val OnSecondaryContainerDark = Color(0xFFDBE2F9)

val TertiaryDark = Color(0xFFE0BCDD)
val OnTertiaryDark = Color(0xFF412742)
val TertiaryContainerDark = Color(0xFF5A3D59)
val OnTertiaryContainerDark = Color(0xFFFED7F9)

val BackgroundDark = Color(0xFF111318)
val OnBackgroundDark = Color(0xFFE3E2E8)
val SurfaceDark = Color(0xFF111318)
val OnSurfaceDark = Color(0xFFE3E2E8)
val SurfaceVariantDark = Color(0xFF44464F)
val OnSurfaceVariantDark = Color(0xFFC5C6D0)
val OutlineDark = Color(0xFF8F909A)
val OutlineVariantDark = Color(0xFF44464F)
val SurfaceContainerLowestDark = Color(0xFF0C0E13)
val SurfaceContainerLowDark = Color(0xFF191B21)
val SurfaceContainerDark = Color(0xFF1E2027)
val SurfaceContainerHighDark = Color(0xFF282A32)
val SurfaceContainerHighestDark = Color(0xFF33353D)

// Glucose Target Range Colors (Expressive, harmonious, non-medical)
@Immutable
data class ClinicalColors(
    val inRange: Color,
    val inRangeContainer: Color,
    val onInRangeContainer: Color,
    val low: Color,
    val lowContainer: Color,
    val onLowContainer: Color,
    val veryLow: Color,
    val veryLowContainer: Color,
    val onVeryLowContainer: Color,
    val high: Color,
    val highContainer: Color,
    val onHighContainer: Color,
    val veryHigh: Color,
    val veryHighContainer: Color,
    val onVeryHighContainer: Color,
    val targetRangeShade: Color,
    val graphGrid: Color
)

val LightClinicalColors = ClinicalColors(
    // Calm botanical emerald-sage
    inRange = Color(0xFF237A57),
    inRangeContainer = Color(0xFFDDF3E8),
    onInRangeContainer = Color(0xFF0D3826),
    // Warm golden apricot-amber (Level 1 deviation)
    low = Color(0xFFC56B0E),
    lowContainer = Color(0xFFFFEED6),
    onLowContainer = Color(0xFF5C2E00),
    high = Color(0xFFC56B0E),
    highContainer = Color(0xFFFFEED6),
    onHighContainer = Color(0xFF5C2E00),
    // Expressive rose-coral (Level 2 critical deviation)
    veryLow = Color(0xFFC83246),
    veryLowContainer = Color(0xFFFFDCE0),
    onVeryLowContainer = Color(0xFF540615),
    veryHigh = Color(0xFFC83246),
    veryHighContainer = Color(0xFFFFDCE0),
    onVeryHighContainer = Color(0xFF540615),
    targetRangeShade = Color(0x14237A57),
    graphGrid = Color(0x18757780)
)

val DarkClinicalColors = ClinicalColors(
    // Soft luminous sage-mint, never neon
    inRange = Color(0xFF73CFA8),
    inRangeContainer = Color(0xFF16382B),
    onInRangeContainer = Color(0xFFCEF2E1),
    // Warm golden amber
    low = Color(0xFFF6B042),
    lowContainer = Color(0xFF3E2908),
    onLowContainer = Color(0xFFFFE2B3),
    high = Color(0xFFF6B042),
    highContainer = Color(0xFF3E2908),
    onHighContainer = Color(0xFFFFE2B3),
    // Crisp soft coral
    veryLow = Color(0xFFF77A86),
    veryLowContainer = Color(0xFF471820),
    onVeryLowContainer = Color(0xFFFFD6DA),
    veryHigh = Color(0xFFF77A86),
    veryHighContainer = Color(0xFF471820),
    onVeryHighContainer = Color(0xFFFFD6DA),
    targetRangeShade = Color(0x1A73CFA8),
    graphGrid = Color(0x228F909A)
)

// Logbook Event & Tracking Color Tokens (Material 3 container pairs, dark-mode adaptive)
@Immutable
data class LogTypeColors(
    val primary: Color,
    val container: Color,
    val onContainer: Color
)

@Immutable
data class LogbookColors(
    val bolus: LogTypeColors,
    val basal: LogTypeColors,
    val carbs: LogTypeColors,
    val bloodGlucose: LogTypeColors,
    val note: LogTypeColors
) {
    fun forType(type: LogType): LogTypeColors = when (type) {
        LogType.RAPID_INSULIN -> bolus
        LogType.BASAL_INSULIN -> basal
        LogType.CARBS, LogType.MEAL -> carbs
        LogType.BLOOD_GLUCOSE -> bloodGlucose
        LogType.CUSTOM -> note
    }

    val rapidInsulin: Color get() = bolus.primary
    val rapidInsulinContainer: Color get() = bolus.container
    val onRapidInsulinContainer: Color get() = bolus.onContainer

    val basalInsulin: Color get() = basal.primary
    val basalInsulinContainer: Color get() = basal.container
    val onBasalInsulinContainer: Color get() = basal.onContainer

    val carbsPrimary: Color get() = carbs.primary
    val carbsContainer: Color get() = carbs.container
    val onCarbsContainer: Color get() = carbs.onContainer

    val bloodGlucosePrimary: Color get() = bloodGlucose.primary
    val bloodGlucoseContainer: Color get() = bloodGlucose.container
    val onBloodGlucoseContainer: Color get() = bloodGlucose.onContainer

    val notePrimary: Color get() = note.primary
    val noteContainer: Color get() = note.container
    val onNoteContainer: Color get() = note.onContainer

    fun colorFor(type: LogType): Color = forType(type).primary
    fun containerColorFor(type: LogType): Color = forType(type).container
    fun onContainerColorFor(type: LogType): Color = forType(type).onContainer
}

// Type palette: distinct from glucose range hues (sage, amber, coral).
val LightLogbookColors = LogbookColors(
    bolus = LogTypeColors(
        primary = Color(0xFF2F62D6), // Azure
        container = Color(0xFFDDE6FF),
        onContainer = Color(0xFF0B245E)
    ),
    basal = LogTypeColors(
        primary = Color(0xFF7443D1), // Violet
        container = Color(0xFFEDE3FF),
        onContainer = Color(0xFF2B1162)
    ),
    carbs = LogTypeColors(
        primary = Color(0xFFC2410C), // Tangerine
        container = Color(0xFFFFE4D4),
        onContainer = Color(0xFF571B02)
    ),
    bloodGlucose = LogTypeColors(
        primary = Color(0xFF0B7A73), // Teal
        container = Color(0xFFCDF1EC),
        onContainer = Color(0xFF033A36)
    ),
    note = LogTypeColors(
        primary = Color(0xFF5E6470), // Graphite
        container = Color(0xFFE6E8EE),
        onContainer = Color(0xFF22262E)
    )
)

val DarkLogbookColors = LogbookColors(
    bolus = LogTypeColors(
        primary = Color(0xFF8DB2FF),
        container = Color(0xFF1B2F5C),
        onContainer = Color(0xFFD9E3FF)
    ),
    basal = LogTypeColors(
        primary = Color(0xFFC4A8FF),
        container = Color(0xFF34245E),
        onContainer = Color(0xFFEBDDFF)
    ),
    carbs = LogTypeColors(
        primary = Color(0xFFFFA66E),
        container = Color(0xFF4D2511),
        onContainer = Color(0xFFFFDCC8)
    ),
    bloodGlucose = LogTypeColors(
        primary = Color(0xFF5BD5C8),
        container = Color(0xFF113E3A),
        onContainer = Color(0xFFC4F3EC)
    ),
    note = LogTypeColors(
        primary = Color(0xFFB9BEC9),
        container = Color(0xFF2E323A),
        onContainer = Color(0xFFE2E5EC)
    )
)
