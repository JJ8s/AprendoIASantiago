package cl.triskeledu.progreso;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class ClientesConfig {

    /**
     * @LoadBalanced: en una URL como http://contenido-service/api, "contenido-service" no es un host sino el nombre
     * con el que el servicio se registró en Eureka; el balanceador lo cambia por la IP y puerto de una instancia viva.
     */
    @Bean
    @LoadBalanced
    RestClient.Builder restClientBuilder() {
        // Tiempos cortos: si otro servicio no contesta, se responde 503 en segundos (la app espera como máximo 6 s).
        return RestClient.builder().requestFactory(ClientHttpRequestFactories.get(ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofSeconds(2))
                .withReadTimeout(Duration.ofSeconds(3))));
    }
}
