package com.example.induztek_ingeniera_app.data

import com.example.induztek_ingeniera_app.data.dao.EquipoDao
import com.example.induztek_ingeniera_app.data.dao.ProtocoloDao
import com.example.induztek_ingeniera_app.data.dao.UsuarioDao
import com.example.induztek_ingeniera_app.data.entities.EmpresaEntity
import com.example.induztek_ingeniera_app.data.entities.EquipoConDetalles
import com.example.induztek_ingeniera_app.data.entities.EquipoEntity
import com.example.induztek_ingeniera_app.data.entities.ProtocoloConDetalles
import com.example.induztek_ingeniera_app.data.entities.ProtocoloEntity
import com.example.induztek_ingeniera_app.data.entities.UsuarioEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Base de datos falsa en memoria: las pruebas no dependen de Room ni del teléfono
class FakeUsuarioDao : UsuarioDao {

    private val usuarios = listOf(
        UsuarioEntity(idUsuario = 1, nombre = "Matías", apellido = "Rojas", correo = "tecnico@gmail.com", contrasena = "123456", idRol = 1, rut = "16482913-8", idEmpresa = 1),
        UsuarioEntity(idUsuario = 2, nombre = "Pedro", apellido = "Salas", correo = "cliente@gmail.com", contrasena = "123456", idRol = 2, rut = "14756201-2", idEmpresa = 2)
    )

    override suspend fun insertarUsuario(usuario: UsuarioEntity): Long = usuarios.size + 1L
    override suspend fun actualizarUsuario(usuario: UsuarioEntity): Int = 1
    override suspend fun iniciarSesion(correo: String, contrasena: String): UsuarioEntity? =
        usuarios.firstOrNull { it.correo == correo && it.contrasena == contrasena }
    override fun buscarUsuarioPorId(id: Long): Flow<UsuarioEntity?> = flowOf(usuarios.firstOrNull { it.idUsuario == id })
    override suspend fun buscarPorCorreo(correo: String): UsuarioEntity? = usuarios.firstOrNull { it.correo == correo }
    override fun listarUsuarios(): Flow<List<UsuarioEntity>> = flowOf(usuarios)
    override suspend fun obtenerCantidadUsuarios(): Int = usuarios.size
    override suspend fun actualizarPerfil(idUsuario: Long, nombre: String, correo: String, fotoPerfil: String?) {}
    override suspend fun actualizarContrasena(correo: String, nueva: String): Int = 1
    override suspend fun contarPorCorreo(correo: String, idExcluir: Long): Int =
        usuarios.count { it.correo == correo && it.idUsuario != idExcluir }
    override suspend fun contarPorRut(rut: String, idExcluir: Long): Int =
        usuarios.count { it.rut == rut && it.idUsuario != idExcluir }
    override suspend fun obtenerPreguntaSeguridad(correo: String): String? = buscarPorCorreo(correo)?.preguntaSeguridad
    override suspend fun obtenerRespuestaSeguridad(correo: String): String? = buscarPorCorreo(correo)?.respuestaSeguridad
    override suspend fun actualizarRespuestaSeguridad(correo: String, respuesta: String): Int = 1
}

class FakeProtocoloDao : ProtocoloDao {
    override suspend fun insertarProtocolo(protocolo: ProtocoloEntity): Long = 1L
    override fun listarProtocolosDeCliente(clienteId: Long): Flow<List<ProtocoloConDetalles>> = flowOf(emptyList())
    override fun listarProtocolosDeEquipo(equipoId: Long): Flow<List<ProtocoloConDetalles>> = flowOf(emptyList())
    override fun buscarProtocoloPorId(id: Long): Flow<ProtocoloConDetalles?> = flowOf(null)
    override suspend fun formalizarProtocolo(id: Long): Int = 1
    override suspend fun buscarNoSincronizados(): List<ProtocoloEntity> = emptyList()
    override suspend fun eliminarProtocolo(id: Long): Int = 1
}

class FakeEquipoDao : EquipoDao {

    private val empresas = listOf(
        EmpresaEntity(idEmpresa = 1, nombre = "Induztek Ingeniería SpA", direccion = "Av. Providencia 1234"),
        EmpresaEntity(idEmpresa = 2, nombre = "Industrias Aurora S.A.", direccion = "Camino Los Maitenes 1200")
    )

    private val equipos = listOf(
        EquipoEntity(id_equipo = 1, codigo = "TR-0142", tipo = "Transformador 500 kVA", instalacion = "Planta Lampa", id_cliente = 2, id_empresa = 2, id_tecnico = 1)
    )

    private fun conDetalles(e: EquipoEntity) = EquipoConDetalles(
        equipo = e,
        nombreEmpresa = empresas.firstOrNull { it.idEmpresa == e.id_empresa }?.nombre ?: "",
        direccionEmpresa = empresas.firstOrNull { it.idEmpresa == e.id_empresa }?.direccion ?: "",
        nombreCliente = "Pedro"
    )

    override suspend fun insertarEquipos(equipos: List<EquipoEntity>) {}
    override suspend fun insertarEquipo(equipo: EquipoEntity): Long = equipos.size + 1L
    override suspend fun actualizarEquipo(equipo: EquipoEntity): Int = 1
    override fun obtenerTodos(): Flow<List<EquipoConDetalles>> = flowOf(equipos.map { conDetalles(it) })
    override fun obtenerEquiposPorCliente(idCliente: Long): Flow<List<EquipoConDetalles>> =
        flowOf(equipos.filter { it.id_cliente == idCliente }.map { conDetalles(it) })
    override fun obtenerEquiposPorTecnico(idTecnico: Long): Flow<List<EquipoConDetalles>> =
        flowOf(equipos.filter { it.id_tecnico == idTecnico }.map { conDetalles(it) })
    override fun buscarEquipoPorId(idEquipo: Long): Flow<EquipoEntity?> = flowOf(equipos.firstOrNull { it.id_equipo == idEquipo })
    override suspend fun actualizarUbicacion(idEquipo: Long, direccion: String, lat: Double, lng: Double) {}
    override suspend fun asignarTecnico(idEquipo: Long, idTecnico: Long?) {}
    override suspend fun contarPorCodigo(codigo: String, idExcluir: Long): Int =
        equipos.count { it.codigo == codigo && it.id_equipo != idExcluir }
    override suspend fun insertarEmpresa(empresa: EmpresaEntity): Long = empresas.size + 1L
    override suspend fun actualizarEmpresa(empresa: EmpresaEntity): Int = 1
    override fun obtenerEmpresas(): Flow<List<EmpresaEntity>> = flowOf(empresas)
    override suspend fun buscarEmpresaPorId(idEmpresa: Long): EmpresaEntity? = empresas.firstOrNull { it.idEmpresa == idEmpresa }
    override suspend fun contarEmpresasPorNombre(nombre: String, idExcluir: Long): Int =
        empresas.count { it.nombre == nombre && it.idEmpresa != idExcluir }
}