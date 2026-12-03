package cl.triskeledu.usuarios;

import cl.triskeledu.usuarios.dto.Dtos.RegistroRequest;
import cl.triskeledu.usuarios.repository.UsuarioRepository;
import cl.triskeledu.usuarios.service.UsuarioService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/** Cuentas sintéticas del caso (solo datos ficticios). Se crean una vez, si la base está vacía. */
@Configuration
public class DatosIniciales {

    @Bean
    CommandLineRunner sembrar(UsuarioRepository repo, UsuarioService servicio, JdbcTemplate jdbc) {
        return args -> {
            limpiarEsquemaAntiguo(jdbc);
            if (repo.count() > 0) return;
            servicio.registrar(new RegistroRequest("Administrador", "Admin", "123"));
            servicio.registrar(new RegistroRequest("Creador de contenido", "GenCont", "123"));
            servicio.registrar(new RegistroRequest("Usuario Demo", "demo", "demo1234"));
        };
    }

    /**
     * El progreso y los puntajes se mudaron a progreso-service. En una base creada antes, "ddl-auto: update" no borra
     * la columna puntaje (NOT NULL, sin valor por defecto) y registrar un usuario nuevo fallaría. En una base nueva
     * no hay nada que borrar y el error se ignora.
     */
    // ponytail: limpieza de una sola vez; se puede quitar cuando todas las bases (H2 y MySQL) se hayan recreado.
    private static void limpiarEsquemaAntiguo(JdbcTemplate jdbc) {
        for (String sql : List.of("ALTER TABLE usuarios DROP COLUMN puntaje", "DROP TABLE IF EXISTS progreso")) {
            try {
                jdbc.execute(sql);
            } catch (DataAccessException yaNoExiste) {
                // base nueva: la columna nunca existió
            }
        }
    }
}
