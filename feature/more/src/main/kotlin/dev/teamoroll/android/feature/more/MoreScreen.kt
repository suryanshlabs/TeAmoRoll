package dev.teamoroll.android.feature.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.teamoroll.android.core.designsystem.component.BrandLogo
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

@Composable
fun MoreRoute(
    onNavigate: (String) -> Unit,
    viewModel: MoreViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle()
    MoreScreen(
        state = state.value,
        onNavigate = onNavigate,
        onBack = viewModel::onBack,
    )
}

@Composable
private fun MoreScreen(
    state: MoreUiState,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "More",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "brand") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandLogo(size = 44.dp)
                Spacer(Modifier.width(TeAmoSpacing.md))
                Column {
                    Text(
                        "TeAmoRoll",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Multi-engine personal platform",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "content") {
            Text(
                "CONTENT",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(vertical = TeAmoSpacing.xs)) {
                    MoreMenuRow(
                        icon = Icons.Outlined.Animation,
                        title = "Library",
                        subtitle = "Saved anime and reading content",
                        onClick = { onNavigate("library") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.History,
                        title = "Downloads",
                        subtitle = "Offline media and packages",
                        onClick = { onNavigate("downloads") },
                    )
                }
            }
        }

        item(key = "modules") {
            Spacer(Modifier.height(TeAmoSpacing.lg))
            Text(
                "MODULES",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(vertical = TeAmoSpacing.xs)) {
                    MoreMenuRow(
                        icon = Icons.Outlined.Web,
                        title = "Modules",
                        subtitle = "Extensions, providers and integrations",
                        onClick = { onNavigate("more/modules") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Web,
                        title = "Source repositories",
                        subtitle = "Curated and manual repository lists",
                        onClick = { onNavigate("more/source-repositories") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Palette,
                        title = "DNS & privacy",
                        subtitle = "Ad, tracker and content filtering",
                        onClick = { onNavigate("more/dns-privacy") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Lan,
                        title = "Browser",
                        subtitle = "In-app website browser",
                        onClick = { onNavigate("more/browser") },
                    )
                }
            }
        }

        item(key = "device") {
            Spacer(Modifier.height(TeAmoSpacing.lg))
            Text(
                "DEVICE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(vertical = TeAmoSpacing.xs)) {
                    MoreMenuRow(
                        icon = Icons.Outlined.PermMedia,
                        title = "Permissions",
                        subtitle = "App permissions and states",
                        onClick = { onNavigate("more/permissions") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Download,
                        title = "Data & storage",
                        subtitle = "Cache, downloads and storage usage",
                        onClick = { onNavigate("more/data-storage") },
                    )
                }
            }
        }

        item(key = "support") {
            Spacer(Modifier.height(TeAmoSpacing.lg))
            Text(
                "SUPPORT",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(vertical = TeAmoSpacing.xs)) {
                    MoreMenuRow(
                        icon = Icons.Outlined.Warning,
                        title = "Error & logs",
                        subtitle = "Recent errors and diagnostic report",
                        onClick = { onNavigate("settings/logs") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Settings,
                        title = "Settings",
                        subtitle = "Playback, downloads, sources, storage",
                        onClick = { onNavigate("settings") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.TableChart,
                        title = "About",
                        subtitle = "Version and app information",
                        onClick = { onNavigate("more/about") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal))
                    MoreMenuRow(
                        icon = Icons.Outlined.Animation,
                        title = "Open-source licences",
                        subtitle = "Third-party data and licence attribution",
                        onClick = { onNavigate("settings/licenses") },
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = TeAmoSpacing.sm),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}
