package cl.triskeledu.progreso.service;

import cl.triskeledu.progreso.dto.Dtos.ProgresoResponse;
import cl.triskeledu.progreso.dto.Dtos.RankingResponse;
import cl.triskeledu.progreso.dto.Dtos.UsuarioRemoto;
import cl.triskeledu.progreso.model.Progreso;
import cl.triskeledu.progreso.repository.ProgresoRepository;
import cl.triskeledu.progreso.repository.ProgresoRepository.PuntajeUsuario;
import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import cl.triskeledu.progreso.service.Excepciones.ServicioNoDisponible;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProgresoServiceTest {

    @Mock ProgresoRepository progresos;
    @Mock ServiciosRemotos remotos;
    ProgresoService servicio;

    @BeforeEach
    void preparar() {
        servicio = new ProgresoService(progresos, remotos);
    }

    @Test
    void completarCapsulaNuevaSumaLosPuntosQueDiceContenido() {
        when(progresos.existsByUsuarioIdAndCapsulaId(1L, 5L)).thenReturn(false);
        when(remotos.puntosDeCapsula(5L)).thenReturn(15);
        when(progresos.puntajeDe(1L)).thenReturn(25L);

        ProgresoResponse r = servicio.completarCapsula(1L, 5L);

        assertTrue(r.nuevo());
        assertEquals(25, r.puntajeTotal());
        verify(remotos).verificarUsuario(1L);
        verify(progresos).save(argThat(p -> p.getUsuarioId() == 1L && p.getCapsulaId() == 5L && p.getPuntos() == 15));
    }

    @Test
    void completarLaMismaCapsulaNoSumaNiConsultaContenido() {
        when(progresos.existsByUsuarioIdAndCapsulaId(1L, 5L)).thenReturn(true);
        when(progresos.puntajeDe(1L)).thenReturn(10L);

        ProgresoResponse r = servicio.completarCapsula(1L, 5L);

        assertFalse(r.nuevo());
        assertEquals(10, r.puntajeTotal());
        verify(remotos, never()).puntosDeCapsula(anyLong());
        verify(progresos, never()).save(any());
    }

    @Test
    void usuarioInexistenteNoGuardaNada() {
        doThrow(new NoEncontrado("no existe")).when(remotos).verificarUsuario(9L);

        assertThrows(NoEncontrado.class, () -> servicio.completarCapsula(9L, 5L));
        assertThrows(NoEncontrado.class, () -> servicio.capsulasCompletadas(9L));
        verify(progresos, never()).save(any());
    }

    @Test
    void siContenidoNoRespondeNoSeGuardaElProgreso() {
        when(progresos.existsByUsuarioIdAndCapsulaId(1L, 5L)).thenReturn(false);
        when(remotos.puntosDeCapsula(5L)).thenThrow(new ServicioNoDisponible("contenido-service no responde"));

        assertThrows(ServicioNoDisponible.class, () -> servicio.completarCapsula(1L, 5L));
        verify(progresos, never()).save(any());
    }

    @Test
    void elBonoDeSelfieSeSumaUnaSolaVez() {
        Progreso p = new Progreso(1L, 5L, 15, 0L);
        when(progresos.findByUsuarioIdAndCapsulaId(1L, 5L)).thenReturn(Optional.of(p));

        assertTrue(servicio.registrarSelfie(1L, 5L).nuevo());
        assertEquals(ProgresoService.BONUS_SELFIE, p.getPuntosSelfie());
        assertFalse(servicio.registrarSelfie(1L, 5L).nuevo());
        verify(progresos, times(1)).save(p);
    }

    @Test
    void selfieDeUnaCapsulaNoCompletadaEsNoEncontrado() {
        when(progresos.findByUsuarioIdAndCapsulaId(1L, 5L)).thenReturn(Optional.empty());

        assertThrows(NoEncontrado.class, () -> servicio.registrarSelfie(1L, 5L));
    }

    @Test
    void rankingCruzaPuntajesConNombresYOrdena() {
        when(remotos.usuarios()).thenReturn(List.of(
                new UsuarioRemoto(1L, "ana", "Ana"),
                new UsuarioRemoto(2L, "beto", "Beto"),
                new UsuarioRemoto(3L, "caro", "Caro")));
        // El usuario 99 fue eliminado en usuarios-service: su progreso no debe aparecer.
        when(progresos.puntajes()).thenReturn(List.of(puntaje(1L, 10L), puntaje(2L, 130L), puntaje(99L, 500L)));

        List<RankingResponse> r = servicio.ranking();

        assertEquals(List.of("beto", "ana", "caro"), r.stream().map(RankingResponse::nombreUsuario).toList());
        assertEquals(List.of(130, 10, 0), r.stream().map(RankingResponse::puntaje).toList());
    }

    @Test
    void capsulasCompletadasDevuelveLosIds() {
        when(progresos.findByUsuarioId(1L)).thenReturn(List.of(new Progreso(1L, 5L, 15, 0L), new Progreso(1L, 7L, 10, 0L)));

        assertEquals(List.of(5L, 7L), servicio.capsulasCompletadas(1L));
    }

    @Test
    void detalleProgresoYLimpiezaFuncionan() {
        Progreso p = new Progreso(1L, 5L, 15, 1234L);
        p.setPuntosSelfie(100);
        when(progresos.findByUsuarioId(1L)).thenReturn(List.of(p));

        var det = servicio.detalleProgreso(1L);
        assertEquals(1, det.size());
        assertEquals(5L, det.get(0).capsulaId());
        assertEquals(100, det.get(0).puntosSelfie());
        assertEquals(1234L, det.get(0).fechaMillis());

        servicio.eliminarPorUsuario(1L);
        servicio.eliminarPorCapsula(5L);
        verify(progresos).deleteByUsuarioId(1L);
        verify(progresos).deleteByCapsulaId(5L);
    }

    private static PuntajeUsuario puntaje(Long usuarioId, Long puntaje) {
        return new PuntajeUsuario() {
            public Long getUsuarioId() { return usuarioId; }
            public Long getPuntaje() { return puntaje; }
        };
    }
}
