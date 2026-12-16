package dev.teamoroll.android.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

/**
 * Manage Libraries screen (Settings > Metadata sources > Manage libraries).
 * Each metadata provider can be enabled or disabled independently. Retired
 * services are shown for information only and cannot be enabled.
 */
@Composable
fun LibrariesRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LibrariesScreen(
        state = state,
        onBack = onBack,
        onProviderEnabled = viewModel::setProviderEnabled,
    )
}

@Composable
fun LibrariesScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onProviderEnabled: (String, Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Manage libraries",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "intro") {
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal)) {
                Text(
                    text = "Metadata libraries",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "All Libraries search (the default) asks every enabled library at the same time and shows one result per anime. " +
                        "Disabled libraries get no network requests. At least one library must stay on to search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(state.providers, key = { it.id }) { provider ->
            val enabled = provider.available && provider.id in state.enabledProviderIds
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(provider.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = when {
                                    !provider.available -> "Not available"
                                    enabled -> "Enabled"
                                    else -> "Disabled"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (provider.available) {
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked -> onProviderEnabled(provider.id, checked) },
                            )
                        } else {
                            MetaPill("Retired")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = provider.attribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    provider.note?.let { note ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        provider.termsUrl?.let { url ->
                            Text(
                                text = "Terms: $url",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                    if (provider.id == "kitsu") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Kitsu: public read-only endpoints only. No Kitsu account, login or user list is accessed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(1.dp))
                }
            }
        }
        item(key = "playback-note") {
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp)) {
                Text("Streaming is separate", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Metadata libraries do not provide video. No licensed in-app streaming provider is bundled. " +
                        "Official external links open in the browser, and local files or completed downloads play in the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
