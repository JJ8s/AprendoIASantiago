package com.example.aprendoiasantiago.data.repository

import com.example.aprendoiasantiago.data.local.CapsulaDao
import com.example.aprendoiasantiago.data.local.ProgresoDao
import com.example.aprendoiasantiago.data.local.PuntoDao
import com.example.aprendoiasantiago.data.local.UsuarioDao
import com.example.aprendoiasantiago.data.model.CapsulaEntity
import com.example.aprendoiasantiago.data.model.ProgresoEntity
import com.example.aprendoiasantiago.data.model.PuntoTuristicoEntity
import com.example.aprendoiasantiago.data.model.UsuarioEntity
import com.example.aprendoiasantiago.data.remote.CapsulaRemota
import com.example.aprendoiasantiago.data.remote.ClavePeticion
import com.example.aprendoiasantiago.data.remote.ContenidoApi
import com.example.aprendoiasantiago.data.remote.LoginPeticion
import com.example.aprendoiasantiago.data.remote.PerfilPeticion
import com.example.aprendoiasantiago.data.remote.ProgresoDetalleRemoto
import com.example.aprendoiasantiago.data.remote.ProgresoPeticion
import com.example.aprendoiasantiago.data.remote.PuntoRemoto
import com.example.aprendoiasantiago.data.remote.RegistroPeticion
import com.example.aprendoiasantiago.data.remote.Respuesta
import com.example.aprendoiasantiago.data.remote.TipoFallo
import com.example.aprendoiasantiago.data.remote.UsuarioRemoto
import com.example.aprendoiasantiago.data.remote.UsuariosApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException

/**
 * Puente entre la app y los microservicios Spring Boot (a través del API Gateway).
 *
 * Regla de diseño: **Room sigue siendo la base de la app** (así el juego funciona sin red) y los
 * microservicios son la fuente compartida. Por eso aquí se hace:
 *  - "empujar": mandar al servidor lo que pasa en la app (registro, perfil, progreso, CRUD de contenido);
 *  - "traer": sincronizar en Room usuarios reales, puntos, cápsulas, progreso y ranking del servidor.
 * Si el servidor no responde, nada se rompe: se avisa y la app sigue con sus datos locales.
 */
class ServidorRepository(
    private val usuariosApi: UsuariosApi,
    private val contenidoApi: ContenidoApi,
    private val puntoDao: PuntoDao,
    private val capsulaDao: CapsulaDao,
    private val usuarioDao: UsuarioDao,
    /** Para las tareas "en segundo plano" que no deben hacer esperar al jugador (progreso, perfil). */
    private val alcance: CoroutineScope,
    private val progresoDao: ProgresoDao? = null,
    private val estricto: Boolean = false
) {
    private val _aviso = MutableStateFlow<String?>(null)
    /** Último mensaje para el usuario (por ejemplo "Sin conexión con el servidor"). */
    val aviso: StateFlow<String?> = _aviso.asStateFlow()

    private val idsRemotos = mutableMapOf<String, Long>()
    private val syncMutex = Mutex()

    fun avisar(texto: String) { _aviso.value = texto }
    fun avisoVisto() { _aviso.value = null }

    // ------------------------------------------------------------------------------------------
    // Usuarios y progreso
    // ------------------------------------------------------------------------------------------

    suspend fun iniciarSesion(alias: String, clave: String): Respuesta<UsuarioRemoto> =
        llamar { usuariosApi.login(LoginPeticion(alias, clave)) }.alRecordarId()

    suspend fun registrar(nombreVisible: String, alias: String, clave: String): Respuesta<UsuarioRemoto> =
        llamar { usuariosApi.registrar(RegistroPeticion(nombreVisible, alias, clave)) }.alRecordarId()

    fun notificarPerfil(alias: String, nombre: String, correo: String, telefono: String) = enSegundoPlano {
        val id = idRemoto(alias) ?: return@enSegundoPlano
        llamar { usuariosApi.actualizarPerfil(id, PerfilPeticion(nombre, correo, telefono)) }
    }

    fun notificarClave(alias: String, actual: String, nueva: String) = enSegundoPlano {
        val id = idRemoto(alias) ?: return@enSegundoPlano
        llamar { usuariosApi.cambiarClave(id, ClavePeticion(actual, nueva)) }
    }

    fun notificarEliminacion(alias: String) = enSegundoPlano {
        val id = idRemoto(alias) ?: return@enSegundoPlano
        llamar { usuariosApi.eliminar(id) }
        llamar { usuariosApi.eliminarProgresoUsuario(id) }
        idsRemotos.remove(alias.lowercase())
        sincronizarRanking()
    }

    /** Avisa al servidor que el jugador completó una cápsula y luego refresca su puntaje y el ranking. */
    fun notificarProgreso(alias: String, capsulaId: Long, puntos: Int) = enSegundoPlano {
        val id = idRemoto(alias) ?: return@enSegundoPlano
        val r = llamar { usuariosApi.completarCapsula(id, capsulaId, ProgresoPeticion(puntos)) }
        if (r is Respuesta.Ok) {
            usuarioDao.buscarPorAlias(alias)?.let { usuarioDao.actualizarPuntaje(it.id, r.valor.puntajeTotal) }
        }
        sincronizarRanking()
    }

    /** Avisa a progreso-service el bono por selfie válida y luego refresca su puntaje y el ranking. */
    fun notificarSelfie(alias: String, capsulaId: Long) = enSegundoPlano {
        val id = idRemoto(alias) ?: return@enSegundoPlano
        val r = llamar { usuariosApi.bonusSelfie(id, capsulaId) }
        if (r is Respuesta.Ok) {
            usuarioDao.buscarPorAlias(alias)?.let { usuarioDao.actualizarPuntaje(it.id, r.valor.puntajeTotal) }
        }
        sincronizarRanking()
    }

    /** Limpia en progreso-service los registros asociados a cápsulas eliminadas. */
    fun limpiarProgresoCapsulas(idsCapsulas: List<Long>) = enSegundoPlano {
        idsCapsulas.forEach { id -> llamar { usuariosApi.eliminarProgresoCapsula(id) } }
        sincronizarRanking()
    }

    /**
     * Sincronización bidireccional completa al iniciar sesión o registrarse un jugador:
     * 1) Trae puntos y cápsulas vigentes para asegurar llaves foráneas válidas en Room.
     * 2) Empuja al servidor cualquier progreso o selfie que el jugador hubiera guardado sin conexión.
     * 3) Descarga las cápsulas completadas del servidor (con fecha y estado de selfie) hacia Room.
     * 4) Ajusta el puntaje local al total autoritativo del servidor y refresca usuarios/ranking.
     */
    suspend fun sincronizarSesionUsuario(usuarioLocalId: Long, remotoId: Long, alias: String) {
        idsRemotos[alias.lowercase()] = remotoId
        sincronizarContenido()

        val pDao = progresoDao
        if (pDao != null) {
            val locales = pDao.listarPorUsuario(usuarioLocalId)
            val detalleInicial = obtenerDetalleProgresoRemoto(remotoId)
            if (detalleInicial != null) {
                val mapaRemoto = detalleInicial.associateBy { it.capsulaId }
                var empujoCambios = false
                for (loc in locales) {
                    val rem = mapaRemoto[loc.capsulaId]
                    if (rem == null) {
                        val rCap = llamar { usuariosApi.completarCapsula(remotoId, loc.capsulaId, ProgresoPeticion(0)) }
                        if (rCap is Respuesta.Ok) empujoCambios = true
                    }
                    if (loc.selfieUri != null && (rem == null || rem.puntosSelfie == 0)) {
                        val rSelfie = llamar { usuariosApi.bonusSelfie(remotoId, loc.capsulaId) }
                        if (rSelfie is Respuesta.Ok) empujoCambios = true
                    }
                }

                val detalleFinal = if (empujoCambios) {
                    obtenerDetalleProgresoRemoto(remotoId) ?: detalleInicial
                } else {
                    detalleInicial
                }

                val idsCapsulasValidas = capsulaDao.listarIds().toSet()
                for (rem in detalleFinal) {
                    if (idsCapsulasValidas.isNotEmpty() && rem.capsulaId !in idsCapsulasValidas) continue
                    val previo = pDao.buscar(usuarioLocalId, rem.capsulaId)
                    if (previo == null) {
                        pDao.registrarSiNuevo(
                            ProgresoEntity(
                                usuarioId = usuarioLocalId,
                                capsulaId = rem.capsulaId,
                                completada = true,
                                fechaMillis = rem.fechaMillis.takeIf { it > 0L },
                                selfieUri = if (rem.puntosSelfie > 0) SELFIE_REMOTA_URI else null
                            )
                        )
                    } else if (previo.selfieUri == null && rem.puntosSelfie > 0) {
                        pDao.guardarSelfie(usuarioLocalId, rem.capsulaId, SELFIE_REMOTA_URI)
                    }
                }

                val puntajeTotal = detalleFinal
                    .filter { idsCapsulasValidas.isEmpty() || it.capsulaId in idsCapsulasValidas }
                    .sumOf { it.puntos + it.puntosSelfie }
                usuarioDao.actualizarPuntaje(usuarioLocalId, puntajeTotal)
            }
        }

        sincronizarEnSegundoPlano()
    }

    private suspend fun obtenerDetalleProgresoRemoto(remotoId: Long): List<ProgresoDetalleRemoto>? {
        val det = llamar { usuariosApi.progresoDetalle(remotoId) }
        if (det is Respuesta.Ok) return det.valor
        val ids = (llamar { usuariosApi.progreso(remotoId) } as? Respuesta.Ok)?.valor ?: return null
        return ids.map { capId ->
            val pts = capsulaDao.buscarPorId(capId)?.puntos ?: 0
            ProgresoDetalleRemoto(capsulaId = capId, puntos = pts, puntosSelfie = 0, fechaMillis = 0L)
        }
    }

    /** Id del usuario en el servidor (se busca por alias y se recuerda). `null` si no hay conexión o no existe. */
    private suspend fun idRemoto(alias: String): Long? {
        idsRemotos[alias.lowercase()]?.let { return it }
        val lista = (llamar { usuariosApi.listar() } as? Respuesta.Ok)?.valor ?: return null
        lista.forEach { idsRemotos[it.nombreUsuario.lowercase()] = it.id }
        return idsRemotos[alias.lowercase()]
    }

    // ------------------------------------------------------------------------------------------
    // Traer datos del servidor a Room
    // ------------------------------------------------------------------------------------------

    /** Copia usuarios, puntos, cápsulas y ranking del servidor a la base local. Devuelve `true` si el servidor respondió. */
    suspend fun sincronizar(): Boolean = syncMutex.withLock {
        val contenido = sincronizarContenido()
        val usuariosRemotos = sincronizarUsuarios()
        val ranking = sincronizarRanking(usuariosRemotos)
        contenido && ranking
    }

    fun sincronizarEnSegundoPlano() = enSegundoPlano { sincronizar() }

    private suspend fun sincronizarContenido(): Boolean {
        val puntos = (llamar { contenidoApi.puntos() } as? Respuesta.Ok)?.valor ?: return false
        val capsulas = (llamar { contenidoApi.capsulas() } as? Respuesta.Ok)?.valor ?: return false
        if (puntos.isEmpty()) return true // un servidor vacío no debe borrar ni pisar lo que ya hay
        return try {
            puntoDao.guardarTodos(puntos.map { it.aEntidad() }) // primero los puntos: las cápsulas dependen de ellos
            capsulaDao.guardarTodas(capsulas.map { it.aEntidad() })
            if (capsulas.isEmpty()) {
                capsulaDao.eliminarTodas()
            } else {
                capsulaDao.eliminarFueraDe(capsulas.map { it.id })
            }
            puntoDao.eliminarFueraDe(puntos.map { it.id })
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Sincroniza la lista real de cuentas registradas en `usuarios-service`:
     * - Asegura que todas las cuentas reales aparezcan en Room como perfiles activos (`claveHash != ""`)
     *   incluso tras reinstalar la app o registrarse en otro teléfono (así aparecen en Login y Admin).
     * - Destraba cualquier cuenta real que hubiese quedado con `claveHash == ""` por versiones previas.
     * - Elimina de Room cuentas que hayan sido borradas en el servidor (sin tocar los NPCs ficticios de ranking).
     */
    private suspend fun sincronizarUsuarios(): Set<String> {
        val lista = (llamar { usuariosApi.listar() } as? Respuesta.Ok)?.valor ?: return emptySet()
        if (lista.isEmpty()) return emptySet()
        val aliasesServidor = mutableSetOf<String>()
        try {
            for (u in lista) {
                val aliasMin = u.nombreUsuario.lowercase()
                aliasesServidor.add(aliasMin)
                idsRemotos[aliasMin] = u.id

                val local = usuarioDao.buscarPorAlias(u.nombreUsuario)
                if (local == null) {
                    usuarioDao.insertarJugador(
                        UsuarioEntity(
                            nombreUsuario = u.nombreUsuario,
                            claveHash = CLAVE_REMOTA_PENDIENTE,
                            nombreVisible = u.nombreVisible,
                            puntaje = 0,
                            correo = u.correo.orEmpty(),
                            telefono = u.telefono.orEmpty()
                        )
                    )
                } else {
                    if (local.claveHash.isEmpty()) {
                        usuarioDao.actualizarClave(local.id, CLAVE_REMOTA_PENDIENTE)
                    }
                    val correoRem = u.correo.orEmpty()
                    val telRem = u.telefono.orEmpty()
                    if (local.nombreVisible != u.nombreVisible || local.correo != correoRem || local.telefono != telRem) {
                        usuarioDao.actualizarDatos(local.id, u.nombreVisible, correoRem, telRem)
                    }
                }
            }

            // Limpiar cuentas eliminadas en el servidor (conserva NPCs sintéticos cuyo claveHash == "").
            val activosLocales = usuarioDao.listarPerfilesActivos()
            for (loc in activosLocales) {
                if (loc.nombreUsuario.lowercase() !in aliasesServidor) {
                    if (estricto || loc.claveHash == CLAVE_REMOTA_PENDIENTE) {
                        usuarioDao.eliminarPorId(loc.id)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Si algo falla en la limpieza secundaria, mantenemos los aliases ya leídos.
        }
        return aliasesServidor
    }

    private suspend fun sincronizarRanking(aliasesServidor: Set<String> = emptySet()): Boolean {
        val remotos = (llamar { usuariosApi.ranking() } as? Respuesta.Ok)?.valor ?: return false
        try {
            for (r in remotos) {
                val aliasMin = r.nombreUsuario.lowercase()
                idsRemotos[aliasMin] = r.id
                val local = usuarioDao.buscarPorAlias(r.nombreUsuario)
                if (local == null) {
                    val hashInicial = if (aliasMin in aliasesServidor) CLAVE_REMOTA_PENDIENTE else ""
                    usuarioDao.insertarJugador(
                        UsuarioEntity(
                            nombreUsuario = r.nombreUsuario,
                            claveHash = hashInicial,
                            nombreVisible = r.nombreVisible,
                            puntaje = r.puntaje
                        )
                    )
                } else {
                    val esCuentaDelServidor = aliasMin in aliasesServidor || local.claveHash == CLAVE_REMOTA_PENDIENTE
                    val debeActualizarPuntaje = if (estricto && esCuentaDelServidor) {
                        r.puntaje != local.puntaje
                    } else {
                        r.puntaje > local.puntaje
                    }
                    if (debeActualizarPuntaje) {
                        usuarioDao.actualizarPuntaje(local.id, r.puntaje)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }
        return true
    }

    // ------------------------------------------------------------------------------------------
    // CRUD de contenido (Panel de administración y Creador de contenido)
    // ------------------------------------------------------------------------------------------

    suspend fun guardarPunto(p: PuntoTuristicoEntity): Respuesta<PuntoRemoto> =
        llamar { if (p.id == 0L) contenidoApi.crearPunto(p.aRemoto()) else contenidoApi.actualizarPunto(p.id, p.aRemoto()) }

    suspend fun eliminarPunto(id: Long): Respuesta<Unit> = llamar { contenidoApi.eliminarPunto(id) }

    suspend fun guardarCapsula(c: CapsulaEntity): Respuesta<CapsulaRemota> =
        llamar { if (c.id == 0L) contenidoApi.crearCapsula(c.aRemota()) else contenidoApi.actualizarCapsula(c.id, c.aRemota()) }

    suspend fun eliminarCapsula(id: Long): Respuesta<Unit> = llamar { contenidoApi.eliminarCapsula(id) }

    /** Texto para el usuario según por qué falló la llamada. */
    fun mensajeDe(fallo: Respuesta.Fallo, localmente: Boolean): String = when (fallo.tipo) {
        TipoFallo.SIN_CONEXION ->
            if (localmente) "Sin conexión con el servidor: se guardó solo en este teléfono." else "Sin conexión con el servidor."
        TipoFallo.CONFLICTO -> "Ya existe un elemento con ese código QR."
        TipoFallo.NO_ENCONTRADO -> "El servidor no encontró ese elemento."
        TipoFallo.NO_AUTORIZADO -> "El servidor rechazó las credenciales."
        TipoFallo.SERVIDOR -> "El servidor respondió con un error (${fallo.detalle})."
    }

    // ------------------------------------------------------------------------------------------

    private fun Respuesta<UsuarioRemoto>.alRecordarId(): Respuesta<UsuarioRemoto> {
        if (this is Respuesta.Ok) idsRemotos[valor.nombreUsuario.lowercase()] = valor.id
        return this
    }

    private fun enSegundoPlano(bloque: suspend () -> Unit) {
        alcance.launch { bloque() }
    }

    private suspend fun <T> llamar(bloque: suspend () -> T): Respuesta<T> =
        try {
            Respuesta.Ok(bloque())
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Respuesta.Fallo(
                when (e.code()) {
                    401 -> TipoFallo.NO_AUTORIZADO
                    404 -> TipoFallo.NO_ENCONTRADO
                    409 -> TipoFallo.CONFLICTO
                    502, 503, 504 -> TipoFallo.SIN_CONEXION
                    else -> TipoFallo.SERVIDOR
                },
                "HTTP ${e.code()}"
            )
        } catch (e: IOException) {
            Respuesta.Fallo(TipoFallo.SIN_CONEXION, e.message.orEmpty())
        } catch (e: Exception) {
            Respuesta.Fallo(TipoFallo.SERVIDOR, e.message.orEmpty())
        }

    companion object {
        /** Marca cuentas reales del servidor cuya clave aún no se ha validado localmente en este dispositivo. */
        const val CLAVE_REMOTA_PENDIENTE = "REMOTO_SIN_CLAVE_LOCAL"
        const val SELFIE_REMOTA_URI = "remoto://selfie"
    }
}

// ---------- Conversiones entre lo que viaja por la red y lo que guarda Room ----------

fun PuntoRemoto.aEntidad() = PuntoTuristicoEntity(id, nombre, descripcion, latitud, longitud, altitud)
fun PuntoTuristicoEntity.aRemoto() = PuntoRemoto(id, nombre, descripcion, latitud, longitud, altitud)
fun CapsulaRemota.aEntidad() = CapsulaEntity(id, puntoId, titulo, urlVideo, codigoQr, puntos)
fun CapsulaEntity.aRemota() = CapsulaRemota(id, puntoId, titulo, urlVideo, codigoQr, puntos)
