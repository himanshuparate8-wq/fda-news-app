package com.fdaranews.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Immutable
data class MarketLink(val label: String, val url: String)

@Immutable
data class MarketCard(
    val id: String,
    val market: String,
    val agency: String,
    val region: String,
    val module1Admin: String,
    val labellingLanguage: String,
    val localAgent: String,
    val fees: String,
    val postApprovalFramework: String,
    val links: List<MarketLink>,
)

@Immutable
data class MarketLibraryData(
    val lastVerified: String,
    val disclaimer: String,
    val markets: List<MarketCard>,
)

object MarketLibrary {
    fun parse(jsonText: String): MarketLibraryData {
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("markets")
        val list = ArrayList<MarketCard>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val linksArr = o.getJSONArray("links")
            val links = ArrayList<MarketLink>(linksArr.length())
            for (j in 0 until linksArr.length()) {
                val lo = linksArr.getJSONObject(j)
                links.add(MarketLink(lo.getString("label"), lo.getString("url")))
            }
            list.add(
                MarketCard(
                    id = o.getString("id"),
                    market = o.getString("market"),
                    agency = o.getString("agency"),
                    region = o.getString("region"),
                    module1Admin = o.getString("module1Admin"),
                    labellingLanguage = o.getString("labellingLanguage"),
                    localAgent = o.getString("localAgent"),
                    fees = o.getString("fees"),
                    postApprovalFramework = o.getString("postApprovalFramework"),
                    links = links,
                )
            )
        }
        return MarketLibraryData(
            lastVerified = root.getString("lastVerified"),
            disclaimer = root.getString("disclaimer"),
            markets = list,
        )
    }

    fun load(context: Context): MarketLibraryData {
        val text = context.assets.open("market_library.json").bufferedReader().use { it.readText() }
        return parse(text)
    }

    fun filter(cards: List<MarketCard>, query: String): List<MarketCard> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return cards
        return cards.filter { c ->
            c.market.lowercase().contains(q) ||
                c.agency.lowercase().contains(q) ||
                c.region.lowercase().contains(q) ||
                c.module1Admin.lowercase().contains(q) ||
                c.labellingLanguage.lowercase().contains(q) ||
                c.localAgent.lowercase().contains(q) ||
                c.fees.lowercase().contains(q) ||
                c.postApprovalFramework.lowercase().contains(q)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketLibraryScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val data = remember { MarketLibrary.load(context) }
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(data.markets.firstOrNull()?.id) }
    val filtered = remember(data, query) { MarketLibrary.filter(data.markets, query) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Market requirement library", style = MaterialTheme.typography.titleLarge) }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(RegSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
        ) {
            item(key = "banner") {
                Surface(
                    color = sem.infoContainer,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(data.disclaimer, style = MaterialTheme.typography.bodySmall, color = sem.info, fontWeight = FontWeight.Medium)
                        Text("Last verified " + data.lastVerified, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search market, agency, PAS, Type IB, Level I…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(RegRadius.card),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(filtered, key = { it.id }) { card ->
                val expanded = expandedId == card.id || query.isNotBlank()
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(RegRadius.card),
                    border = regBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { expandedId = if (expandedId == card.id) null else card.id },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(card.market, style = MaterialTheme.typography.titleMedium)
                                Text(card.agency + " · " + card.region, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Icon(
                                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                tint = colors.onSurfaceVariant
                            )
                        }
                        if (expanded) {
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                            MarketField("Module 1 & regional admin", card.module1Admin)
                            MarketField("Labelling & language", card.labellingLanguage)
                            MarketField("Local agent / representative", card.localAgent)
                            MarketField("Fees basics", card.fees)
                            MarketField("Post-approval changes", card.postApprovalFramework)
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                            Text("Official links", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (lk in card.links) {
                                    Text(
                                        text = "↗ " + lk.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.tertiary,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.fillMaxWidth()
                                            .clickable { try { androidx.browser.customtabs.CustomTabsIntent.Builder().build().launchUrl(context, android.net.Uri.parse(lk.url)) } catch (_: Exception) { try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(lk.url))) } catch (_: Exception) {} } }
                                            .padding(vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Text("No markets match \"" + query + "\".", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MarketField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
