package com.example.induztek_ingeniera_app.viewmodel

import com.example.induztek_ingeniera_app.model.Resultado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NuevoProtocoloViewModelTest {

    private lateinit var viewModel: NuevoProtocoloViewModel

    @Before
    fun preparar() {
        viewModel = NuevoProtocoloViewModel()
    }

    private fun llenarProtocoloValido() {
        viewModel.onAtBtCambia("12,4")
        viewModel.onAtTierraCambia("8,5")
        viewModel.onBtTierraCambia("6,2")
        viewModel.onIndicePolarizacionCambia("2,5")
        viewModel.onResultadoSeleccionado(Resultado.APROBADO)
    }

    @Test
    fun onGuardar_conDatosValidos_devuelveProtocolo() {
        llenarProtocoloValido()

        val protocolo = viewModel.onGuardar(1, 1)

        assertNotNull(protocolo)
        assertTrue(viewModel.uiState.value.guardado)
    }

    @Test
    fun onGuardar_conMedicionEnCero_muestraError() {
        llenarProtocoloValido()
        viewModel.onAtBtCambia("0")

        viewModel.onGuardar(1, 1)

        assertEquals("Debe ser mayor que 0", viewModel.uiState.value.errorAtBt)
        assertFalse(viewModel.uiState.value.guardado)
    }

    @Test
    fun onGuardar_rechazadoSinObservaciones_devuelveNull() {
        llenarProtocoloValido()
        viewModel.onResultadoSeleccionado(Resultado.RECHAZADO)

        val protocolo = viewModel.onGuardar(1, 1)

        assertNull(protocolo)
    }
}