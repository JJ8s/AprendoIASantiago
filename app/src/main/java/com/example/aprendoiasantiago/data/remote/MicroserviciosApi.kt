package com.example.aprendoiasantiago.data.remote

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

// ---------- Objetos que viajan por la red (mismos nombres que en los microservicios Spring Boot) ----------

data class UsuarioRemoto(
    val id: Long,
    val nombreUsuario: String,
    val nombreVisible: String,
    val puntaje: Int,
    val correo: String? = null,
    val telefono: String? = null
)

data class RegistroPeticion(val nombreVisible: String, val nombreUsuario: String, val clave: String)
data class LoginPeticion(val nombreUsuario: String, val clave: String)
data class PerfilPeticion(val nombreVisible: String, val correo: String, val telefono: String)
data class ClavePeticion(val claveActual: String, val claveNueva: String)
data class ProgresoPeticion(val puntos: Int)
data class ProgresoRespuesta(val usuarioId: Long, val capsulaId: Long, val nuevo: Boolean, val puntajeTotal: Int)
data class ProgresoDetalleRemoto(val capsulaId: Long, val puntos: Int, val puntosSelfie: Int, val fechaMillis: Long)

data class PuntoRemoto(
    val id: Long = 0,
    val nombre: String,
    val descripcion: String,
    val latitud: Double,
    val longitud: Double,
    val altitud: Double
)

data class CapsulaRemota(
    val id: Long = 0,
    val puntoId: Long,
    val titulo: String,
    val urlVideo: String,
    val codigoQr: String,
    val puntos: Int
)

// ---------- Endpoints de usuarios y progreso (enrutados por el API Gateway a usuarios-service y progreso-service) ----------

interface UsuariosApi {
    @POST("usuarios") suspend fun registrar(@Body datos: RegistroPeticion): UsuarioRemoto
    @POST("auth/login") suspend fun login(@Body datos: LoginPeticion): UsuarioRemoto
    @GET("usuarios") suspend fun listar(): List<UsuarioRemoto>
    @PUT("usuarios/{id}") suspend fun actualizarPerfil(@Path("id") id: Long, @Body datos: PerfilPeticion): UsuarioRemoto
    @PUT("usuarios/{id}/clave") suspend fun cambiarClave(@Path("id") id: Long, @Body datos: ClavePeticion)
    @DELETE("usuarios/{id}") suspend fun eliminar(@Path("id") id: Long)
    @GET("ranking") suspend fun ranking(): List<UsuarioRemoto>
    @GET("usuarios/{id}/progreso") suspend fun progreso(@Path("id") id: Long): List<Long>
    @GET("usuarios/{id}/progreso/detalle") suspend fun progresoDetalle(@Path("id") id: Long): List<ProgresoDetalleRemoto>
    @DELETE("usuarios/{id}/progreso") suspend fun eliminarProgresoUsuario(@Path("id") id: Long)
    @DELETE("progreso/capsulas/{capsulaId}") suspend fun eliminarProgresoCapsula(@Path("capsulaId") capsulaId: Long)
    @POST("usuarios/{id}/progreso/{capsulaId}")
    suspend fun completarCapsula(
        @Path("id") id: Long,
        @Path("capsulaId") capsulaId: Long,
        @Body datos: ProgresoPeticion
    ): ProgresoRespuesta
    @POST("usuarios/{id}/progreso/{capsulaId}/selfie")
    suspend fun bonusSelfie(
        @Path("id") id: Long,
        @Path("capsulaId") capsulaId: Long
    ): ProgresoRespuesta
}

// ---------- Endpoints de contenido (enrutados por el API Gateway a contenido-service) ----------

interface ContenidoApi {
    @GET("puntos") suspend fun puntos(): List<PuntoRemoto>
    @POST("puntos") suspend fun crearPunto(@Body punto: PuntoRemoto): PuntoRemoto
    @PUT("puntos/{id}") suspend fun actualizarPunto(@Path("id") id: Long, @Body punto: PuntoRemoto): PuntoRemoto
    @DELETE("puntos/{id}") suspend fun eliminarPunto(@Path("id") id: Long)

    @GET("capsulas") suspend fun capsulas(): List<CapsulaRemota>
    @POST("capsulas") suspend fun crearCapsula(@Body capsula: CapsulaRemota): CapsulaRemota
    @PUT("capsulas/{id}") suspend fun actualizarCapsula(@Path("id") id: Long, @Body capsula: CapsulaRemota): CapsulaRemota
    @DELETE("capsulas/{id}") suspend fun eliminarCapsula(@Path("id") id: Long)
}

/** Cliente Retrofit único apuntando al API Gateway (`BuildConfig.URL_API` en `app/build.gradle.kts`). */
object RetrofitMicroservicios {
    // Tiempos cortos: si el servidor está apagado, la app responde rápido sin quedarse pegada.
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(com.example.aprendoiasantiago.BuildConfig.URL_API)
            .client(http)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val usuarios: UsuariosApi by lazy { retrofit.create(UsuariosApi::class.java) }
    val contenido: ContenidoApi by lazy { retrofit.create(ContenidoApi::class.java) }
}