package cl.triskeledu.progreso.service;

import cl.triskeledu.progreso.dto.Dtos.ProgresoDetalleResponse;
import cl.triskeledu.progreso.dto.Dtos.ProgresoResponse;
import cl.triskeledu.progreso.dto.Dtos.RankingResponse;
import cl.triskeledu.progreso.model.Progreso;
import cl.triskeledu.progreso.repository.ProgresoRepository;
import cl.triskeledu.progreso.repository.ProgresoRepository.PuntajeUsuario;
import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProgresoService {

    /** Bonificación por la selfie turística validada: una vez por cápsula (la misma regla que en la app). */
    public static final int BONUS_SELFIE = 100;

    private final ProgresoRepository progresos;
    private final ServiciosRemotos remotos;

    public ProgresoService(ProgresoRepository progresos, ServiciosRemotos remotos) {
        this.progresos = progresos;
        this.remotos = remotos;
    }

    /**
     * Registra que el usuario completó la cápsula y suma lo que vale según contenido-service.
     * Es idempotente: repetir la misma cápsula no suma de nuevo (anti-duplicados, igual que en la app).
     */
    @Transactional
    public ProgresoResponse completarCapsula(Long usuarioId, Long capsulaId) {
        remotos.verificarUsuario(usuarioId);
        boolean nuevo = !progresos.existsByUsuarioIdAndCapsulaId(usuarioId, capsulaId);
        if (nuevo) {
            int puntos = remotos.puntosDeCapsula(capsulaId);
            progresos.save(new Progreso(usuarioId, capsulaId, puntos, System.currentTimeMillis()));
        }
        return respuesta(usuarioId, capsulaId, nuevo);
    }

    /** Suma el bono de la selfie, solo si la cápsula ya está completada y solo la primera vez. */
    @Transactional
    public ProgresoResponse registrarSelfie(Long usuarioId, Long capsulaId) {
        Progreso p = progresos.findByUsuarioIdAndCapsulaId(usuarioId, capsulaId)
                .orElseThrow(() -> new NoEncontrado("El usuario " + usuarioId + " no ha completado la cápsula " + capsulaId));
        boolean nuevo = p.getPuntosSelfie() == 0;
        if (nuevo) {
            p.setPuntosSelfie(BONUS_SELFIE);
            progresos.save(p);
        }
        return respuesta(usuarioId, capsulaId, nuevo);
    }

    public List<Long> capsulasCompletadas(Long usuarioId) {
        remotos.verificarUsuario(usuarioId);
        return progresos.findByUsuarioId(usuarioId).stream().map(Progreso::getCapsulaId).toList();
    }

    public List<ProgresoDetalleResponse> detalleProgreso(Long usuarioId) {
        remotos.verificarUsuario(usuarioId);
        return progresos.findByUsuarioId(usuarioId).stream()
                .map(p -> new ProgresoDetalleResponse(p.getCapsulaId(), p.getPuntos(), p.getPuntosSelfie(), p.getFechaMillis()))
                .toList();
    }

    @Transactional
    public void eliminarPorUsuario(Long usuarioId) {
        progresos.deleteByUsuarioId(usuarioId);
    }

    @Transactional
    public void eliminarPorCapsula(Long capsulaId) {
        progresos.deleteByCapsulaId(capsulaId);
    }

    /**
     * Ranking: puntajes de este servicio + nombres de usuarios-service, mayor puntaje primero.
     * Un usuario eliminado en usuarios-service ya no viene en la lista, así que su progreso no aparece.
     */
    public List<RankingResponse> ranking() {
        Map<Long, Long> puntajes = progresos.puntajes().stream()
                .collect(Collectors.toMap(PuntajeUsuario::getUsuarioId, PuntajeUsuario::getPuntaje));
        return remotos.usuarios().stream()
                .map(u -> new RankingResponse(u.id(), u.nombreUsuario(), u.nombreVisible(),
                        puntajes.getOrDefault(u.id(), 0L).intValue()))
                .sorted(Comparator.comparingInt(RankingResponse::puntaje).reversed()
                        .thenComparing(RankingResponse::nombreVisible))
                .toList();
    }

    private ProgresoResponse respuesta(Long usuarioId, Long capsulaId, boolean nuevo) {
        return new ProgresoResponse(usuarioId, capsulaId, nuevo, (int) progresos.puntajeDe(usuarioId));
    }
}
