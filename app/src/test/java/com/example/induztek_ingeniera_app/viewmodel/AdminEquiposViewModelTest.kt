package com.example.induztek_ingeniera_app.viewmodel

import com.example.induztek_ingeniera_app.data.FakeEquipoDao
import com.example.induztek_ingeniera_app.data.FakeProtocoloDao
import com.example.induztek_ingeniera_app.data.FakeUsuarioDao
import com.example.induztek_ingeniera_app.data.ProtocoloRepository
import com.example.induztek_ingeniera_app.ui.utils.Validaciones
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AdminEquiposViewModelTest {

    private lateinit var viewModel: AdminEquiposViewModel

    @Before
    fun preparar() {
        val repositorio = ProtocoloRepository(FakeUsuarioDao(), FakeProtocoloDao(), FakeEquipoDao())
        viewModel = AdminEquiposViewModel(repositorio)
    }

    @Test
    fun onCodigoCambia_conLetras_dejaSoloNumeros() {
        viewModel.onCodigoCambia("TR-0142")

        assertEquals("0142", viewModel.formulario.value.codigo)
    }

    @Test
    fun onGuardar_tipoOtroSinNombre_muestraError() {
        viewModel.onTipoCambia(Validaciones.TIPO_OTRO)

        viewModel.onGuardar { null }

        assertEquals("Ingresa el nombre del tipo", viewModel.formulario.value.errorNombreTipo)
    }

    @Test
    fun tipoFinal_transformador_armaElTexto() {
        viewModel.onTipoCambia(Validaciones.TIPO_TRANSFORMADOR)

        viewModel.onValorTipoCambia("500")

        assertEquals("Transformador 500 kVA", viewModel.formulario.value.tipoFinal)
    }
}