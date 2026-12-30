package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LocalApiClientTest {
    private static final String SCHEMA =
        "{\"tables\":[{\"name\":\"orders\",\"columns\":[\"id\",\"total\"]}]}";

    @Test
    void postsOnlyGoalAndSchemaAndReturnsDraft() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = localServer(requestBody, """
            {"status":"draft","sql":"SELECT id FROM orders LIMIT 5;",
             "explanation":"A draft.","assumptions":[]}
            """);
        try {
            GenerationResult result = new LocalApiClient().generate(
                endpoint(server),
                "Show five order ids",
                "Newest first",
                SCHEMA
            );

            JsonObject request = JsonParser.parseString(requestBody.get()).getAsJsonObject();
            assertEquals(Set.of("goal", "schema"), request.keySet());
            assertEquals(
                "Show five order ids\n\nAdditional context:\nNewest first",
                request.get("goal").getAsString()
            );
            assertEquals(
                JsonParser.parseString(SCHEMA),
                request.get("schema")
            );
            assertEquals("draft", result.getStatus());
            assertEquals("SELECT id FROM orders LIMIT 5;", result.getSql());
            assertNull(result.getClarification());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void returnsClarificationWithoutSql() throws Exception {
        HttpServer server = localServer(
            new AtomicReference<>(),
            "{\"status\":\"clarification\",\"sql\":null,"
                + "\"clarification\":\"Provide the people table.\"}"
        );
        try {
            GenerationResult result = new LocalApiClient().generate(
                endpoint(server),
                "Show people",
                "",
                SCHEMA
            );

            assertEquals("clarification", result.getStatus());
            assertNull(result.getSql());
            assertEquals("Provide the people table.", result.getClarification());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsNonLoopbackBackendBeforeSendingRequest() {
        LocalApiClient client = new LocalApiClient();
        assertThrows(
            IllegalArgumentException.class,
            () -> client.generate(
                "https://example.com/api/generate",
                "Show order ids",
                "",
                SCHEMA
            )
        );
    }

    private static HttpServer localServer(
        AtomicReference<String> requestBody,
        String responseBody
    ) throws IOException {
        HttpServer server = HttpServer.create(
            new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0),
            0
        );
        server.createContext("/api/generate", exchange -> {
            requestBody.set(new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
            ));
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return server;
    }

    private static String endpoint(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/generate";
    }
}
