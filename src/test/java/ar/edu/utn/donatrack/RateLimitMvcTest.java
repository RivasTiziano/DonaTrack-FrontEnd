package ar.edu.utn.donatrack;

import ar.edu.utn.donatrack.services.AutenticacionApiService;
import ar.edu.utn.donatrack.services.internal.ApiErrorMessages;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Respuestas 429 del rate limiting del backend (E6, req. 4): el usuario ve cuánto esperar, no un error genérico. */
@SpringBootTest
@AutoConfigureMockMvc
class RateLimitMvcTest {
    /** Hace de donaciones-service con el balde "publico" agotado: todo responde 429 con Retry-After. */
    private static final HttpServer donaciones = iniciarDonacionesSinCupo();

    @Autowired MockMvc mvc;
    @Autowired ApiErrorMessages errors;
    @MockBean AutenticacionApiService auth;

    @DynamicPropertySource
    static void apis(DynamicPropertyRegistry registry) {
        registry.add("apis.donaciones.url", () -> "http://127.0.0.1:" + donaciones.getAddress().getPort());
    }

    @AfterAll static void detener() { donaciones.stop(0); }

    static HttpClientErrorException demasiadas(String retryAfter, String body) {
        var headers = new HttpHeaders();
        if (retryAfter != null) headers.set(HttpHeaders.RETRY_AFTER, retryAfter);
        return HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", headers,
                body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    @Test void elLoginBloqueadoMuestraCuantoEsperar() throws Exception {
        when(auth.login(anyString(), anyString())).thenThrow(demasiadas("42",
                "{\"status\":429,\"politica\":\"login-email\",\"reintentarEnSegundos\":42}"));

        mvc.perform(post("/login").param("email", "ana@example.com").param("password", "incorrecta"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(content().string(containsString("Esperá 42 segundos")));
    }

    @Test void laLandingSinCupoMuestraLaPaginaDe429() throws Exception {
        // Camino real: donaciones-service responde 429 → PublicoService no lo oculta → error/429
        mvc.perform(get("/"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "12"))
                .andExpect(view().name("error/429"))
                .andExpect(content().string(containsString("Esperá 12 segundos")));
    }

    @Test void sinRetryAfterUsaElBodyYSinNingunoUnMinuto() {
        assertThat(errors.segundosParaReintentar(demasiadas(null, "{\"reintentarEnSegundos\":7}"))).isEqualTo(7);
        assertThat(errors.segundosParaReintentar(demasiadas(null, "no es json"))).isEqualTo(60);
        assertThat(errors.describe(demasiadas("1", "{}"))).contains("Esperá 1 segundo ");
    }

    private static HttpServer iniciarDonacionesSinCupo() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                byte[] body = "{\"status\":429,\"politica\":\"publico\",\"reintentarEnSegundos\":12}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/problem+json");
                exchange.getResponseHeaders().add("Retry-After", "12");
                exchange.sendResponseHeaders(429, body.length);
                try (var out = exchange.getResponseBody()) { out.write(body); }
            });
            server.start();
            return server;
        } catch (IOException ex) { throw new IllegalStateException(ex); }
    }
}
