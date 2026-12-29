package de.mm20.launcher2.ui.launcher.search.unitconverter

import de.mm20.launcher2.ui.R
import de.mm20.launcher2.unitconverter.Dimension

fun getDimensionIcon(dimension: Dimension): Int {
    return when (dimension) {
        Dimension.Mass -> R.drawable.weight_24px
        Dimension.Length -> R.drawable.straighten_24px
        Dimension.Velocity -> R.drawable.speed_24px
        Dimension.Volume -> R.drawable.deployed_code_24px
        Dimension.Area -> R.drawable.square_foot_24px
        Dimension.Currency -> R.drawable.payments_24px
        Dimension.Data -> R.drawable.hard_disk_24px
        Dimension.Bitrate -> TODO()
        Dimension.Pressure -> TODO()
        Dimension.Energy -> R.drawable.bolt_24px
        Dimension.Frequency -> TODO()
        Dimension.Temperature -> R.drawable.device_thermostat_24px
        Dimension.Time -> R.drawable.schedule_24px
    }
}
