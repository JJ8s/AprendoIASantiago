package cl.triskeledu.progreso.model;

import jakarta.persistence.*;

/** Una cápsula completada por un usuario (un registro por par usuario + cápsula). */
@Entity
@Table(name = "progreso", uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "capsula_id"}))
public class Progreso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "capsula_id", nullable = false)
    private Long capsulaId;

    /** Lo que valía la cápsula al completarla, según contenido-service. */
    @Column(nullable = false)
    private int puntos;

    /** Bonificación por la selfie: 0 hasta que se registra; después vale el bono (una sola vez). */
    @Column(name = "puntos_selfie", nullable = false)
    private int puntosSelfie;

    @Column(name = "fecha_millis", nullable = false)
    private long fechaMillis;

    public Progreso() {}

    public Progreso(Long usuarioId, Long capsulaId, int puntos, long fechaMillis) {
        this.usuarioId = usuarioId;
        this.capsulaId = capsulaId;
        this.puntos = puntos;
        this.fechaMillis = fechaMillis;
    }

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public Long getCapsulaId() { return capsulaId; }
    public int getPuntos() { return puntos; }
    public int getPuntosSelfie() { return puntosSelfie; }
    public void setPuntosSelfie(int puntosSelfie) { this.puntosSelfie = puntosSelfie; }
    public long getFechaMillis() { return fechaMillis; }
}
