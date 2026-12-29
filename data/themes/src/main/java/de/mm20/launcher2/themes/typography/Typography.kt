package de.mm20.launcher2.themes.typography

data class TextStyles<out W : FontWeight?>(
    val bodySmall: TextStyle<W>? = null,
    val bodyMedium: TextStyle<W>? = null,
    val bodyLarge: TextStyle<W>? = null,
    val labelSmall: TextStyle<W>? = null,
    val labelMedium: TextStyle<W>? = null,
    val labelLarge: TextStyle<W>? = null,
    val titleSmall: TextStyle<W>? = null,
    val titleMedium: TextStyle<W>? = null,
    val titleLarge: TextStyle<W>? = null,
    val headlineSmall: TextStyle<W>? = null,
    val headlineMedium: TextStyle<W>? = null,
    val headlineLarge: TextStyle<W>? = null,
    val displaySmall: TextStyle<W>? = null,
    val displayMedium: TextStyle<W>? = null,
    val displayLarge: TextStyle<W>? = null,
)

data class TextStyle<out W : FontWeight?>(
    /**
     * Index of the font family to use for this text style.
     */
    val fontFamily: String? = null,
    /**
     * The font size in sp.
     */
    val fontSize: Int? = null,
    /**
     * The font weight, e.g. 400 for normal, 700 for bold.
     */
    val fontWeight: W? = null,
    /**
     * The line height in em.
     */
    val lineHeight: Float? = null,
    /**
     * The letter spacing in em.
     */
    val letterSpacing: Float? = null,
) {
    /**
     * Secondary constructor that uses absolute units for line height and letter spacing.
     */
    constructor(
        fontFamily: String?,
        fontSize: Int,
        fontWeight: W?,
        lineHeight: Int?,
        letterSpacing: Float?,
    ) : this(
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = lineHeight?.toFloat()?.div(fontSize),
        letterSpacing = letterSpacing?.div(fontSize)
    )
}

sealed interface FontWeight {
    /**
     * Absolute font weight, e.g. 400 for normal, 700 for bold.
     */
    @JvmInline
    value class Absolute(val weight: Int) : FontWeight

    /**
     * Relative font weight, in relation to another font style.
     * This is used for emphasized styles, i.e. if the base style has a weight of 400,
     * the emphasized style with a relative weight of 100 will have a weight of 500,
     */
    @JvmInline
    value class Relative(val relativeWeight: Int) : FontWeight
}
