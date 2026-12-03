package cl.triskeledu.progreso.repository;

import cl.triskeledu.progreso.model.Progreso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProgresoRepository extends JpaRepository<Progreso, Long> {
    boolean existsByUsuarioIdAndCapsulaId(Long usuarioId, Long capsulaId);
    Optional<Progreso> findByUsuarioIdAndCapsulaId(Long usuarioId, Long capsulaId);
    List<Progreso> findByUsuarioId(Long usuarioId);
    void deleteByUsuarioId(Long usuarioId);
    void deleteByCapsulaId(Long capsulaId);

    /** Puntaje total de un usuario: puntos de sus cápsulas + bonos de selfie. */
    @Query("select coalesce(sum(p.puntos + p.puntosSelfie), 0) from Progreso p where p.usuarioId = :usuarioId")
    long puntajeDe(@Param("usuarioId") Long usuarioId);

    /** Puntaje total de cada usuario que tiene al menos una cápsula completada. */
    @Query("select p.usuarioId as usuarioId, sum(p.puntos + p.puntosSelfie) as puntaje from Progreso p group by p.usuarioId")
    List<PuntajeUsuario> puntajes();

    interface PuntajeUsuario {
        Long getUsuarioId();
        Long getPuntaje();
    }
}
