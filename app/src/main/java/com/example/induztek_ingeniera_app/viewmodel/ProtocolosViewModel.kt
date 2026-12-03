package com.example.induztek_ingeniera_app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.induztek_ingeniera_app.data.ProtocoloRepository
import com.example.induztek_ingeniera_app.data.entities.EmpresaEntity
import com.example.induztek_ingeniera_app.data.entities.EquipoConDetalles
import com.example.induztek_ingeniera_app.data.entities.EquipoEntity
import com.example.induztek_ingeniera_app.data.entities.ProtocoloConDetalles
import com.example.induztek_ingeniera_app.data.entities.ProtocoloEntity
import com.example.induztek_ingeniera_app.data.entities.UsuarioEntity
import com.example.induztek_ingeniera_app.model.Equipo
import com.example.induztek_ingeniera_app.model.EstadoProtocolo
import com.example.induztek_ingeniera_app.model.Protocolo
import com.example.induztek_ingeniera_app.model.Resultado
import com.example.induztek_ingeniera_app.model.Rol
import com.example.induztek_ingeniera_app.model.Usuario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProtocolosViewModel(private val repository: ProtocoloRepository) : ViewModel() {

    // Usuario con sesión iniciada
    private val _usuarioActual = MutableStateFlow<Usuario?>(null)
    val usuarioActual: StateFlow<Usuario?> = _usuarioActual.asStateFlow()

    // Cada vez que cambia, las listas se vuelven a pedir al servidor (deslizar para actualizar)
    private val _recarga = MutableStateFlow(0)
    private val usuarioConRecarga = combine(_usuarioActual, _recarga) { usuario, _ -> usuario }

    private val _refrescando = MutableStateFlow(false)
    val refrescando: StateFlow<Boolean> = _refrescando.asStateFlow()

    fun refrescar() {
        viewModelScope.launch {
            _refrescando.value = true
            repository.sincronizarTodo()
            _recarga.value++
            _refrescando.value = false
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val equipos: StateFlow<List<Equipo>> = usuarioConRecarga
        .flatMapLatest { usuario ->
            when (usuario?.rolId) {
                Rol.ID_TECNICO -> repository.obtenerEquiposPorTecnico(usuario.id).map { lista ->
                    lista.map { it.toDomainModel() }
                }
                Rol.ID_CLIENTE -> repository.obtenerEquiposPorCliente(usuario.id).map { lista ->
                    lista.map { it.toDomainModel() }
                }
                else -> flowOf<List<Equipo>>(emptyList())
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val protocolos: StateFlow<List<Protocolo>> = usuarioConRecarga
        .flatMapLatest { usuario ->
            if (usuario != null && usuario.rolId == 2L) { // 2L = Rol Cliente
                repository.listarProtocolosDeCliente(usuario.id).map { listaEntities ->
                    listaEntities.map { it.toDomainModel() }
                }
            } else {
                flowOf<List<Protocolo>>(emptyList())
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Tarea 4: datos para el formulario "Agregar equipo".
    // Empiezan a cargar después del login (como "equipos"), cuando los datos de ejemplo ya existen.
    @OptIn(ExperimentalCoroutinesApi::class)
    val empresas: StateFlow<List<EmpresaEntity>> = usuarioConRecarga
        .flatMapLatest { usuario ->
            if (usuario == null) flowOf<List<EmpresaEntity>>(emptyList())
            else repository.obtenerEmpresas()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Solo los usuarios con rol Cliente (los posibles dueños de un equipo)
    @OptIn(ExperimentalCoroutinesApi::class)
    val clientes: StateFlow<List<UsuarioEntity>> = usuarioConRecarga
        .flatMapLatest { usuario ->
            if (usuario == null) flowOf<List<UsuarioEntity>>(emptyList())
            else repository.listarUsuarios().map { lista -> lista.filter { it.idRol == Rol.ID_CLIENTE } }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun registrarIngreso(usuario: Usuario) {
        _usuarioActual.value = usuario
    }

    // Después de editar el perfil: vuelve a leer al usuario para que el inicio muestre el nombre y la foto nuevos
    fun refrescarUsuarioActual() {
        val id = _usuarioActual.value?.id ?: return
        viewModelScope.launch {
            repository.buscarUsuarioPorId(id)?.let { _usuarioActual.value = it }
        }
    }

    fun actualizarPerfil(nombre: String, correo: String, fotoPerfil: String?) {
        val usuario = _usuarioActual.value ?: return
        viewModelScope.launch {
            repository.actualizarPerfilUsuario(usuario.id, nombre, correo, fotoPerfil)
            _usuarioActual.value = usuario.copy(
                nombre = nombre,
                correo = correo,
                fotoPerfil = fotoPerfil
            )
        }
    }

    // Tarea 4: el técnico agrega un equipo. onResultado(false) = el código ya existía.
    fun agregarEquipo(
        codigo: String,
        tipo: String,
        instalacion: String,
        idEmpresa: Long,
        idCliente: Long,
        direccion: String,
        latitud: Double,
        longitud: Double,
        onResultado: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            if (repository.existeCodigoEquipo(codigo)) {
                onResultado(false)
                return@launch
            }
            val nuevoId = repository.crearEquipo(
                EquipoEntity(
                    codigo = codigo.trim(),
                    tipo = tipo.trim(),
                    instalacion = instalacion.trim(),
                    direccion = direccion,
                    latitud = latitud,
                    longitud = longitud,
                    id_cliente = idCliente,
                    id_empresa = idEmpresa,
                    id_tecnico = _usuarioActual.value?.id
                )
            )
            onResultado(nuevoId != -1L)
        }
    }

    // El cliente solicita inspección de un equipo nuevo (queda sin técnico para que el Supervisor lo asigne)
    fun solicitarEquipoCliente(
        codigo: String,
        tipo: String,
        instalacion: String,
        direccion: String,
        onResultado: (Boolean) -> Unit
    ) {
        val cliente = _usuarioActual.value ?: return
        viewModelScope.launch {
            if (repository.existeCodigoEquipo(codigo)) {
                onResultado(false)
                return@launch
            }
            val nuevoId = repository.crearEquipo(
                EquipoEntity(
                    codigo = codigo.trim().uppercase(),
                    tipo = tipo.trim(),
                    instalacion = instalacion.trim(),
                    direccion = direccion.trim(),
                    id_cliente = cliente.id,
                    id_empresa = cliente.idEmpresa,
                    id_tecnico = null
                )
            )
            onResultado(nuevoId != -1L)
        }
    }

    fun actualizarUbicacionEquipo(idEquipo: Long, direccion: String, latitud: Double, longitud: Double) {
        viewModelScope.launch {
            repository.actualizarUbicacionEquipo(idEquipo, direccion, latitud, longitud)
        }
    }

    fun guardarProtocolo(protocolo: Protocolo) {
        viewModelScope.launch {
            val entity = ProtocoloEntity(
                idProtocolo = protocolo.id,
                idEquipo = protocolo.equipoId,
                idTecnico = protocolo.tecnicoId,
                fechaHora = protocolo.fechaHora,
                tipoPrueba = protocolo.tipoPrueba,
                atBt = protocolo.atBt,
                atTierra = protocolo.atTierra,
                btTierra = protocolo.btTierra,
                indicePolarizacion = protocolo.indicePolarizacion,
                resultado = protocolo.resultado.name,
                observaciones = protocolo.observaciones,
                estado = protocolo.estado.name,
                foto = protocolo.foto
            )
            repository.insertarProtocolo(entity)
            _recarga.value++
        }
    }

    fun formalizar(id: Long) {
        viewModelScope.launch {
            repository.formalizarProtocolo(id)
            _recarga.value++
        }
    }

    fun cerrarSesion() {
        _usuarioActual.value = null
    }

    fun obtenerProtocolo(id: Long, onResultado: (Protocolo?) -> Unit) {
        viewModelScope.launch {
            val entity = repository.buscarProtocoloPorId(id)
            onResultado(entity?.toDomainModel())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun historialDe(equipoId: Long): StateFlow<List<Protocolo>> {
        return _recarga
            .flatMapLatest { repository.listarProtocolosDeEquipo(equipoId) }
            .map { lista -> lista.map { it.toDomainModel() } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    fun obtenerEquipo(id: Long): Equipo? {
        return equipos.value.find { it.id == id }
    }

    private fun EquipoConDetalles.toDomainModel(): Equipo {
        return Equipo(
            id = this.equipo.id_equipo,
            codigo = this.equipo.codigo,
            tipo = this.equipo.tipo,
            instalacion = this.equipo.instalacion,
            direccion = this.equipo.direccion,
            latitud = this.equipo.latitud,
            longitud = this.equipo.longitud,
            clienteId = this.equipo.id_cliente,
            idEmpresa = this.equipo.id_empresa ?: 0L,
            empresaCliente = this.nombreEmpresa,
            direccionEmpresa = this.direccionEmpresa,
            nombreCliente = this.nombreCliente,
            nombreTecnico = this.nombreTecnico
        )
    }

    private fun ProtocoloConDetalles.toDomainModel(): Protocolo {
        return Protocolo(
            id = this.protocolo.idProtocolo,
            equipoId = this.protocolo.idEquipo,
            tecnicoId = this.protocolo.idTecnico,
            fechaHora = this.protocolo.fechaHora,
            tipoPrueba = this.protocolo.tipoPrueba,
            atBt = this.protocolo.atBt,
            atTierra = this.protocolo.atTierra,
            btTierra = this.protocolo.btTierra,
            indicePolarizacion = this.protocolo.indicePolarizacion,
            resultado = Resultado.valueOf(this.protocolo.resultado),
            observaciones = this.protocolo.observaciones,
            estado = EstadoProtocolo.valueOf(this.protocolo.estado),
            foto = this.protocolo.foto,
            codigoEquipo = this.codigoEquipo,
            tipoEquipo = this.tipoEquipo,
            instalacion = this.instalacion,
            direccionEquipo = this.direccionEquipo,
            nombreTecnico = this.nombreTecnico
        )
    }
}