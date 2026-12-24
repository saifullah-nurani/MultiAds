package io.github.saifullah.nurani.ads.multi

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saifullah.nurani.ads.core.AdBadgePosition
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import io.github.saifullah.nurani.ads.core.nativeAdTemplate
import io.github.saifullah.nurani.ads.multi.compose.MultiNativeAd
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig
import io.github.saifullah.nurani.ads.multi.models.waterfallConfig

private val templates = listOf(
    "Small" to NativeAdTemplate.SMALL,
    "Text" to NativeAdTemplate.TEXT,
    "App" to NativeAdTemplate.APP,
    "Side" to NativeAdTemplate.SIDE,
    "Tile" to NativeAdTemplate.TILE,
    "Medium" to NativeAdTemplate.MEDIUM,
    "Large" to NativeAdTemplate.LARGE,
    "Feed" to NativeAdTemplate.FEED,
    "Article" to NativeAdTemplate.ARTICLE,
    "Own layout" to nativeAdTemplate {
        media(heightDp = 200)
        row {
            icon(sizeDp = 48)
            column {
                headline(maxLines = 1)
                rating()
            }
            button()
        }
        body(maxLines = 2)
    },
)

/**
 * One native ad to try the templates and label positions on, and one with its own colours. A new
 * look only redraws the loaded ad; it does not ask for another one.
 */
@Composable
fun NativeAdScreen(onBack: () -> Unit) {
    // testModeEnabled swaps this for AdMob's native test unit on each platform.
    val nativeWaterfall = remember {
        waterfallConfig {
            maxConcurrentLoads(1)
            admob("ca-app-pub-3940256099942544/2247696110", priority = 1)
        }
    }
    var template by remember { mutableStateOf(templates.first()) }
    var badge by remember { mutableStateOf(AdBadgePosition.TOP_START) }

    Scaffold(topBar = { Header(onBack, "Native Ads") }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Choices(templates, template, { it.first }) { template = it }
            Choices(AdBadgePosition.entries, badge, { it.name }) { badge = it }

            MultiNativeAd(
                waterfallConfig = nativeWaterfall,
                config = multiNativeAdConfig {
                    style = NativeAdStyle(template = template.second, badgePosition = badge)
                    testModeEnabled = true
                },
            )

            TemplateCard("With its own colours") {
                MultiNativeAd(
                    waterfallConfig = nativeWaterfall,
                    config = multiNativeAdConfig {
                        style = NativeAdStyle(
                            template = NativeAdTemplate.LARGE,
                            badgeText = "Sponsored",
                            badgePosition = AdBadgePosition.TOP_END,
                            backgroundColor = Color(0xFF26262B),
                            headlineColor = Color(0xFFECECEC),
                            bodyColor = Color(0xFFB0B0B0),
                            borderColor = Color(0xFF4A4A52),
                            headlineSizeSp = 17,
                            callToActionCornerRadiusDp = 20,
                        )
                        testModeEnabled = true
                    },
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(name(option)) })
        }
    }
}

@Composable
private fun TemplateCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun Header(onBack: () -> Unit, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(WindowInsets.statusBars.asPaddingValues())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onBack, shape = RoundedCornerShape(12.dp)) {
            Text("Back")
        }
        Text(
            text = title,
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}
