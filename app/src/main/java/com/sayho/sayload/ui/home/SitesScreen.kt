package com.sayho.sayload.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.sayho.sayload.i18n.Tr
import com.sayho.sayload.ui.BrowserBus
import com.sayho.sayload.ui.components.BrandIcon

/** Full list of supported sites ("show all"). */
@Composable
fun SitesScreen(navController: NavController) {
    Column(Modifier.fillMaxSize()) {
        Text(
            Tr.t("المنصات المدعومة"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(20.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(defaultPlatforms) { p ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable {
                            BrowserBus.open(p.url)
                            navController.navigate("browser")
                        }
                        .padding(6.dp)
                ) {
                    BrandIcon(p.url, 56.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(Tr.t(p.name), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}
