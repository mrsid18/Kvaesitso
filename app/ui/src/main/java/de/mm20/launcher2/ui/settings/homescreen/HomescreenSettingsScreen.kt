package de.mm20.launcher2.ui.settings.homescreen

import android.icu.text.ListFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.preferences.HomeLayout
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.launcher.availableLayouts
import de.mm20.launcher2.ui.launcher.pages
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import de.mm20.launcher2.ui.launcher.widgets.WidgetColumn
import de.mm20.launcher2.ui.locals.LocalBackStack
import kotlinx.serialization.Serializable

@Serializable
data object HomescreenSettingsRoute : NavKey

@Composable
fun HomescreenSettingsScreen() {
    val viewModel: HomescreenSettingsScreenVM =
        viewModel(factory = HomescreenSettingsScreenVM.Factory)

    val layout by viewModel.layout.collectAsStateWithLifecycle(null)
    val fixedRotation by viewModel.fixedRotation.collectAsStateWithLifecycle(null)
    val editButton by viewModel.widgetEditButton.collectAsStateWithLifecycle(null)
    val pages by viewModel.widgetPages.collectAsStateWithLifecycle(emptyMap())
    val backStack = LocalBackStack.current
    val sheets = LocalBottomSheetManager.current
    val context = LocalContext.current

    PreferenceScreen(title = stringResource(id = R.string.preference_screen_homescreen)) {
        if (availableLayouts.size > 1) {
            item {
                PreferenceCategory(stringResource(R.string.preference_home_layout)) {
                    LayoutPicker(layout, onSelect = viewModel::setLayout)
                }
            }
        }
        layout?.let { current ->
            item {
                PreferenceCategory(stringResource(current.pages.name)) {
                    current.pages.AppearancePreferences()
                }
            }
        }
        item {
            PreferenceCategory(stringResource(R.string.preference_category_every_layout)) {
                Preference(
                    title = stringResource(R.string.preference_home_apps),
                    summary = stringResource(R.string.preference_home_apps_summary),
                    onClick = { sheets.showEditFavoritesSheet() },
                )
                SwitchPreference(
                    title = stringResource(R.string.preference_layout_fixed_rotation),
                    summary = stringResource(R.string.preference_layout_fixed_rotation_summary),
                    value = fixedRotation == true,
                    onValueChanged = {
                        viewModel.setFixedRotation(it)
                    },
                )
            }
        }
        item {
            PreferenceCategory(
                title = stringResource(id = R.string.preference_category_widgets)
            ) {
                for ((target, widgets) in pages) {
                    Preference(
                        title = widgetPageTitle(target),
                        summary = if (widgets.isEmpty()) {
                            stringResource(R.string.gesture_action_widgets_empty)
                        } else {
                            ListFormatter.getInstance().format(widgets.map { it.getLabel(context) })
                        },
                        onClick = { backStack.add(EditWidgetsRoute(target)) },
                    )
                }
                SwitchPreference(
                    title = stringResource(id = R.string.preference_edit_button),
                    summary = stringResource(id = R.string.preference_widgets_edit_button_summary),
                    value = editButton == true,
                    onValueChanged = {
                        viewModel.setWidgetEditButton(it)
                    },
                )
            }
        }
    }
}

@Serializable
data class EditWidgetsRoute(val target: WidgetScreenTarget) : NavKey

@Composable
private fun widgetPageTitle(target: WidgetScreenTarget): String =
    if (target == WidgetScreenTarget.Default) stringResource(R.string.menu_edit_widgets)
    else stringResource(R.string.menu_edit_widgets_indexed, target.ordinal + 1)

@Composable
fun EditWidgetsScreen(target: WidgetScreenTarget) {
    PreferenceScreen(title = widgetPageTitle(target)) {
        item {
            WidgetColumn(
                parentId = target.id.toString(),
                editMode = true,
                onEditModeChange = {},
            )
        }
    }
}

/** A card for each layout, with a drawing of its home. Together they are one radio group. */
@Composable
private fun LayoutPicker(selected: HomeLayout?, onSelect: (HomeLayout) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(16.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (layout in availableLayouts) {
                val isSelected = layout == selected
                Column(
                    Modifier
                        .width(140.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(layout) }
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = MaterialTheme.shapes.medium,
                        )
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val phone = RoundedCornerShape(16.dp)
                    layout.pages.Preview(
                        Modifier
                            .widthIn(max = 120.dp)
                            .fillMaxWidth()
                            .aspectRatio(0.5f)
                            .clip(phone)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, phone)
                            // The card is read by its name alone
                            .clearAndSetSemantics { },
                    )
                    Row(
                        Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Text(stringResource(layout.pages.name), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}
