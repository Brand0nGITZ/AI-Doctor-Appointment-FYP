package com.careLink.backend.auth;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class SupabaseGatewayTests {
    private HttpServer server;
    private SupabaseGateway gateway;

    @BeforeEach
    void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        gateway = new SupabaseGateway("http://127.0.0.1:" + server.getAddress().getPort(), "test-service-role");
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void forwardsServiceRoleCredentialAndDecodesJson() {
        var receivedKey = new AtomicReference<String>();
        var receivedToken = new AtomicReference<String>();
        server.createContext("/rest/v1/rpc/profile", exchange -> {
            receivedKey.set(exchange.getRequestHeaders().getFirst("apikey"));
            receivedToken.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = "{\"id\":\"test-user\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        assertEquals(Map.of("id", "test-user"), gateway.request(HttpMethod.GET, "/rest/v1/rpc/profile", null));
        assertEquals("test-service-role", receivedKey.get());
        assertEquals("Bearer test-service-role", receivedToken.get());
    }

    @Test
    void modernSecretKeyIsNotSentAsBearerJwt() {
        gateway = new SupabaseGateway("http://127.0.0.1:" + server.getAddress().getPort(), "sb_secret_test");
        var receivedToken = new AtomicReference<String>();
        server.createContext("/rest/v1/rpc/profile", exchange -> {
            receivedToken.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        assertEquals(Map.of(), gateway.request(HttpMethod.GET, "/rest/v1/rpc/profile", null));
        assertNull(receivedToken.get());
    }

    @Test
    void serializesPatchAndAcceptsEmptyResponse() {
        var receivedBody = new AtomicReference<String>();
        var receivedMethod = new AtomicReference<String>();
        server.createContext("/rest/v1/profiles", exchange -> {
            receivedMethod.set(exchange.getRequestMethod());
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        assertNull(gateway.request(HttpMethod.PATCH, "/rest/v1/profiles", Map.of("full_name", "Saved Name")));
        assertEquals("PATCH", receivedMethod.get());
        assertTrue(receivedBody.get().contains("Saved Name"));
    }

    @Test
    void databaseFailureIsSanitized() {
        server.createContext("/rest/v1/rpc/profile", exchange -> {
            byte[] response = "{\"error\":\"private-provider-detail\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        var error = assertThrows(ResponseStatusException.class, () -> gateway.request(HttpMethod.POST,
                "/rest/v1/rpc/profile", Map.of("p_uid", "test-user")));
        assertEquals(502, error.getStatusCode().value());
        assertFalse(error.getReason().contains("private-provider-detail"));
    }

    @Test
    void repeatedIcGetsAClearMessageWithoutEchoingTheDatabaseError() {
        server.createContext("/rest/v1/rpc/duplicate-ic", exchange -> {
            byte[] body = ("{\"code\":\"23505\",\"message\":\"duplicate key value violates unique constraint "
                    + "patients_ic_number_key\"}").getBytes();
            exchange.sendResponseHeaders(409, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        var error = assertThrows(ResponseStatusException.class,
                () -> gateway.request(HttpMethod.POST, "/rest/v1/rpc/duplicate-ic", Map.of()));

        assertEquals(409, error.getStatusCode().value());
        assertEquals("This IC number is already registered. Try logging in.", error.getReason());
    }

    @Test
    void missingConfigurationFailsClearlyWithoutNetwork() {
        var error = assertThrows(ResponseStatusException.class,
                () -> new SupabaseGateway("", "").request(HttpMethod.GET, "/rest/v1/rpc/profile", null));
        assertEquals(503, error.getStatusCode().value());
    }
}
