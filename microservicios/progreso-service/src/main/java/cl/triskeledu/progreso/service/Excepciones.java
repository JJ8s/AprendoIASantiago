package cl.triskeledu.progreso.service;

public final class Excepciones {
    private Excepciones() {}

    public static class NoEncontrado extends RuntimeException {
        public NoEncontrado(String mensaje) { super(mensaje); }
    }

    /** Otro microservicio (contenido o usuarios) no respondió: se contesta 503. */
    public static class ServicioNoDisponible extends RuntimeException {
        public ServicioNoDisponible(String mensaje) { super(mensaje); }
    }
}
