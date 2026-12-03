package cl.triskeledu.progreso.controller;

import cl.triskeledu.progreso.dto.Dtos.ProgresoResponse;
import cl.triskeledu.progreso.dto.Dtos.RankingResponse;
import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import cl.triskeledu.progreso.service.Excepciones.ServicioNoDisponible;
import cl.triskeledu.progreso.service.ProgresoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProgresoController.class)
class ProgresoControllerTest {

    @Autowired MockMvc mvc;
    @MockBean ProgresoService servicio;

    @Test
    void completarIgnoraLosPuntosQueMandaLaApp() throws Exception {
        when(servicio.completarCapsula(1L, 5L)).thenReturn(new ProgresoResponse(1L, 5L, true, 15));

        // La app aún manda {"puntos": n}: se acepta pero no se usa.
        mvc.perform(post("/api/usuarios/1/progreso/5").contentType(MediaType.APPLICATION_JSON).content("{\"puntos\":1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nuevo").value(true))
                .andExpect(jsonPath("$.puntajeTotal").value(15));
    }

    @Test
    void selfieDevuelveElPuntajeConElBono() throws Exception {
        when(servicio.registrarSelfie(1L, 5L)).thenReturn(new ProgresoResponse(1L, 5L, true, 115));

        mvc.perform(post("/api/usuarios/1/progreso/5/selfie"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puntajeTotal").value(115));
    }

    @Test
    void rankingDevuelveLaListaConPuntajes() throws Exception {
        when(servicio.ranking()).thenReturn(List.of(new RankingResponse(2L, "beto", "Beto", 130)));

        mvc.perform(get("/api/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreUsuario").value("beto"))
                .andExpect(jsonPath("$[0].puntaje").value(130));
    }

    @Test
    void noEncontradoDevuelve404() throws Exception {
        when(servicio.capsulasCompletadas(9L)).thenThrow(new NoEncontrado("Usuario 9 no existe"));

        mvc.perform(get("/api/usuarios/9/progreso"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.estado").value(404));
    }

    @Test
    void otroServicioCaidoDevuelve503() throws Exception {
        when(servicio.ranking()).thenThrow(new ServicioNoDisponible("usuarios-service no responde"));

        mvc.perform(get("/api/ranking"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensaje").value("usuarios-service no responde"));
    }
}
