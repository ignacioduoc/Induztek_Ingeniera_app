package com.example.induztek_ingeniera_app.viewmodel

import com.example.induztek_ingeniera_app.data.FakeEquipoDao
import com.example.induztek_ingeniera_app.data.FakeProtocoloDao
import com.example.induztek_ingeniera_app.data.FakeUsuarioDao
import com.example.induztek_ingeniera_app.data.ProtocoloRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class LoginViewModelTest {

    private lateinit var viewModel: LoginViewModel

    @Before
    fun preparar() {
        val repositorio = ProtocoloRepository(FakeUsuarioDao(), FakeProtocoloDao(), FakeEquipoDao())
        viewModel = LoginViewModel(repositorio)
    }

    @Test
    fun onIngresar_conCamposVacios_muestraErrores() {
        viewModel.onIngresar()

        assertEquals("Ingresa tu correo", viewModel.uiState.value.errorCorreo)
        assertEquals("Ingresa tu contraseña", viewModel.uiState.value.errorContrasena)
    }

    @Test
    fun onIngresar_conContrasenaCorta_muestraError() {
        viewModel.onCorreoCambia("tecnico@gmail.com")
        viewModel.onContrasenaCambia("123")

        viewModel.onIngresar()

        assertEquals("Mínimo 6 caracteres", viewModel.uiState.value.errorContrasena)
    }

    @Test
    fun onIngresar_conCorreoSinPunto_muestraError() {
        viewModel.onCorreoCambia("tecnico@gmail")
        viewModel.onContrasenaCambia("123456")

        viewModel.onIngresar()

        assertEquals("Ingresa un correo válido", viewModel.uiState.value.errorCorreo)
        assertNull(viewModel.uiState.value.errorContrasena)
    }
}