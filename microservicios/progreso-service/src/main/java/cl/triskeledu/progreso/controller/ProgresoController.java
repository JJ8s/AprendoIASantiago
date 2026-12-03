package cl.triskeledu.progreso.controller;

import cl.triskeledu.progreso.dto.Dtos.ProgresoDetalleResponse;
import cl.triskeledu.progreso.dto.Dtos.ProgresoResponse;
import cl.triskeledu.progreso.dto.Dtos.RankingResponse;
import cl.triskeledu.progreso.service.ProgresoService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Mismas rutas que antes tenía usuarios-service: el gateway las envía aquí y la app no cambia. */
@RestController
@RequestMapping("/api")
public class ProgresoController {

    private final ProgresoService servicio;

    public ProgresoController(ProgresoService servicio) {
        this.servicio = servicio;
    }

    /** Si la app manda {"puntos": n}, se ignora: cuánto vale la cápsula lo decide contenido-service. */
    @PostMapping("/usuarios/{id}/progreso/{capsulaId}")
    public ProgresoResponse completarCapsula(@PathVariable Long id, @PathVariable Long capsulaId) {
        return servicio.completarCapsula(id, capsulaId);
    }

    @PostMapping("/usuarios/{id}/progreso/{capsulaId}/selfie")
    public ProgresoResponse registrarSelfie(@PathVariable Long id, @PathVariable Long capsulaId) {
        return servicio.registrarSelfie(id, capsulaId);
    }

    @GetMapping("/usuarios/{id}/progreso")
    public List<Long> capsulasCompletadas(@PathVariable Long id) {
        return servicio.capsulasCompletadas(id);
    }

    @GetMapping("/usuarios/{id}/progreso/detalle")
    public List<ProgresoDetalleResponse> detalleProgreso(@PathVariable Long id) {
        return servicio.detalleProgreso(id);
    }

    @DeleteMapping("/usuarios/{id}/progreso")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarPorUsuario(@PathVariable Long id) {
        servicio.eliminarPorUsuario(id);
    }

    @DeleteMapping("/progreso/capsulas/{capsulaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarPorCapsula(@PathVariable Long capsulaId) {
        servicio.eliminarPorCapsula(capsulaId);
    }

    @GetMapping("/ranking")
    public List<RankingResponse> ranking() {
        return servicio.ranking();
    }
}
