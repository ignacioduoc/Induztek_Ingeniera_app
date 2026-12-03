package com.example.induztek_ingeniera_app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.induztek_ingeniera_app.R
import com.example.induztek_ingeniera_app.model.Equipo
import com.example.induztek_ingeniera_app.model.Rol
import com.example.induztek_ingeniera_app.model.Usuario
import com.example.induztek_ingeniera_app.ui.components.BarraBusquedaFiltro
import com.example.induztek_ingeniera_app.ui.components.GrupoFiltro
import com.example.induztek_ingeniera_app.ui.components.MenuSesion
import com.example.induztek_ingeniera_app.ui.components.TarjetaBienvenida
import com.example.induztek_ingeniera_app.ui.utils.abrirEnMapas
import com.example.induztek_ingeniera_app.ui.components.OpcionMenu
import com.example.induztek_ingeniera_app.ui.components.coincideBusqueda
import com.example.induztek_ingeniera_app.ui.theme.Dimens
import com.example.induztek_ingeniera_app.ui.theme.InduztekTheme
import com.example.induztek_ingeniera_app.ui.utils.buscarCoordenadasGratis
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InicioTecnicoScreen(
    usuario: Usuario?,
    equipos: List<Equipo>,
    onAgregarEquipo: () -> Unit = {},
    onIrEmpresas: () -> Unit = {},
    onEditarPerfil: () -> Unit = {},
    onCerrarSesion: () -> Unit,
    onNuevaPrueba: (Long) -> Unit = {},
    onVerHistorial: (Long) -> Unit = {},
    onGuardarUbicacion: (idEquipo: Long, direccion: String, lat: Double, lng: Double) -> Unit = { _, _, _, _ -> },
    refrescando: Boolean = false,
    onRefrescar: () -> Unit = {}
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current



    // Búsqueda y filtros de la lista de equipos
    var consulta by rememberSaveable { mutableStateOf("") }
    var empresaElegida by rememberSaveable { mutableStateOf<String?>(null) }
    var clienteElegido by rememberSaveable { mutableStateOf<String?>(null) }

    val empresasLista = equipos.map { it.empresaCliente }.filter { it.isNotBlank() }.distinct().sorted()
    // Si ya se eligió una empresa, solo se ofrecen los clientes de esa empresa
    val clientesLista = equipos
        .filter { empresaElegida == null || it.empresaCliente == empresaElegida }
        .map { it.nombreCliente }.filter { it.isNotBlank() }.distinct().sorted()

    val equiposFiltrados = equipos.filter { e ->
        (empresaElegida == null || e.empresaCliente == empresaElegida) &&
                (clienteElegido == null || e.nombreCliente == clienteElegido) &&
                (coincideBusqueda(e.codigo, consulta) ||
                        coincideBusqueda(e.tipo, consulta) ||
                        coincideBusqueda(e.instalacion, consulta) ||
                        coincideBusqueda(e.nombreCliente, consulta) ||
                        coincideBusqueda(e.empresaCliente, consulta))
    }

    var equipoAEditar by remember { mutableStateOf<Equipo?>(null) }
    var textoDireccionTemp by remember { mutableStateOf("") }
    var estaBuscando by remember { mutableStateOf(false) }


    equipoAEditar?.let { equipo ->
        AlertDialog(
            onDismissRequest = {
                if (!estaBuscando) equipoAEditar = null
            },
            title = { Text("Actualizar Dirección") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Equipo: ${equipo.codigo}", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = textoDireccionTemp,
                        onValueChange = { textoDireccionTemp = it },
                        label = { Text("Dirección (Ej: Camino Los Maitenes 1200, Lampa)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !estaBuscando
                    )
                    if (estaBuscando) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !estaBuscando && textoDireccionTemp.isNotBlank(),
                    onClick = {
                        estaBuscando = true
                        buscarCoordenadasGratis(context, textoDireccionTemp) { geoPoint ->
                            estaBuscando = false
                            if (geoPoint != null) {
                                onGuardarUbicacion(
                                    equipo.id,
                                    textoDireccionTemp,
                                    geoPoint.latitude,
                                    geoPoint.longitude
                                )
                                Toast.makeText(context, "Ubicación actualizada correctamente", Toast.LENGTH_SHORT).show()
                                equipoAEditar = null
                            } else {
                                Toast.makeText(context, "No se encontraron coordenadas para esa dirección", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { equipoAEditar = null },
                    enabled = !estaBuscando
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Opciones del menú lateral del técnico ("Equipos" es esta misma pantalla)
    val opcionesMenu = listOf(
        OpcionMenu(stringResource(R.string.menu_equipos), Icons.Default.Build, {}, seleccionada = true),
        OpcionMenu(stringResource(R.string.menu_empresas), Icons.Default.Business, onIrEmpresas),
        OpcionMenu(stringResource(R.string.btn_agregar_equipo), Icons.Default.Add, onAgregarEquipo),
        OpcionMenu(stringResource(R.string.menu_mi_perfil), Icons.Default.Person, onEditarPerfil)
    )

    MenuSesion(
        drawerState = drawerState,
        onCerrarSesion = onCerrarSesion,
        usuario = usuario,
        opciones = opcionesMenu
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.titulo_inicio_tecnico)) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_menu),
                                contentDescription = stringResource(R.string.cd_menu)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onAgregarEquipo,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.btn_agregar_equipo)) }
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TarjetaBienvenida(
                    usuario = usuario,
                    modifier = Modifier.padding(Dimens.espacioPantalla)
                )

                BarraBusquedaFiltro(
                    consulta = consulta,
                    onConsultaCambia = { consulta = it },
                    placeholder = stringResource(R.string.buscar_equipos),
                    grupos = listOf(
                        GrupoFiltro(
                            titulo = stringResource(R.string.filtro_empresa),
                            opciones = empresasLista,
                            seleccionada = empresaElegida,
                            onElegir = {
                                empresaElegida = it
                                clienteElegido = null          // al cambiar de empresa se vuelve a elegir el cliente
                            }
                        ),
                        GrupoFiltro(
                            titulo = stringResource(R.string.filtro_cliente),
                            opciones = clientesLista,
                            seleccionada = clienteElegido,
                            onElegir = { clienteElegido = it }
                        )
                    ),
                    modifier = Modifier.padding(
                        start = Dimens.espacioPantalla, end = Dimens.espacioPantalla, bottom = Dimens.espacioChico
                    )
                )

                Text(
                    text = stringResource(R.string.indicacion_equipos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = Dimens.espacioPantalla)
                )

                if (equipos.isEmpty() || equiposFiltrados.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (equipos.isEmpty()) R.string.lista_vacia_equipos else R.string.sin_resultados
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(Dimens.espacioMedio)
                    )
                }

                PullToRefreshBox(
                    isRefreshing = refrescando,
                    onRefresh = onRefrescar,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = Dimens.espacioMedio, top = Dimens.espacioMedio, end = Dimens.espacioMedio, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.espacioChico)
                    ) {
                        items(equiposFiltrados, key = { it.id }) { equipo ->
                            Card(
                                onClick = { onNuevaPrueba(equipo.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(Dimens.espacioMedio),
                                    verticalArrangement = Arrangement.spacedBy(Dimens.espacioChico)
                                ) {
                                    // Encabezado: equipo + instalación a la izquierda, acciones a la derecha
                                    Row(verticalAlignment = Alignment.Top) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${equipo.codigo} · ${equipo.tipo}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = equipo.instalacion,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // Abre la ubicación del equipo en la app de mapas
                                        IconButton(onClick = {
                                            abrirEnMapas(context, equipo.latitud, equipo.longitud, equipo.direccion)
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.LocationOn,
                                                contentDescription = stringResource(R.string.cd_ver_mapa),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onVerHistorial(equipo.id) }) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_bar_chart),
                                                contentDescription = stringResource(R.string.cd_historial),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    // Datos del equipo: Cliente y, justo debajo, su Empresa
                                    if (equipo.nombreCliente.isNotBlank()) {
                                        FilaDato(
                                            icono = Icons.Default.Person,
                                            etiqueta = stringResource(R.string.etiqueta_cliente_tarjeta),
                                            valor = equipo.nombreCliente
                                        )
                                    }
                                    if (equipo.empresaCliente.isNotBlank()) {
                                        FilaDato(
                                            icono = Icons.Default.Business,
                                            etiqueta = stringResource(R.string.etiqueta_empresa_tarjeta),
                                            valor = equipo.empresaCliente
                                        )
                                    }
                                    FilaDato(
                                        icono = Icons.Default.LocationOn,
                                        etiqueta = stringResource(R.string.etiqueta_direccion_tarjeta),
                                        valor = if (equipo.direccion.isNotBlank()) equipo.direccion
                                        else stringResource(R.string.agregar_direccion),
                                        colorValor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            textoDireccionTemp = equipo.direccion
                                            equipoAEditar = equipo
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


/** Una fila de la tarjeta: ícono + etiqueta pequeña arriba + valor abajo. */
@Composable
private fun FilaDato(
    icono: ImageVector,
    etiqueta: String,
    valor: String,
    modifier: Modifier = Modifier,
    colorValor: Color = Color.Unspecified
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.espacioChico)
    ) {
        Icon(
            imageVector = icono,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = etiqueta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valor,
                style = MaterialTheme.typography.bodyMedium,
                color = colorValor
            )
        }
    }
}

private val equiposPreview = listOf(
    Equipo("TR-0098", "Transformador 300 kVA", "Planta Lampa · S/E-01", clienteId = 2, id = 2, empresaCliente = "Industrias Aurora S.A.", direccion = "Camino Los Maitenes 1200, Lampa", latitud = -33.2845, longitud = -70.8752, nombreCliente = "Pedro Salas"),
    Equipo("TR-0142", "Transformador 500 kVA", "Planta Lampa · S/E-02", clienteId = 2, id = 1, empresaCliente = "Industrias Aurora S.A.", direccion = "Camino Los Maitenes 1200, Lampa", latitud = -33.2845, longitud = -70.8752, nombreCliente = "Pedro Salas"),
    Equipo("TR-0215", "Transformador 1000 kVA", "Planta Quilicura · S/E-03", clienteId = 2, id = 3, empresaCliente = "Industrias Aurora S.A.", direccion = "Av. Américo Vespucio 1500, Quilicura", latitud = -33.3611, longitud = -70.7305, nombreCliente = "Pedro Salas"),
    Equipo("TR-0330", "Transformador 750 kVA", "Planta Puerto Montt · S/E-01", clienteId = 3, id = 4, empresaCliente = "Envases del Sur S.A.", direccion = "Ruta 5 Sur Km 1020, Puerto Montt", latitud = -41.4693, longitud = -72.9424, nombreCliente = "Daniela Vera")
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun InicioTecnicoPreview() {
    InduztekTheme {
        InicioTecnicoScreen(
            usuario = Usuario(
                nombre = "Matías Rojas",
                correo = "tecnico@demo.cl",
                empresa = "Induztek Ingeniería SpA",
                rolId = Rol.ID_TECNICO,
                rolNombre = "Técnico"
            ),
            equipos = equiposPreview,
            onEditarPerfil = {},
            onCerrarSesion = {}
        )
    }
}