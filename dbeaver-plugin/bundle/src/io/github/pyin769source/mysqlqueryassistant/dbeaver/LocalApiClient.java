package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParseException;
import com.google.gson.Gson;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LocalApiClient {
    public static final String DEFAULT_ENDPOINT = "http://127.0.0.1:8000/api/generate";
    private static final Gson GSON = new Gson();
    private static final int MAX_GOAL_LENGTH = 4000;
    private final HttpClient httpClient;

    public LocalApiClient() {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    public GenerationResult generate(
        String endpoint,
        String goal,
        String context,
        String schemaJson
    ) throws IOException, InterruptedException {
        URI uri = validateEndpoint(endpoint);
        if (goal == null || goal.isBlank()) {
            throw new IllegalArgumentException("Enter a natural-language goal.");
        }

        String combinedGoal = goal.trim();
        if (context != null && !context.isBlank()) {
            combinedGoal += "\n\nAdditional context:\n" + context.trim();
        }
        if (combinedGoal.length() > MAX_GOAL_LENGTH) {
            throw new IllegalArgumentException(
                "Goal and context must be no more than 4000 characters."
            );
        }

        JsonElement schema;
        try {
            schema = JsonParser.parseString(schemaJson);
        } catch (JsonParseException | IllegalStateException error) {
            throw new IllegalArgumentException("Schema must be valid JSON.", error);
        }
        if (schema == null || !schema.isJsonObject()) {
            throw new IllegalArgumentException("Schema must be a JSON object.");
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("goal", combinedGoal);
        payload.add("schema", schema);
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(50))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
            .build();
        HttpResponse<String> response = httpClient.send(
            request,
            HttpResponse.BodyHandlers.ofString()
        );

        JsonObject body;
        try {
            JsonElement parsed = JsonParser.parseString(response.body());
            if (!parsed.isJsonObject()) {
                throw new JsonParseException("Expected a JSON object.");
            }
            body = parsed.getAsJsonObject();
        } catch (JsonParseException | IllegalStateException error) {
            throw new IOException("The local backend returned invalid JSON.", error);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String message = stringField(body, "error");
            if (message == null || message.isBlank()) {
                message = "Request failed.";
            }
            throw new IOException(
                "Local backend returned HTTP " + response.statusCode() + ": " + message
            );
        }

        String status = stringField(body, "status");
        if ("clarification".equals(status)) {
            String clarification = stringField(body, "clarification");
            if (clarification == null || clarification.isBlank()) {
                throw new IOException("The backend returned an incomplete clarification.");
            }
            return new GenerationResult(
                status,
                null,
                "",
                List.of(),
                clarification
            );
        }
        if (!"draft".equals(status)) {
            throw new IOException("The backend returned an unsupported response.");
        }

        String sql = stringField(body, "sql");
        String explanation = stringField(body, "explanation");
        if (sql == null || sql.isBlank() || explanation == null) {
            throw new IOException("The backend returned an incomplete SQL draft.");
        }
        List<String> assumptions = parseAssumptions(body);
        return new GenerationResult(status, sql, explanation, assumptions, null);
    }

    static URI validateEndpoint(String endpoint) {
        URI uri;
        try {
            uri = URI.create(endpoint == null ? "" : endpoint.trim());
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Enter a valid local API URL.", error);
        }
        String host = uri.getHost();
        if (host != null && host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        String normalizedHost = host == null ? "" : host.toLowerCase(Locale.ROOT);
        boolean loopbackHost = normalizedHost.equals("127.0.0.1")
            || normalizedHost.equals("localhost")
            || normalizedHost.equals("::1");
        if (!"http".equalsIgnoreCase(uri.getScheme())
            || !loopbackHost
            || !"/api/generate".equals(uri.getRawPath())
            || uri.getUserInfo() != null
            || uri.getQuery() != null
            || uri.getFragment() != null) {
            throw new IllegalArgumentException(
                "Use a local HTTP endpoint ending in /api/generate."
            );
        }
        return uri;
    }

    private static String stringField(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        return primitive.isString() ? primitive.getAsString() : null;
    }

    private static List<String> parseAssumptions(JsonObject body) throws IOException {
        JsonElement assumptions = body.get("assumptions");
        if (assumptions == null || !assumptions.isJsonArray()) {
            throw new IOException("The backend returned invalid assumptions.");
        }
        List<String> values = new ArrayList<>();
        JsonArray array = assumptions.getAsJsonArray();
        for (JsonElement value : array) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                throw new IOException("The backend returned invalid assumptions.");
            }
            values.add(value.getAsString());
        }
        return values;
    }
}
