package cl.triskeledu.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;

/**
 * Si un servicio se apagó pero Eureka todavía no lo saca del registro (unos segundos), la conexión es
 * rechazada y el gateway respondería 500. Se responde 503 para que la app lo trate como "sin conexión"
 * (guarda en el teléfono y avisa), igual que si llamara directo al servicio apagado.
 */
@Component
public class ServicioCaidoFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange).onErrorMap(ConnectException.class,
                e -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible", e));
    }

    /** Primero en la cadena: así envuelve al filtro que hace la llamada real y ve su error. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
