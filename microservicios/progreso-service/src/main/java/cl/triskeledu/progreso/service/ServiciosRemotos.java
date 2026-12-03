package cl.triskeledu.progreso.service;

import cl.triskeledu.progreso.dto.Dtos.CapsulaRemota;
import cl.triskeledu.progreso.dto.Dtos.UsuarioRemoto;
import cl.triskeledu.progreso.service.Excepciones.NoEncontrado;
import cl.triskeledu.progreso.service.Excepciones.ServicioNoDisponible;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.function.Supplier;

/**
 * Llamadas a los otros microservicios. "contenido-service" y "usuarios-service" son los nombres con que se
 * registraron en Eureka (ver ClientesConfig): no hay direcciones ni puertos escritos aquí.
 */
@Component
public class ServiciosRemotos {

    private final RestClient contenido;
    private final RestClient usuarios;

    public ServiciosRemotos(RestClient.Builder builder) {
        this.contenido = builder.clone().baseUrl("http://contenido-service/api").build();
        this.usuarios = builder.clone().baseUrl("http://usuarios-service/api").build();
    }

    /** Cuántos puntos vale la cápsula. Lo decide contenido-service, no la app. */
    public int puntosDeCapsula(Long capsulaId) {
        return llamar("contenido-service", "Cápsula " + capsulaId + " no existe",
                () -> contenido.get().uri("/capsulas/{id}", capsulaId).retrieve().body(CapsulaRemota.class)).puntos();
    }

    /** Lanza NoEncontrado si el usuario no existe en usuarios-service. */
    public void verificarUsuario(Long usuarioId) {
        llamar("usuarios-service", "Usuario " + usuarioId + " no existe",
                () -> usuarios.get().uri("/usuarios/{id}", usuarioId).retrieve().toBodilessEntity());
    }

    public List<UsuarioRemoto> usuarios() {
        return llamar("usuarios-service", "No se encontró la lista de usuarios",
                () -> usuarios.get().uri("/usuarios").retrieve().body(new ParameterizedTypeReference<List<UsuarioRemoto>>() {}));
    }

    private static <T> T llamar(String servicio, String siNoExiste, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (HttpClientErrorException.NotFound e) {
            throw new NoEncontrado(siNoExiste);
        } catch (RestClientException | IllegalStateException e) {
            // Apagado, sin instancias en Eureka ("No instances available", IllegalStateException) o respondió con error.
            throw new ServicioNoDisponible(servicio + " no responde");
        }
    }
}
