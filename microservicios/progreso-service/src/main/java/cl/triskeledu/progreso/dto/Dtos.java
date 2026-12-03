package cl.triskeledu.progreso.dto;

public final class Dtos {
    private Dtos() {}

    // ---------- Lo que responde este servicio (mismos campos que ya usa la app) ----------

    public record ProgresoResponse(Long usuarioId, Long capsulaId, boolean nuevo, int puntajeTotal) {}

    public record ProgresoDetalleResponse(Long capsulaId, int puntos, int puntosSelfie, long fechaMillis) {}

    public record RankingResponse(Long id, String nombreUsuario, String nombreVisible, int puntaje) {}

    public record ErrorResponse(int estado, String mensaje) {}

    // ---------- Lo que se lee de los otros servicios (solo los campos necesarios; el resto se ignora) ----------

    public record CapsulaRemota(Long id, int puntos) {}

    public record UsuarioRemoto(Long id, String nombreUsuario, String nombreVisible) {}
}
