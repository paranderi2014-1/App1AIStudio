package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.catalog.JudicialVenue
import com.example.data.catalog.OfficialLegalPortal
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.catalog.SourceHierarchyLevel
import com.example.data.catalog.SourceVerificationStatus
import com.example.data.notifications.LegalNotificationPlanner
import com.example.data.remote.CongressProbeResponse
import com.example.data.remote.SourceProbeResult
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusUnavailableColor
import com.example.ui.theme.StatusVerifiedColor
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficialPortalsScreen(
    probeResults: Map<String, SourceProbeResult>,
    probingPortalId: String?,
    congressProbe: CongressProbeResponse?,
    isProbingCongress: Boolean,
    onProbePortal: (OfficialLegalPortal) -> Unit,
    onProbeCongressApi: (String) -> Unit,
    onConsultPortalInChat: (String) -> Unit
) {
    val context = LocalContext.current
    var search by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Todos") }
    var pendingExternalPortal by remember { mutableStateOf<OfficialLegalPortal?>(null) }

    val categories = listOf(
        "Todos",
        "Publicación Oficial",
        "Legislación",
        "Jurisprudencia",
        "Gestión",
        "Trámites",
        "Datos Abiertos",
        "Entes y Reguladores",
        "Tratados e Internacional",
        "Electoral y Municipal",
        "Académico y Estatutos",
        "Institucional"
    )

    val filtered = remember(search, selectedCategory) {
        ParaguayLegalCatalog.officialPortals.filter { portal ->
            val catOk = selectedCategory == "Todos" || portal.category == selectedCategory
            val qOk = search.isBlank() ||
                portal.title.contains(search, ignoreCase = true) ||
                portal.institution.contains(search, ignoreCase = true) ||
                portal.description.contains(search, ignoreCase = true) ||
                portal.url.contains(search, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar en ${ParaguayLegalCatalog.officialPortals.size} portales (Gaceta, BACN, CSJ, DNCP, DNIT)…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("portals_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    modifier = Modifier.testTag("portal_cat_$cat")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Bloque API Datos Abiertos Congreso Nacional (CC BY 4.0)
            item(key = "congress_opendata_probe") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("API Datos Abiertos Congreso (CC BY 4.0)", style = MaterialTheme.typography.titleSmall)
                            GoldStatusBadge(
                                label = when {
                                    congressProbe == null -> "Documentada · No probada"
                                    congressProbe.success -> "HTTP ${congressProbe.httpCode} · ${congressProbe.latencyMs}ms"
                                    else -> "Error/No disponible"
                                },
                                color = when {
                                    congressProbe == null -> StatusEstimatedColor
                                    congressProbe.success -> StatusVerifiedColor
                                    else -> StatusUnavailableColor
                                }
                            )
                        }
                        Text(
                            text = "Endpoint: ${ParaguayLegalCatalog.CONGRESS_API_BASE}{ley | proyecto}. Prueba en vivo sin inventar registros si no responde.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onProbeCongressApi("ley") },
                                enabled = !isProbingCongress,
                                modifier = Modifier.weight(1f).testTag("probe_congress_ley")
                            ) {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Probar /ley")
                            }
                            OutlinedButton(
                                onClick = { onProbeCongressApi("proyecto") },
                                enabled = !isProbingCongress,
                                modifier = Modifier.weight(1f).testTag("probe_congress_proyecto")
                            ) {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Probar /proyecto")
                            }
                        }
                        if (isProbingCongress) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        congressProbe?.let { probe ->
                            if (!probe.errorDetail.isNullOrBlank()) {
                                Text(
                                    text = probe.errorDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (probe.success) MaterialTheme.colorScheme.primary else StatusUnavailableColor
                                )
                            }
                            probe.items.take(4).forEach { item ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("${item.kind} · ${item.title}", style = MaterialTheme.typography.labelMedium)
                                        Text(item.rawSummary, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(filtered, key = { it.id }) { portal ->
                val probe = probeResults[portal.id]
                val isProbingThis = probingPortalId == portal.id

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GoldStatusBadge(
                                label = portal.hierarchyLevel.label,
                                color = if (portal.hierarchyLevel == SourceHierarchyLevel.NIVEL_1_GACETA_OFICIAL) StatusVerifiedColor else StatusEstimatedColor
                            )
                            GoldStatusBadge(
                                label = when {
                                    probe != null && probe.reachable -> "HTTP ${probe.httpCode} (${probe.latencyMs}ms)"
                                    probe != null && !probe.reachable -> "Sin acceso / Error"
                                    else -> portal.verificationStatus.label
                                },
                                color = when {
                                    probe != null && probe.reachable -> StatusVerifiedColor
                                    probe != null && !probe.reachable -> StatusUnavailableColor
                                    portal.verificationStatus == SourceVerificationStatus.DOCUMENTADO_NO_PROBADO -> StatusReviewRequiredColor
                                    else -> StatusPendingColor
                                }
                            )
                        }

                        Text(portal.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${portal.institution} · Frecuencia: ${portal.vigilanceFrequency}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = portal.url,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = portal.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (portal.technicalObservation.isNotBlank()) {
                            Text(
                                text = "Nota técnica: ${portal.technicalObservation}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusPendingColor
                            )
                        }
                        if (probe != null) {
                            Text(
                                text = probe.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (probe.reachable) StatusVerifiedColor else StatusUnavailableColor
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onProbePortal(portal) },
                                enabled = !isProbingThis
                            ) {
                                if (isProbingThis) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sondear")
                            }
                            TextButton(onClick = {
                                onConsultPortalInChat(
                                    "Investiga normativa oficial o criterio vigente en ${portal.url} (${portal.title}) sobre: "
                                )
                            }) {
                                Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copiloto")
                            }
                            TextButton(
                                onClick = { pendingExternalPortal = portal },
                                modifier = Modifier.testTag("open_portal_${portal.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Abrir")
                            }
                        }
                    }
                }
            }
        }
    }

    val targetPortal = pendingExternalPortal
    if (targetPortal != null) {
        AlertDialog(
            onDismissRequest = { pendingExternalPortal = null },
            title = { Text("Saliendo a portal externo") },
            text = {
                Text(
                    "Estás a punto de abrir un enlace externo oficial fuera de Corporate Gold:\n\n${targetPortal.title}\n${targetPortal.url}\n\nVerifica siempre fecha de edición y certificado HTTPS del organismo emisor."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val url = targetPortal.url
                    pendingExternalPortal = null
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No hay un navegador disponible en el dispositivo.", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Abrir en navegador")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalPortal = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
fun JudicialCourtsMapScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by rememberSaveable { mutableStateOf("") }
    var selectedRegion by rememberSaveable { mutableStateOf("Todas") }
    var selectedVenueId by rememberSaveable { mutableStateOf(ParaguayLegalCatalog.judicialVenues.first().id) }
    var mapTypeName by rememberSaveable { mutableStateOf(MapType.NORMAL.name) }
    var showParaguayOverview by rememberSaveable { mutableStateOf(false) }

    val regions = listOf("Todas", "Capital y Central", "Región Oriental", "Norte y Chaco")
    val mapType = remember(mapTypeName) {
        MapType.entries.firstOrNull { it.name == mapTypeName } ?: MapType.NORMAL
    }

    val filteredVenues = remember(search, selectedRegion) {
        ParaguayLegalCatalog.judicialVenues.filter { venue ->
            val regionOk = selectedRegion == "Todas" || venue.region == selectedRegion
            val qOk = search.isBlank() ||
                venue.name.contains(search, ignoreCase = true) ||
                venue.city.contains(search, ignoreCase = true) ||
                venue.circunscripcion.contains(search, ignoreCase = true) ||
                venue.services.contains(search, ignoreCase = true)
            regionOk && qOk
        }
    }

    val selectedVenue: JudicialVenue = remember(selectedVenueId, filteredVenues) {
        filteredVenues.firstOrNull { it.id == selectedVenueId }
            ?: filteredVenues.firstOrNull()
            ?: ParaguayLegalCatalog.judicialVenues.first()
    }

    val mapsKeyConfigured = remember {
        LegalNotificationPlanner.isMapsApiKeyConfigured(BuildConfig.MAPS_API_KEY)
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(selectedVenue.latitude, selectedVenue.longitude),
            12f
        )
    }

    LaunchedEffect(selectedVenue.id, showParaguayOverview) {
        if (showParaguayOverview) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(-23.4425, -58.4438),
                    5.8f
                )
            )
        } else {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(selectedVenue.latitude, selectedVenue.longitude),
                    13.5f
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(stringResource(R.string.courts_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("courts_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            regions.forEach { region ->
                FilterChip(
                    selected = selectedRegion == region,
                    onClick = {
                        selectedRegion = region
                        showParaguayOverview = false
                    },
                    label = { Text(region) },
                    modifier = Modifier.testTag("court_region_$region")
                )
            }
        }

        if (filteredVenues.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sin sedes coincidentes para \"$search\".",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            search = ""
                            selectedRegion = "Todas"
                        },
                        modifier = Modifier.testTag("courts_clear_filters_button")
                    ) {
                        Text("Limpiar filtros")
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filteredVenues, key = { it.id }) { venue ->
                    FilterChip(
                        selected = venue.id == selectedVenue.id && !showParaguayOverview,
                        onClick = {
                            showParaguayOverview = false
                            selectedVenueId = venue.id
                        },
                        label = { Text(venue.city) },
                        leadingIcon = {
                            Icon(Icons.Outlined.AccountBalance, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier.testTag("court_city_chip_${venue.id}")
                    )
                }
            }
        }

        if (mapsKeyConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = {
                        showParaguayOverview = !showParaguayOverview
                        if (showParaguayOverview) {
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(LatLng(-23.4425, -58.4438), 5.8f)
                                )
                            }
                        }
                    },
                    label = { Text(if (showParaguayOverview) "Acercar sede" else "Ver todo Paraguay") },
                    leadingIcon = { Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    modifier = Modifier.testTag("courts_overview_chip")
                )
                listOf(
                    MapType.NORMAL to "Mapa",
                    MapType.HYBRID to "Híbrido",
                    MapType.TERRAIN to "Relieve"
                ).forEach { (type, label) ->
                    FilterChip(
                        selected = mapType == type,
                        onClick = { mapTypeName = type.name },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
        ) {
            if (mapsKeyConfigured) {
                GoogleMap(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("judicial_google_map"),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(mapType = mapType),
                    uiSettings = MapUiSettings(
                        zoomControlsEnabled = true,
                        mapToolbarEnabled = true,
                        compassEnabled = true
                    )
                ) {
                    val markersToShow = if (filteredVenues.isNotEmpty()) filteredVenues else listOf(selectedVenue)
                    markersToShow.forEach { venue ->
                        key(venue.id) {
                            val markerState = remember(venue.id) {
                                MarkerState(position = LatLng(venue.latitude, venue.longitude))
                            }
                            Marker(
                                state = markerState,
                                title = venue.name,
                                snippet = "${venue.circunscripcion} · ${venue.phone}",
                                onClick = {
                                    showParaguayOverview = false
                                    selectedVenueId = venue.id
                                    false
                                }
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("courts_missing_maps_key_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(selectedVenue.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Coordenadas verificadas: ${selectedVenue.latitude}, ${selectedVenue.longitude}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.courts_missing_maps_key),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Paquete Android a restringir en Google Cloud Console: com.aistudio.lexiapychat.kpmxqr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(selectedVenue.circunscripcion, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(selectedVenue.name, style = MaterialTheme.typography.titleMedium)
                Text(selectedVenue.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(15.dp))
                    Text(selectedVenue.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
                Text(selectedVenue.services, style = MaterialTheme.typography.bodySmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = {
                            val label = Uri.encode(selectedVenue.name)
                            val geoUri = Uri.parse("geo:${selectedVenue.latitude},${selectedVenue.longitude}?q=${selectedVenue.latitude},${selectedVenue.longitude}($label)")
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "No hay app de mapas instalada para abrir indicaciones.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("navigate_court_button")
                    ) {
                        Icon(Icons.Outlined.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cómo llegar")
                    }
                }
            }
        }
    }
}
