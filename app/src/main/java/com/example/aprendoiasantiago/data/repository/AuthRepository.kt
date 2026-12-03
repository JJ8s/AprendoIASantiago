package com.example.aprendoiasantiago.data.repository

import com.example.aprendoiasantiago.data.local.UsuarioDao
import com.example.aprendoiasantiago.data.model.UsuarioEntity
import com.example.aprendoiasantiago.data.remote.Respuesta
import com.example.aprendoiasantiago.data.remote.TipoFallo
import com.example.aprendoiasantiago.data.remote.UsuarioRemoto
import com.example.aprendoiasantiago.utils.Hash
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow

/** Modo estricto: el microservicio de usuarios no respondió, así que no se permite iniciar sesión ni registrarse. */
class ServidorNoDisponibleException(mensaje: String) : Exception(mensaje)

class AuthRepository(
    private val usuarioDao: UsuarioDao,
    /** Termina cuando la base ya tiene sus datos iniciales. */
    private val sembradoListo: Deferred<Unit>,
    /** Microservicios (opcional): si es `null` o no responde, todo funciona solo con la base local. */
    private val servidor: ServidorRepository? = null,
    /**
     * Modo estricto (`-PmodoEstricto=true`): sin el microservicio de usuarios no hay login ni registro
     * (no se usa la base local como respaldo). Con `false` la app sigue funcionando sin conexión.
     */
    private val estricto: Boolean = false
) {
    /** Observa en tiempo real todos los perfiles creados en el dispositivo (Pantalla 3). */
    fun observarPerfilesActivos(): Flow<List<UsuarioEntity>> =
        usuarioDao.observarPerfilesActivos()

    /** Devuelve el usuario si las credenciales son correctas, o `null` si no lo son. */
    suspend fun iniciarSesion(nombreUsuario: String, clave: String): UsuarioEntity? {
        sembradoListo.await()
        val alias = nombreUsuario.trim()
        // 1) Con red: el microservicio valida las credenciales y la app sincroniza perfil + progreso en Room.
        val remoto = servidor?.iniciarSesion(alias, clave)
        if (remoto is Respuesta.Ok) return espejarLocal(remoto.valor, clave)
        if (estricto && remoto is Respuesta.Fallo) {
            // Credenciales mal escritas (o usuario inexistente) = null; cualquier otra falla = servidor caído.
            if (remoto.tipo == TipoFallo.NO_AUTORIZADO || remoto.tipo == TipoFallo.NO_ENCONTRADO) return null
            throw ServidorNoDisponibleException("El servidor de usuarios no responde (${remoto.tipo})")
        }
        // 2) Sin red (o usuario creado solo en este teléfono): se valida contra la base local.
        return usuarioDao.buscarPorCredenciales(nombreUsuario = alias, claveHash = Hash.sha256(clave))
    }

    /**
     * Crea o actualiza en Room al usuario que el servidor acaba de aceptar (login o registro),
     * evitando condiciones de carrera con sincronizaciones en segundo plano, y sincroniza su progreso.
     */
    private suspend fun espejarLocal(
        remoto: UsuarioRemoto,
        clave: String,
        avatarIndice: Int? = null
    ): UsuarioEntity? {
        val hash = Hash.sha256(clave)
        var local = usuarioDao.buscarPorAlias(remoto.nombreUsuario)
        if (local == null) {
            val insertado = usuarioDao.insertarJugador(
                UsuarioEntity(
                    nombreUsuario = remoto.nombreUsuario,
                    claveHash = hash,
                    nombreVisible = remoto.nombreVisible,
                    puntaje = remoto.puntaje,
                    correo = remoto.correo.orEmpty(),
                    telefono = remoto.telefono.orEmpty(),
                    avatarIndice = avatarIndice ?: 0
                )
            )
            local = usuarioDao.buscarPorAlias(remoto.nombreUsuario)
            // Si otra corrutina insertó el alias justo antes (ej. sincronizarRanking), actualizamos esa fila.
            if (insertado == -1L && local != null) {
                actualizarFilaExistente(local, remoto, hash, avatarIndice)
            }
        } else {
            actualizarFilaExistente(local, remoto, hash, avatarIndice)
        }

        val definitivo = local ?: usuarioDao.buscarPorAlias(remoto.nombreUsuario)
        if (definitivo != null && definitivo.id > 0L) {
            servidor?.sincronizarSesionUsuario(definitivo.id, remoto.id, remoto.nombreUsuario)
        } else {
            servidor?.sincronizarEnSegundoPlano()
        }
        return usuarioDao.buscarPorAlias(remoto.nombreUsuario) ?: definitivo
    }

    private suspend fun actualizarFilaExistente(
        local: UsuarioEntity,
        remoto: UsuarioRemoto,
        hash: String,
        avatarIndice: Int?
    ) {
        if (local.claveHash != hash) {
            usuarioDao.actualizarClave(local.id, hash)
        }
        val correoRem = remoto.correo.orEmpty()
        val telRem = remoto.telefono.orEmpty()
        if (local.nombreVisible != remoto.nombreVisible || local.correo != correoRem || local.telefono != telRem) {
            usuarioDao.actualizarDatos(local.id, remoto.nombreVisible, correoRem, telRem)
        }
        if (avatarIndice != null && avatarIndice != local.avatarIndice) {
            usuarioDao.actualizarAvatarIndice(local.id, avatarIndice)
        }
        if (remoto.puntaje > local.puntaje) {
            usuarioDao.actualizarPuntaje(local.id, remoto.puntaje)
        }
    }

    /**
     * Registra un nuevo jugador en el servidor y en SQLite (Pantalla 2).
     * Devuelve el usuario creado, o `null` si el alias ya estaba ocupado.
     */
    suspend fun registrarJugador(
        nombreVisible: String,
        alias: String,
        clave: String,
        avatarIndice: Int = 0
    ): UsuarioEntity? {
        sembradoListo.await()
        val aliasLimpio = alias.trim()
        val nombreLimpio = nombreVisible.trim()

        // Con red, el alias debe ser único en el servidor y se espeja en Room sin fallar si ranking ya lo trajo.
        val remoto = servidor?.registrar(nombreLimpio, aliasLimpio, clave)
        if (remoto is Respuesta.Ok) {
            return espejarLocal(remoto.valor, clave, avatarIndice)
        }
        if (remoto is Respuesta.Fallo && remoto.tipo == TipoFallo.CONFLICTO) return null
        if (estricto && remoto is Respuesta.Fallo) {
            throw ServidorNoDisponibleException("El servidor de usuarios no responde (${remoto.tipo})")
        }

        // Modo offline (cuando estricto = false y no hay servidor disponible)
        val nuevoId = usuarioDao.insertarJugador(
            UsuarioEntity(
                nombreUsuario = aliasLimpio,
                claveHash = Hash.sha256(clave),
                nombreVisible = nombreLimpio,
                puntaje = 0,
                avatarIndice = avatarIndice
            )
        )
        if (nuevoId == -1L) return null

        return usuarioDao.buscarPorCredenciales(
            nombreUsuario = aliasLimpio,
            claveHash = Hash.sha256(clave)
        )
    }

    /** Elimina un jugador de la base de datos por su ID (Panel Admin) */
    suspend fun eliminarJugador(id: Long) {
        val alias = usuarioDao.buscarPorId(id)?.nombreUsuario
        usuarioDao.eliminarPorId(id)
        if (alias != null) servidor?.notificarEliminacion(alias)
    }
}
