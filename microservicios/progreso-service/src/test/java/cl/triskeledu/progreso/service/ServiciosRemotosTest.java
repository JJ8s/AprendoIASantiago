package cl.triskeledu.progreso.service;

import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import cl.triskeledu.progreso.service.Excepciones.ServicioNoDisponible;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Cómo se traducen las respuestas de los otros servicios: 404 → NoEncontrado, cualquier otra falla → 503. */
class ServiciosRemotosTest {

    MockRestServiceServer servidor;
    ServiciosRemotos remotos;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        remotos = new ServiciosRemotos(builder);
    }

    @Test
    void leeLosPuntosDeLaCapsulaDesdeContenido() {
        servidor.expect(requestTo("http://contenido-service/api/capsulas/5"))
                .andRespond(withSuccess("{\"id\":5,\"titulo\":\"IA\",\"codigoQr\":\"AIJS-005\",\"puntos\":15}", MediaType.APPLICATION_JSON));

        assertEquals(15, remotos.puntosDeCapsula(5L));
    }

    @Test
    void capsulaInexistenteEsNoEncontrado() {
        servidor.expect(requestTo("http://contenido-service/api/capsulas/9")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(NoEncontrado.class, () -> remotos.puntosDeCapsula(9L));
    }

    @Test
    void unErrorDeUsuariosEsServicioNoDisponible() {
        servidor.expect(requestTo("http://usuarios-service/api/usuarios")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(ServicioNoDisponible.class, () -> remotos.usuarios());
    }

    @Test
    void usuarioExistenteNoLanzaNada() {
        servidor.expect(requestTo("http://usuarios-service/api/usuarios/1")).andRespond(withSuccess());

        assertDoesNotThrow(() -> remotos.verificarUsuario(1L));
        servidor.verify();
    }
}
