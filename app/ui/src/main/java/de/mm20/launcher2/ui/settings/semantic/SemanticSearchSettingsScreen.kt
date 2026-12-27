package de.mm20.launcher2.ui.settings.semantic

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.semantic.SemanticError
import de.mm20.launcher2.semantic.SemanticIndexStatus
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.SmallMessage
import de.mm20.launcher2.ui.component.preferences.GuardedPreference
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.component.preferences.TextPreference
import kotlinx.serialization.Serializable

@Serializable
data object SemanticSearchSettingsRoute : NavKey

/** Since Android 17, apps need it to connect to devices on the local network. */
private fun isLocalNetworkBlocked(context: Context): Boolean = isAtLeastApiLevel(37) &&
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED

@Composable
fun SemanticSearchSettingsScreen() {
    val viewModel: SemanticSearchSettingsScreenVM = viewModel()
    val context = LocalContext.current
    val activity = LocalActivity.current

    val config by viewModel.config.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val hasVault by viewModel.hasVault.collectAsStateWithLifecycle()

    var blocked by remember { mutableStateOf(isLocalNetworkBlocked(context)) }
    LifecycleResumeEffect(Unit) {
        blocked = isLocalNetworkBlocked(context)
        onPauseOrDispose {}
    }
    var testAfterwards by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        blocked = !granted
        if (granted) viewModel.requestIndex()
        // Also without it, as an address over a VPN works
        if (testAfterwards) viewModel.testConnection()
        testAfterwards = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) viewModel.importDescriptions(it)
    }
    var confirmDelete by remember { mutableStateOf(false) }

    val url = config?.url.orEmpty()
    val model = config?.model.orEmpty()
    val notSet = stringResource(R.string.preference_semantic_search_not_set)
    val test = viewModel.test

    PreferenceScreen(title = stringResource(R.string.preference_semantic_search)) {
        item {
            SmallMessage(
                Modifier.fillMaxWidth(),
                R.drawable.info_24px,
                stringResource(R.string.preference_semantic_search_privacy) +
                        if (hasVault) "" else "\n\n" + stringResource(R.string.preference_semantic_search_no_vault),
            )
        }
        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.preference_semantic_search),
                    summary = stringResource(R.string.preference_semantic_search_switch_summary),
                    value = config?.enabled == true,
                    onValueChanged = {
                        viewModel.setEnabled(it)
                        if (it && url.isNotBlank() && blocked) {
                            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                        }
                    },
                )
            }
        }
        item {
            PreferenceCategory {
                TextPreference(
                    title = stringResource(R.string.preference_semantic_search_url),
                    value = url,
                    summary = url.ifEmpty { notSet },
                    placeholder = "http://computer:11434/v1",
                    onValueChanged = viewModel::setUrl,
                )
                TextPreference(
                    title = stringResource(R.string.preference_semantic_search_model),
                    value = model,
                    summary = model.ifEmpty { notSet },
                    onValueChanged = viewModel::setModel,
                )
                TextPreference(
                    title = stringResource(R.string.preference_semantic_search_key),
                    value = config?.apiKey.orEmpty(),
                    summary = if (config?.apiKey.isNullOrEmpty()) notSet
                    else stringResource(R.string.preference_semantic_search_key_set),
                    isSecret = true,
                    onValueChanged = viewModel::setApiKey,
                )
                GuardedPreference(
                    locked = blocked && test == ConnectionTest.Done(SemanticError.Unreachable),
                    description = stringResource(R.string.preference_semantic_search_local_network),
                    onUnlock = {
                        // Once refused for good, Android no longer asks
                        if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK) == true) {
                            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                        } else {
                            context.tryStartActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    "package:${context.packageName}".toUri(),
                                )
                            )
                        }
                    },
                ) {
                    Preference(
                        title = stringResource(R.string.preference_semantic_search_test),
                        summary = stringResource(
                            when (test) {
                                null -> R.string.preference_semantic_search_test_summary
                                ConnectionTest.Running -> R.string.preference_semantic_search_testing
                                is ConnectionTest.Done -> test.error?.message
                                    ?: R.string.preference_semantic_search_test_success
                            }
                        ),
                        enabled = url.isNotBlank() && model.isNotBlank() && test != ConnectionTest.Running,
                        onClick = {
                            if (blocked) {
                                testAfterwards = true
                                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                            } else viewModel.testConnection()
                        },
                    )
                }
            }
        }
        item {
            PreferenceCategory(title = stringResource(R.string.preference_semantic_search_index)) {
                Preference(
                    title = stringResource(R.string.preference_semantic_search_update),
                    summary = statusText(status),
                    enabled = config?.isUsable == true && !status.isIndexing,
                    onClick = { viewModel.requestIndex() },
                )
                val imported = viewModel.imported
                Preference(
                    title = stringResource(R.string.preference_semantic_search_import),
                    summary = imported?.fold(
                        onSuccess = {
                            pluralStringResource(R.plurals.preference_semantic_search_imported, it, it)
                        },
                        onFailure = {
                            stringResource(
                                if (it is IllegalArgumentException) R.string.preference_semantic_search_import_invalid
                                else R.string.minimal_plans_failed
                            )
                        },
                    ) ?: stringResource(R.string.preference_semantic_search_import_summary),
                    // Some file apps don't know the type of JSON
                    onClick = { picker.launch(arrayOf("application/json", "application/octet-stream")) },
                )
                Preference(
                    title = stringResource(R.string.preference_semantic_search_delete),
                    summary = stringResource(R.string.preference_semantic_search_delete_summary),
                    onClick = { confirmDelete = true },
                )
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        text = { Text(stringResource(R.string.preference_semantic_search_delete_confirm)) },
        confirmButton = {
            TextButton(onClick = {
                viewModel.deleteIndex()
                confirmDelete = false
            }) { Text(stringResource(R.string.preference_semantic_search_delete)) }
        },
        dismissButton = {
            TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

private val SemanticError.message
    get() = when (this) {
        SemanticError.Unreachable -> R.string.preference_semantic_search_unreachable
        SemanticError.Unauthorized -> R.string.preference_semantic_search_unauthorized
        SemanticError.ModelNotFound -> R.string.preference_semantic_search_model_not_found
        SemanticError.BadResponse -> R.string.preference_semantic_search_bad_response
    }

@Composable
private fun statusText(status: SemanticIndexStatus): String {
    if (status.isIndexing) return stringResource(R.string.preference_semantic_search_indexing)
    status.lastError?.let { return stringResource(it.message) }
    val indexed = status.lastIndexed ?: return stringResource(R.string.preference_semantic_search_not_indexed)
    val now = System.currentTimeMillis()
    return stringResource(
        R.string.preference_semantic_search_status,
        pluralStringResource(R.plurals.preference_semantic_search_items, status.entries, status.entries),
        if (now - indexed < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.preference_semantic_search_just_now)
        else DateUtils.getRelativeTimeSpanString(indexed, now, DateUtils.MINUTE_IN_MILLIS).toString(),
    )
}
