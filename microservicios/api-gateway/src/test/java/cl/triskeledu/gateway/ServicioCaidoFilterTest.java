package cl.triskeledu.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.ConnectException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ServicioCaidoFilterTest {

    private final ServicioCaidoFilter filtro = new ServicioCaidoFilter();
    private final MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/ranking"));

    @Test
    void conexionRechazadaSeResponde503() {
        GatewayFilterChain servicioApagado = ex -> Mono.error(new ConnectException("Connection refused"));

        StepVerifier.create(filtro.filter(exchange, servicioApagado))
                .expectErrorSatisfies(e -> {
                    assertInstanceOf(ResponseStatusException.class, e);
                    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ((ResponseStatusException) e).getStatusCode());
                })
                .verify();
    }

    @Test
    void otrosErroresNoSeTocan() {
        GatewayFilterChain falla = ex -> Mono.error(new IllegalStateException("otro error"));

        StepVerifier.create(filtro.filter(exchange, falla))
                .expectError(IllegalStateException.class)
                .verify();
    }
}
