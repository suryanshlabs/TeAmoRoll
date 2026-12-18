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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

/**
 * Settings > About > Open source licences.
 * Shows attribution and share-alike terms for the optional anime database.
 */
@Composable
fun OpenSourceLicensesRoute(
    onBack: () -> Unit,
) {
    OpenSourceLicensesScreen(onBack = onBack)
}

@Composable
fun OpenSourceLicensesScreen(
    onBack: () -> Unit,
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
                    text = "Open source licences",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "intro") {
            Text(
                text = "TeAmoRoll does not bundle the anime-offline-database dataset in the APK. " +
                    "The optional GitHub Anime Database source downloads a local copy on your device only when you enable it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }

        item(key = "anime-offline-database") {
            LicenseCard(title = "Anime Offline Database") {
                LicenseLine("Project: cedya77/anime-offline-database")
                LicenseLine("Original project: manami-project/anime-offline-database")
                LicenseLine("Repository: https://github.com/cedya77/anime-offline-database")
                LicenseLine("Original repository: https://github.com/manami-project/anime-offline-database")
                Spacer(Modifier.height(6.dp))
                LicenseLine(
                    "The database is made available under the Open Database License (ODbL) v1.0, " +
                        "with the contents under the Database Contents License (DbCL) v1.0.",
                )
                LicenseLine("ODbL v1.0: https://opendatacommons.org/licenses/odbl/1-0/")
                LicenseLine("DbCL v1.0: https://opendatacommons.org/licenses/dbcl/1-0/")
                LicenseLine("Full licence text: https://github.com/cedya77/anime-offline-database/blob/main/LICENSE")
                Spacer(Modifier.height(6.dp))
                LicenseLine(
                    "Attribution must name both cedya77/anime-offline-database and manami-project. " +
                        "The dataset is a continuation of the archived manami-project dataset.",
                )
                Spacer(Modifier.height(6.dp))
                LicenseLine(
                    "Share-alike: if you redistribute the database or a modified version of it, " +
                        "you must keep it under the ODbL v1.0, keep the attribution, and not apply " +
                        "technical measures that restrict others from using it. TeAmoRoll stores a " +
                        "personal local copy on the device and does not redistribute the database.",
                )
                Spacer(Modifier.height(6.dp))
                LicenseLine(
                    "TeAmoRoll is not affiliated with cedya77/anime-offline-database or manami-project. " +
                        "The source is metadata only and supplies no streaming or playback links.",
                )
            }
        }

        item(key = "metadata-sources") {
            LicenseCard(title = "Metadata providers used by TeAmoRoll") {
                LicenseLine("Tenrai: https://api.tenrai.org/v1 — unofficial MyAnimeList-compatible metadata. TeAmoRoll is not affiliated with Tenrai or MyAnimeList.")
                Spacer(Modifier.height(6.dp))
                LicenseLine("Kitsu: https://kitsu.io/api/edge — public read-only metadata API. TeAmoRoll is not affiliated with Kitsu.")
                Spacer(Modifier.height(6.dp))
                LicenseLine(
                    "Other libraries and their licence texts keep their own terms. " +
                        "Tenrai and Kitsu are metadata sources only and do not provide licensed anime playback.",
                )
            }
        }
    }
}

@Composable
private fun LicenseCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun LicenseLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}
