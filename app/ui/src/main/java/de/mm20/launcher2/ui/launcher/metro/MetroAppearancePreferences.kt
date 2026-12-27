package de.mm20.launcher2.ui.launcher.metro

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.MetroLook
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.launcher.minimal.WallpaperStandIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal class MetroAppearanceVM : ViewModel(), KoinComponent {
    private val uiSettings: UiSettings by inject()

    val look = uiSettings.homeScreenMetroLook
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setLook(look: MetroLook) = uiSettings.setHomeScreenMetroLook(look)
}

@Composable
internal fun MetroAppearancePreferences() {
    val viewModel: MetroAppearanceVM = viewModel()
    val current by viewModel.look.collectAsStateWithLifecycle()
    val look = current ?: return
    ListPreference(
        title = stringResource(R.string.preference_metro_look),
        items = MetroLook.entries.map { stringResource(it.label) to it },
        value = look,
        onValueChanged = { viewModel.setLook(it) },
        itemLabel = { (label, item) ->
            Text(label, Modifier.weight(1f))
            MetroLookSwatch(item)
        },
    )
}

/** Two tiles of [look] on its ground for the settings, in the colors of the day, as the looks differ most then. */
@Composable
private fun MetroLookSwatch(look: MetroLook) {
    val palette = metroPalette(look, MetroSky.Day)
    val shape = RoundedCornerShape(8.dp)
    val photo = if (look != MetroLook.Wallpaper) Modifier else Modifier.background(WallpaperStandIn)
    Row(
        Modifier
            .size(width = 48.dp, height = 40.dp)
            .clip(shape)
            .then(photo)
            .background(palette.ground)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(5.dp)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (row in listOf(1, 4)) {
            Box(Modifier.weight(1f).fillMaxHeight().background(palette.row(row), RoundedCornerShape(4.dp)))
        }
    }
}

@get:StringRes
private val MetroLook.label: Int
    get() = when (this) {
        MetroLook.Sky -> R.string.metro_look_sky
        MetroLook.Black -> R.string.metro_look_black
        MetroLook.Wallpaper -> R.string.wallpaper
    }
