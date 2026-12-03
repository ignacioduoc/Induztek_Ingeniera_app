package com.example.induztek_ingeniera_app.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query


interface AuthApi {

    @POST("api/auth/login")
    suspend fun iniciarSesion(@Body datos: LoginRequest): LoginResponse

    @POST("api/auth/credenciales")
    suspend fun crearCredencial(@Body datos: CredencialRequest): Response<Unit>

    @POST("api/auth/configurar")
    suspend fun configurar(@Body datos: CambiarContrasenaRequest): Response<Unit>

    @POST("api/auth/olvide")
    suspend fun olvide(@Body datos: OlvideRequest): Response<Unit>

    @POST("api/auth/restablecer")
    suspend fun restablecer(@Body datos: RestablecerRequest): Response<Unit>

    @GET("api/auth/existe")
    suspend fun existeCorreo(@Query("correo") correo: String): Boolean

    @GET("api/auth/credenciales")
    suspend fun listarCorreos(): List<CorreoUsuarioResponse>

    @PUT("api/auth/credenciales/{usuarioId}/reiniciar")
    suspend fun reiniciarContrasena(
        @Path("usuarioId") usuarioId: Long,
        @Body datos: ReinicioRequest
    ): Response<Unit>
}

data class CorreoUsuarioResponse(
    val usuarioId: Long,
    val correo: String
)

data class ReinicioRequest(
    val contrasenaNueva: String
)