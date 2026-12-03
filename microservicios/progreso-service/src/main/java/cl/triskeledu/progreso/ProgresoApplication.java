package cl.triskeledu.progreso;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Progreso, puntajes y ranking. Los puntos de cada cápsula los pide a contenido-service y los nombres a usuarios-service. */
@SpringBootApplication
public class ProgresoApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProgresoApplication.class, args);
    }
}
