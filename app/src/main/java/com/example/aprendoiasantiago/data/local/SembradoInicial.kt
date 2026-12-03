package com.example.aprendoiasantiago.data.local

/**
 * Prepara la base local únicamente en su primera creación:
 * - Puntos, cápsulas y usuarios iniciales se siembran solo la primera vez, de modo que las ediciones
 *   o eliminaciones hechas por Admin/GenCont (o sincronizadas desde los microservicios) NO se pisen
 *   ni revivan al cerrar y volver a abrir la aplicación.
 * - Las rutas sugeridas se aseguran si la tabla está vacía (por ejemplo, tras migrar desde v2).
 */
class SembradoInicial(
    private val db: AppDatabase,
    private val yaSembrado: () -> Boolean = { false },
    private val marcarSembrado: () -> Unit = {}
) {
    suspend fun ejecutar() {
        if (db.rutaDao().contar() == 0) {
            db.rutaDao().guardarRutas(DatosEjemplo.rutas)
            db.rutaDao().guardarParadas(DatosEjemplo.paradas)
        }
        val baseInicializada = yaSembrado() || db.usuarioDao().contar() > 0 || db.puntoDao().contar() > 0
        if (!baseInicializada) {
            db.puntoDao().guardarTodos(DatosEjemplo.puntos)
            db.capsulaDao().guardarTodas(DatosEjemplo.capsulas)
            db.rutaDao().guardarRutas(DatosEjemplo.rutas)
            db.rutaDao().guardarParadas(DatosEjemplo.paradas)
            db.usuarioDao().insertarTodos(DatosEjemplo.usuarios)
        }
        marcarSembrado()
    }
}
