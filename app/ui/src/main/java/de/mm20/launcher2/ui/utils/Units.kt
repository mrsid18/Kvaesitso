package de.mm20.launcher2.ui.utils

import android.content.Context
import android.icu.number.NumberFormatter
import android.icu.number.Precision
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.preferences.MeasurementSystem
import de.mm20.launcher2.ui.R
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale



internal fun formatWindSpeed(
    context: Context,
    metersPerSecond: Float,
    measurementSystem: MeasurementSystem,
): String {
    if (measurementSystem == MeasurementSystem.UnitedStates || measurementSystem == MeasurementSystem.UnitedKingdom) {
        return formatMpH(context, metersPerSecond * 2.2369f)
    } else if (measurementSystem == MeasurementSystem.MetricScientific) {
        return formatMps(context, metersPerSecond)
    } else {
        return formatKmH(context, metersPerSecond * 3.6f)
    }
}

private fun formatKmH(
    context: Context,
    kmH: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(0))
            .format(Measure(kmH, MeasureUnit.KILOMETER_PER_HOUR)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 0
        }.format(kmH)
        return "$formatted ${context.getString(R.string.unit_kilometer_per_hour_symbol)}"
    }
}

private fun formatMpH(
    context: Context,
    mph: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(0))
            .format(Measure(mph, MeasureUnit.MILE_PER_HOUR)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 0
        }.format(mph)
        return "$formatted ${context.getString(R.string.unit_mile_per_hour_symbol)}"
    }
}

private fun formatMps(
    context: Context,
    mps: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(0))
            .format(Measure(mps, MeasureUnit.METER_PER_SECOND)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 0
        }.format(mps)
        return "$formatted ${context.getString(R.string.unit_meter_per_second_symbol)}"
    }
}

internal fun formatTemperature(
    context: Context,
    kelvins: Float,
    measurementSystem: MeasurementSystem,
): String {
    if (measurementSystem == MeasurementSystem.UnitedStates) {
        return formatFahrenheit(context, kelvins * 9f / 5f - 459.67f)
    } else {
        return formatCelsius(context, kelvins + -273.15f)
    }
}

private fun formatCelsius(
    context: Context,
    celsius: Float,
): String {
    val formatted = NumberFormat.getInstance().apply {
        maximumFractionDigits = 0
    }.format(celsius)
    return "$formatted°"
}

private fun formatFahrenheit(
    context: Context,
    fahrenheit: Float,
): String {
    val formatted = NumberFormat.getInstance().apply {
        maximumFractionDigits = 0
    }.format(fahrenheit)
    return "$formatted°"

}

internal fun formatPercent(
    percent: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(0))
            .format(Measure(percent, MeasureUnit.PERCENT)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 0
        }.format(percent)
        return "$formatted %"
    }
}

internal fun formatPrecipitation(
    context: Context,
    millimeters: Float,
    measurementSystem: MeasurementSystem,
): String {
    if (measurementSystem == MeasurementSystem.UnitedStates) {
        return formatInches(context, millimeters / 25.4f)
    } else {
        return formatMillimeters(context, millimeters)
    }
}

private fun formatMillimeters(
    context: Context,
    millimeters: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(1))
            .format(Measure(millimeters, MeasureUnit.MILLIMETER)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 1
        }.format(millimeters)
        return "$formatted ${context.getString(R.string.unit_millimeter_symbol)}"
    }
}

private fun formatInches(
    context: Context,
    inches: Float,
): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(1))
            .format(Measure(inches, MeasureUnit.INCH)).toString()
    } else {
        val formatted = NumberFormat.getInstance().apply {
            maximumFractionDigits = 1
        }.format(inches)
        return "$formatted ${context.getString(R.string.unit_inch_symbol)}"
    }
}

internal fun formatFileSize(context: Context, bytes: Long): String {
    if (isAtLeastApiLevel(30)) {
        return NumberFormatter
            .withLocale(
                Locale.getDefault()
            ).unitWidth(NumberFormatter.UnitWidth.NARROW)
            .precision(Precision.maxFraction(1))
            .format(
                Measure(
                    when {
                        bytes < 1000L -> bytes
                        bytes < 1000000L -> bytes / 1000.0
                        bytes < 1000000000L -> bytes / 1000000.0
                        bytes < 1000000000000L -> bytes / 1000000000.0
                        else -> bytes / 1000000000000.0
                    }, when {
                        bytes < 1000L -> MeasureUnit.BYTE
                        bytes < 1000000L -> MeasureUnit.KILOBYTE
                        bytes < 1000000000L -> MeasureUnit.MEGABYTE
                        bytes < 1000000000000L -> MeasureUnit.GIGABYTE
                        else -> MeasureUnit.TERABYTE
                    }
                )
            ).toString()
    } else {
        return when {
            bytes < 1000L -> "$bytes ${context.getString(R.string.unit_byte_symbol)}"
            bytes < 1000000L -> "${DecimalFormat("#,##0.#").format(bytes / 1000.0)} ${
                context.getString(
                    R.string.unit_kilobyte_symbol
                )
            }"

            bytes < 1000000000L -> "${DecimalFormat("#,##0.#").format(bytes / 1000000.0)} ${
                context.getString(
                    R.string.unit_megabyte_symbol
                )
            }"

            bytes < 1000000000000L -> "${DecimalFormat("#,##0.#").format(bytes / 1000000000.0)} ${
                context.getString(
                    R.string.unit_gigabyte_symbol
                )
            }"

            else -> "${DecimalFormat("#,##0.#").format(bytes / 1000000000000.0)} ${
                context.getString(
                    R.string.unit_terabyte_symbol
                )
            }"
        }
    }
}