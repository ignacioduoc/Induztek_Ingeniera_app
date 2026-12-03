package com.example.induztek_ingeniera_app.data

import android.util.Base64
import com.example.induztek_ingeniera_app.data.dao.EquipoDao
import com.example.induztek_ingeniera_app.data.dao.ProtocoloDao
import com.example.induztek_ingeniera_app.data.dao.UsuarioDao
import com.example.induztek_ingeniera_app.data.entities.EmpresaEntity
import com.example.induztek_ingeniera_app.data.entities.EquipoConDetalles
import com.example.induztek_ingeniera_app.data.entities.EquipoEntity
import com.example.induztek_ingeniera_app.data.entities.ProtocoloConDetalles
import com.example.induztek_ingeniera_app.data.entities.ProtocoloEntity
import com.example.induztek_ingeniera_app.data.entities.UsuarioEntity
import com.example.induztek_ingeniera_app.data.remote.ActualizarUsuarioRequest
import com.example.induztek_ingeniera_app.data.remote.AsignarTecnicoRequest
import com.example.induztek_ingeniera_app.data.remote.CambiarContrasenaRequest
import com.example.induztek_ingeniera_app.data.remote.CredencialRequest
import com.example.induztek_ingeniera_app.data.remote.EmpresaRequest
import com.example.induztek_ingeniera_app.data.remote.EquipoApiDto
import com.example.induztek_ingeniera_app.data.remote.LoginRequest
import com.example.induztek_ingeniera_app.data.remote.ProtocoloApiDto
import com.example.induztek_ingeniera_app.data.remote.RegistroRequest
import com.example.induztek_ingeniera_app.data.remote.ReinicioRequest
import com.example.induztek_ingeniera_app.data.remote.RetrofitClient
import com.example.induztek_ingeniera_app.data.remote.UbicacionRequestDto
import com.example.induztek_ingeniera_app.data.remote.UsuarioResponse
import com.example.induztek_ingeniera_app.model.Rol
import com.example.induztek_ingeniera_app.model.Usuario
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

fun normalizarRespuestaSeguridad(texto: String): String = texto.trim().lowercase()

private const val PREFIJO_HASH = "sha256:"

private fun sha256Hex(texto: String): String =
    MessageDigest.getInstance("SHA-256").digest(texto.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

fun hashRespuestaSeguridad(respuesta: String): String {
    val sal = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    return "$PREFIJO_HASH$sal:${sha256Hex(sal + normalizarRespuestaSeguridad(respuesta))}"
}

private fun esHashRespuesta(guardada: String): Boolean =
    guardada.startsWith(PREFIJO_HASH) && guardada.count { it == ':' } == 2

private fun coincideConHash(guardada: String, respuesta: String): Boolean {
    val partes = guardada.removePrefix(PREFIJO_HASH).split(":")
    val calculado = sha256Hex(partes[0] + normalizarRespuestaSeguridad(respuesta))
    return MessageDigest.isEqual(calculado.toByteArray(), partes[1].toByteArray())
}

class ProtocoloRepository(
    private val usuarioDao: UsuarioDao,
    private val protocoloDao: ProtocoloDao,
    private val equipoDao: EquipoDao
) {

    var tokenSesion: String? = null
        private set

    suspend fun iniciarSesion(correo: String, contrasena: String): Usuario? {
        return try {
            val login = RetrofitClient.authApi.iniciarSesion(LoginRequest(correo, contrasena))
            tokenSesion = login.token
            val remoto = RetrofitClient.usuarioApi.obtener(login.usuarioId)
            val existiaEnTelefono = usuarioDao.buscarUsuarioPorId(remoto.id).firstOrNull() != null
            val local = guardarUsuarioRemotoEnRoom(remoto, correo.trim(), contrasena)
            val configurada = !login.primerIngreso && (!existiaEnTelefono || local.preguntaSeguridad.isNotBlank())
            local.toDomainModel().copy(tienePreguntaSeguridad = configurada)
        } catch (e: HttpException) {
            if (e.code() == 401) null
            else throw Exception("Error del servidor (${e.code()})")
        } catch (e: IOException) {
            usuarioDao.iniciarSesion(correo, contrasena)?.toDomainModel()
        }
    }

    private suspend fun guardarUsuarioRemotoEnRoom(remoto: UsuarioResponse, correo: String, contrasena: String): UsuarioEntity {
        val local = usuarioDao.buscarUsuarioPorId(remoto.id).firstOrNull()
        val base = local ?: UsuarioEntity(
            idUsuario = remoto.id,
            nombre = remoto.nombre,
            correo = correo,
            contrasena = contrasena,
            idRol = remoto.rolId
        )
        val actualizado = base.copy(
            nombre = remoto.nombre,
            apellido = remoto.apellido,
            rut = remoto.rut,
            telefono = remoto.telefono,
            idEmpresa = empresaQueExisteEnRoom(remoto.empresaId),
            idRol = remoto.rolId,
            correo = correo,
            contrasena = contrasena
        )
        try {
            if (local == null) usuarioDao.insertarUsuario(actualizado) else usuarioDao.actualizarUsuario(actualizado)
        } catch (_: Exception) {
        }
        return actualizado
    }

    private suspend fun empresaQueExisteEnRoom(idEmpresa: Long?): Long? {
        if (idEmpresa == null) return null
        if (equipoDao.buscarEmpresaPorId(idEmpresa) == null) sincronizarEmpresas()
        return if (equipoDao.buscarEmpresaPorId(idEmpresa) != null) idEmpresa else null
    }

    suspend fun buscarUsuarioPorId(id: Long): Usuario? {
        val entity = usuarioDao.buscarUsuarioPorId(id).firstOrNull()
        return entity?.toDomainModel()
    }

    suspend fun buscarUsuarioEntity(id: Long): UsuarioEntity? {
        return usuarioDao.buscarUsuarioPorId(id).firstOrNull()
    }

    suspend fun esContrasenaActual(correo: String, contrasena: String): Boolean {
        return usuarioDao.iniciarSesion(correo.trim(), contrasena) != null
    }

    suspend fun cambiarContrasena(correo: String, nueva: String): Boolean {
        val original = usuarioDao.buscarPorCorreo(correo.trim())
        val localOk = usuarioDao.actualizarContrasena(correo, nueva) > 0
        if (localOk && original != null) {
            sincronizarContrasena(original.correo, original.contrasena, nueva)
        }
        return localOk
    }

    suspend fun actualizarPerfilUsuario(idUsuario: Long, nombre: String, correo: String, fotoPerfil: String?) {
        usuarioDao.actualizarPerfil(idUsuario, nombre, correo, fotoPerfil)
        usuarioDao.buscarUsuarioPorId(idUsuario).firstOrNull()?.let { enviarDatosUsuario(it) }
    }

    fun listarUsuarios(): Flow<List<UsuarioEntity>> {
        return usuarioDao.listarUsuarios().onStart { sincronizarUsuarios() }
    }

    suspend fun sincronizarUsuarios() {
        try {
            val correos = try {
                RetrofitClient.authApi.listarCorreos().associate { it.usuarioId to it.correo }
            } catch (_: Exception) {
                emptyMap<Long, String>()
            }
            RetrofitClient.usuarioApi.listar(null).forEach { remoto ->
                val local = usuarioDao.buscarUsuarioPorId(remoto.id).firstOrNull()
                if (local == null) {
                    val correo = correos[remoto.id] ?: return@forEach
                    try {
                        usuarioDao.insertarUsuario(
                            UsuarioEntity(
                                idUsuario = remoto.id,
                                nombre = remoto.nombre,
                                apellido = remoto.apellido,
                                correo = correo,
                                contrasena = "",
                                idRol = remoto.rolId,
                                rut = remoto.rut,
                                telefono = remoto.telefono,
                                idEmpresa = empresaQueExisteEnRoom(remoto.empresaId)
                            )
                        )
                    } catch (_: Exception) { }
                    return@forEach
                }
                val actualizado = local.copy(
                    nombre = remoto.nombre,
                    apellido = remoto.apellido,
                    rut = remoto.rut,
                    telefono = remoto.telefono,
                    idEmpresa = empresaQueExisteEnRoom(remoto.empresaId),
                    idRol = remoto.rolId
                )
                if (actualizado != local) {
                    try { usuarioDao.actualizarUsuario(actualizado) } catch (_: Exception) { }
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun crearUsuario(usuario: UsuarioEntity): Long {
        val remoto = try {
            RetrofitClient.usuarioApi.registrar(usuario.aRegistroRequest())
        } catch (e: HttpException) {
            return 0L
        } catch (e: IOException) {
            return usuarioDao.insertarUsuario(usuario)
        }

        val credencialOk = try {
            RetrofitClient.authApi.crearCredencial(
                CredencialRequest(remoto.id, usuario.correo.trim(), usuario.contrasena)
            ).isSuccessful
        } catch (_: Exception) {
            false
        }
        if (!credencialOk) {
            try { RetrofitClient.usuarioApi.eliminar(remoto.id) } catch (_: Exception) { }
            return 0L
        }
        if (usuario.preguntaSeguridad.isNotBlank()) {
            sincronizarContrasena(usuario.correo.trim(), usuario.contrasena, usuario.contrasena)
        }

        return usuarioDao.insertarUsuario(usuario.copy(idUsuario = remoto.id))
    }

    suspend fun actualizarUsuario(usuario: UsuarioEntity, reinicioPorAdmin: Boolean = false): Boolean {
        val original = usuarioDao.buscarUsuarioPorId(usuario.idUsuario).firstOrNull()
        if (reinicioPorAdmin) {
            val reinicioOk = try {
                RetrofitClient.authApi.reiniciarContrasena(
                    usuario.idUsuario,
                    ReinicioRequest(usuario.contrasena)
                ).isSuccessful
            } catch (_: Exception) {
                false
            }
            if (!reinicioOk) return false
        }
        val localOk = usuarioDao.actualizarUsuario(usuario) > 0
        if (localOk) {
            enviarDatosUsuario(usuario)
            if (!reinicioPorAdmin && original != null && original.contrasena != usuario.contrasena) {
                sincronizarContrasena(original.correo, original.contrasena, usuario.contrasena)
            }
        }
        return localOk
    }

    private suspend fun enviarDatosUsuario(usuario: UsuarioEntity) {
        try {
            RetrofitClient.usuarioApi.actualizar(usuario.idUsuario, usuario.aActualizarRequest())
        } catch (_: Exception) { }
    }

    private suspend fun sincronizarContrasena(correo: String, anterior: String, nueva: String) {
        try {
            RetrofitClient.authApi.configurar(CambiarContrasenaRequest(correo, anterior, nueva))
        } catch (_: Exception) { }
    }

    private fun UsuarioEntity.aRegistroRequest() = RegistroRequest(
        nombre = nombre,
        apellido = apellido,
        rut = rut ?: "",
        telefono = telefono,
        empresaId = idEmpresa,
        rolId = idRol
    )

    private fun UsuarioEntity.aActualizarRequest() = ActualizarUsuarioRequest(
        nombre = nombre,
        apellido = apellido,
        rut = rut ?: "",
        telefono = telefono,
        empresaId = idEmpresa,
        rolId = idRol
    )

    suspend fun existeCorreo(correo: String, idExcluir: Long = 0): Boolean {
        if (usuarioDao.contarPorCorreo(correo.trim(), idExcluir) > 0) return true
        if (idExcluir != 0L) return false
        return try {
            RetrofitClient.authApi.existeCorreo(correo.trim())
        } catch (_: Exception) {
            false
        }
    }

    suspend fun existeRut(rut: String, idExcluir: Long = 0): Boolean {
        if (usuarioDao.contarPorRut(rut.trim(), idExcluir) > 0) return true
        return try {
            RetrofitClient.usuarioApi.listar(rut.trim()).any { it.rut == rut.trim() && it.id != idExcluir }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun obtenerPreguntaSeguridad(correo: String): String? {
        return usuarioDao.obtenerPreguntaSeguridad(correo.trim())?.takeIf { it.isNotBlank() }
    }

    suspend fun verificarRespuestaSeguridad(correo: String, respuesta: String): Boolean {
        val normalizada = normalizarRespuestaSeguridad(respuesta)
        if (normalizada.length < 2) return false
        if (obtenerPreguntaSeguridad(correo) == null) return false

        val guardada = usuarioDao.obtenerRespuestaSeguridad(correo.trim()) ?: return false
        if (guardada.isBlank()) return false

        if (esHashRespuesta(guardada)) return coincideConHash(guardada, normalizada)

        if (normalizarRespuestaSeguridad(guardada) != normalizada) return false
        usuarioDao.actualizarRespuestaSeguridad(correo.trim(), hashRespuestaSeguridad(normalizada))
        return true
    }

    fun obtenerEmpresas(): Flow<List<EmpresaEntity>> {
        return equipoDao.obtenerEmpresas().onStart { sincronizarEmpresas() }
    }

    suspend fun sincronizarEmpresas() {
        try {
            RetrofitClient.empresaApi.listar().forEach { remota ->
                val local = equipoDao.buscarEmpresaPorId(remota.id)
                if (local == null) {
                    equipoDao.insertarEmpresa(
                        EmpresaEntity(idEmpresa = remota.id, nombre = remota.nombre, direccion = remota.direccion)
                    )
                } else if (local.nombre != remota.nombre || local.direccion != remota.direccion) {
                    equipoDao.actualizarEmpresa(local.copy(nombre = remota.nombre, direccion = remota.direccion))
                }
            }
        } catch (_: Exception) { }
    }

    suspend fun buscarEmpresa(idEmpresa: Long): EmpresaEntity? {
        return equipoDao.buscarEmpresaPorId(idEmpresa)
    }

    suspend fun crearEmpresa(empresa: EmpresaEntity): Long {
        return try {
            val creada = RetrofitClient.empresaApi.crear(EmpresaRequest(empresa.nombre, empresa.direccion))
            equipoDao.insertarEmpresa(empresa.copy(idEmpresa = creada.id))
        } catch (e: HttpException) {
            0L
        } catch (e: IOException) {
            equipoDao.insertarEmpresa(empresa)
        }
    }

    suspend fun actualizarEmpresa(empresa: EmpresaEntity): Boolean {
        val localOk = equipoDao.actualizarEmpresa(empresa) > 0
        try {
            RetrofitClient.empresaApi.actualizar(empresa.idEmpresa, EmpresaRequest(empresa.nombre, empresa.direccion))
        } catch (_: Exception) { }
        return localOk
    }

    suspend fun existeNombreEmpresa(nombre: String, idExcluir: Long = 0): Boolean {
        if (equipoDao.contarEmpresasPorNombre(nombre.trim(), idExcluir) > 0) return true
        return try {
            RetrofitClient.empresaApi.listar().any { it.nombre.equals(nombre.trim(), ignoreCase = true) && it.id != idExcluir }
        } catch (_: Exception) {
            false
        }
    }

    fun obtenerTodosLosEquipos(): Flow<List<EquipoConDetalles>> {
        return equipoDao.obtenerTodos().onStart { sincronizarEquipos() }
    }

    suspend fun sincronizarEquipos() {
        try {
            guardarEquiposRemotos(RetrofitClient.equipoApi.listarTodos())
        } catch (_: Exception) { }
    }

    private suspend fun guardarEquiposRemotos(remotos: List<EquipoApiDto>) {
        remotos.forEach { dto ->
            val remoto = dto.toEntity()
            val local = equipoDao.buscarEquipoPorId(remoto.id_equipo).firstOrNull()
            try {
                if (local == null) {
                    equipoDao.insertarEquipo(remoto)
                } else if (local != remoto) {
                    equipoDao.actualizarEquipo(remoto)
                }
            } catch (_: Exception) { }
        }
    }

    suspend fun sincronizarTodo() {
        sincronizarEmpresas()
        sincronizarUsuarios()
        sincronizarEquipos()
        reenviarPendientes()
    }

    fun obtenerEquiposPorCliente(idCliente: Long): Flow<List<EquipoConDetalles>> {
        return equipoDao.obtenerEquiposPorCliente(idCliente).onStart {
            try {
                guardarEquiposRemotos(RetrofitClient.equipoApi.listarPorCliente(idCliente))
            } catch (_: Exception) { }
        }
    }

    fun obtenerEquiposPorTecnico(idTecnico: Long): Flow<List<EquipoConDetalles>> {
        return equipoDao.obtenerEquiposPorTecnico(idTecnico).onStart { sincronizarEquipos() }
    }

    fun buscarEquipoPorId(idEquipo: Long): Flow<EquipoEntity?> {
        return equipoDao.buscarEquipoPorId(idEquipo)
    }

    suspend fun crearEquipo(equipo: EquipoEntity): Long {
        val dto = EquipoApiDto(
            codigo = equipo.codigo,
            tipo = equipo.tipo,
            instalacion = equipo.instalacion,
            direccion = equipo.direccion,
            latitud = equipo.latitud,
            longitud = equipo.longitud,
            idCliente = equipo.id_cliente,
            idEmpresa = equipo.id_empresa,
            idTecnico = equipo.id_tecnico
        )
        return try {
            val response = RetrofitClient.equipoApi.crear(dto)
            val creado = response.body()
            if (response.isSuccessful && creado?.idEquipo != null) {
                equipoDao.insertarEquipo(equipo.copy(id_equipo = creado.idEquipo))
            } else {
                -1L
            }
        } catch (e: IOException) {
            equipoDao.insertarEquipo(equipo)
        } catch (e: Exception) {
            -1L
        }
    }

    suspend fun actualizarEquipo(equipo: EquipoEntity): Boolean {
        val actual = equipoDao.buscarEquipoPorId(equipo.id_equipo).firstOrNull()
        val final = equipo.copy(id_tecnico = actual?.id_tecnico)
        val localOk = equipoDao.actualizarEquipo(final) > 0
        if (localOk) {
            try {
                RetrofitClient.equipoApi.actualizar(
                    final.id_equipo,
                    EquipoApiDto(
                        idEquipo = final.id_equipo,
                        codigo = final.codigo,
                        tipo = final.tipo,
                        instalacion = final.instalacion,
                        direccion = final.direccion,
                        latitud = final.latitud,
                        longitud = final.longitud,
                        idCliente = final.id_cliente,
                        idEmpresa = final.id_empresa,
                        idTecnico = final.id_tecnico
                    )
                )
            } catch (_: Exception) { }
        }
        return localOk
    }

    suspend fun asignarTecnicoAEquipo(idEquipo: Long, idTecnico: Long?) {
        equipoDao.asignarTecnico(idEquipo, idTecnico)
        try {
            RetrofitClient.equipoApi.asignarTecnico(idEquipo, AsignarTecnicoRequest(idTecnico))
        } catch (_: Exception) { }
    }

    suspend fun existeCodigoEquipo(codigo: String, idExcluir: Long = 0): Boolean {
        if (equipoDao.contarPorCodigo(codigo.trim(), idExcluir) > 0) return true
        if (idExcluir != 0L) return false
        return try {
            RetrofitClient.equipoApi.listarTodos().any { it.codigo.equals(codigo.trim(), ignoreCase = true) }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun actualizarUbicacionEquipo(idEquipo: Long, direccion: String, latitud: Double, longitud: Double) {
        equipoDao.actualizarUbicacion(idEquipo, direccion, latitud, longitud)
        try {
            RetrofitClient.equipoApi.actualizarUbicacion(
                id = idEquipo,
                req = UbicacionRequestDto(direccion, latitud, longitud)
            )
        } catch (_: Exception) { }
    }

    private fun ProtocoloEntity.aDto(): ProtocoloApiDto {
        val bytesFoto = foto?.let { File(it).takeIf { f -> f.exists() }?.readBytes() }
        return ProtocoloApiDto(
            idEquipo = idEquipo,
            idTecnico = idTecnico,
            fechaHora = fechaHora,
            tipoPrueba = tipoPrueba,
            atBt = atBt,
            atTierra = atTierra,
            btTierra = btTierra,
            indicePolarizacion = indicePolarizacion,
            resultado = resultado,
            observaciones = observaciones,
            estado = estado,
            foto = bytesFoto?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        )
    }

    suspend fun insertarProtocolo(protocolo: ProtocoloEntity): Long {
        return try {
            val response = RetrofitClient.protocoloApi.crear(protocolo.aDto())
            if (response.isSuccessful && response.body() != null) {
                protocoloDao.insertarProtocolo(
                    response.body()!!.toEntity().copy(foto = protocolo.foto)
                )
            } else {
                protocoloDao.insertarProtocolo(protocolo.copy(sincronizado = false))
            }
        } catch (_: Exception) {
            protocoloDao.insertarProtocolo(protocolo.copy(sincronizado = false))
        }
    }

    suspend fun reenviarPendientes() {
        protocoloDao.buscarNoSincronizados().forEach { pendiente ->
            try {
                val response = RetrofitClient.protocoloApi.crear(pendiente.aDto())
                val creado = response.body()
                if (response.isSuccessful && creado != null) {
                    protocoloDao.eliminarProtocolo(pendiente.idProtocolo)
                    protocoloDao.insertarProtocolo(creado.toEntity().copy(foto = pendiente.foto))
                }
            } catch (_: Exception) { }
        }
    }

    suspend fun formalizarProtocolo(id: Long): Boolean {
        val localOk = protocoloDao.formalizarProtocolo(id) > 0
        try {
            RetrofitClient.protocoloApi.formalizar(id)
        } catch (_: Exception) { }
        return localOk
    }

    fun listarProtocolosDeCliente(clienteId: Long): Flow<List<ProtocoloConDetalles>> = flow {
        try {
            val remotos = RetrofitClient.protocoloApi.listarPorCliente(clienteId)
                .map { it.toConDetalles() }
            emit(remotos)
        } catch (_: Exception) {
            protocoloDao.listarProtocolosDeCliente(clienteId).collect { emit(it) }
        }
    }

    fun listarProtocolosDeEquipo(equipoId: Long): Flow<List<ProtocoloConDetalles>> = flow {
        try {
            val remotos = RetrofitClient.protocoloApi.listarPorEquipo(equipoId)
                .map { it.toConDetalles() }
            emit(remotos)
        } catch (_: Exception) {
            protocoloDao.listarProtocolosDeEquipo(equipoId).collect { emit(it) }
        }
    }

    suspend fun buscarProtocoloPorId(id: Long): ProtocoloConDetalles? {
        return try {
            val response = RetrofitClient.protocoloApi.obtenerPorId(id)
            if (response.isSuccessful) {
                response.body()?.toConDetalles()
            } else {
                protocoloDao.buscarProtocoloPorId(id).firstOrNull()
            }
        } catch (_: Exception) {
            protocoloDao.buscarProtocoloPorId(id).firstOrNull()
        }
    }

    private suspend fun UsuarioEntity.toDomainModel(): Usuario {
        val rolNombre = when (this.idRol) {
            Rol.ID_TECNICO -> "Técnico"
            Rol.ID_CLIENTE -> "Cliente"
            Rol.ID_ADMINISTRADOR -> "Administrador"
            Rol.ID_SUPERVISOR -> "Supervisor"
            else -> "Usuario"
        }
        val empresaVinculada = this.idEmpresa?.let { equipoDao.buscarEmpresaPorId(it) }
        return Usuario(
            id = this.idUsuario,
            nombre = this.nombre,
            correo = this.correo,
            empresa = empresaVinculada?.nombre ?: "",
            rolId = this.idRol,
            rolNombre = rolNombre,
            fotoPerfil = this.fotoPerfil,
            apellido = this.apellido,
            rut = this.rut ?: "",
            telefono = this.telefono,
            idEmpresa = this.idEmpresa ?: 0L,
            direccionEmpresa = empresaVinculada?.direccion ?: "",
            tienePreguntaSeguridad = this.preguntaSeguridad.isNotBlank()
        )
    }
}