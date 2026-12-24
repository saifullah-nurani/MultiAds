package io.github.saifullah.nurani.ads.multi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.multi.compose.LazyAdsColumn
import io.github.saifullah.nurani.ads.multi.models.multiBannerAdConfig
import io.github.saifullah.nurani.ads.multi.models.waterfallConfig
import io.github.saifullah.nurani.ads.pangle.PangleTestIds

/**
 * A feed with a waterfall banner after every few items. Scrolling ads off and back on keeps the
 * same loaded ad; the content indices below are unaffected by the injected ads.
 */
@Composable
fun AdListScreen(onBack: () -> Unit) {
    val isIos = platform().lowercase().contains("ios")

    val admobBanner = if (isIos) "ca-app-pub-3940256099942544/2934735716" else "ca-app-pub-3940256099942544/6300978111"
    val pangleBanner = PangleTestIds.BANNER
    val inmobiBanner = if (isIos) 10000718551L else 10000718284L

    val waterfall = remember(isIos) {
        waterfallConfig {
            maxConcurrentLoads(2)
            admob(admobBanner, priority = 1)
            pangle(pangleBanner, priority = 2)
            inmobi(inmobiBanner, priority = 3)
        }
    }

    val items = remember { List(40) { "Feed item #${it + 1}" } }

    Scaffold(
        topBar = { Header(onBack) }
    ) { padding ->
        LazyAdsColumn(
            items = items,
            waterfallConfig = waterfall,
            repeatEvery = 5,
            firstAt = 3,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            adConfig = multiBannerAdConfig {
                adSize = BannerAd.Fixed(AdSize.MEDIUM_RECTANGLE)
                expandWhenReady = true
                testModeEnabled = true
                tag = "list_banner"
            },
        ) { item ->
            FeedRow(item)
        }
    }
}

@Composable
private fun FeedRow(title: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(20.dp),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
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
            text = "Feed with Ads",
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}
