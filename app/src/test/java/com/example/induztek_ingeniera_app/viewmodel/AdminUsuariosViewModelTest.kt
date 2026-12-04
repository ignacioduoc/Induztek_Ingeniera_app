package com.example.induztek_ingeniera_app.viewmodel

import com.example.induztek_ingeniera_app.data.FakeEquipoDao
import com.example.induztek_ingeniera_app.data.FakeProtocoloDao
import com.example.induztek_ingeniera_app.data.FakeUsuarioDao
import com.example.induztek_ingeniera_app.data.ProtocoloRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AdminUsuariosViewModelTest {

    private lateinit var viewModel: AdminUsuariosViewModel

    @Before
    fun preparar() {
        val repositorio = ProtocoloRepository(FakeUsuarioDao(), FakeProtocoloDao(), FakeEquipoDao())
        viewModel = AdminUsuariosViewModel(repositorio)
    }

    @Test
    fun onGuardar_conDigitoVerificadorMalo_muestraError() {
        viewModel.onRutCambia("16482913-9")

        viewModel.onGuardar()

        assertEquals("RUT inválido (revisa el dígito verificador)", viewModel.formulario.value.errorRut)
    }

    @Test
    fun onGuardar_conRutConPuntos_noMuestraError() {
        viewModel.onRutCambia("16.482.913-8")

        viewModel.onGuardar()

        assertNull(viewModel.formulario.value.errorRut)
    }

    @Test
    fun onGuardar_sinEmpresa_muestraErrorYNoGuarda() {
        viewModel.onGuardar()

        assertEquals("Elige la empresa", viewModel.formulario.value.errorEmpresa)
        assertFalse(viewModel.formulario.value.guardando)
    }
}