package com.aanon.identity;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

final class AanonApiClient {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    static String base;
    static String key = "";

    private AanonApiClient() {}

    static String action(String action, String actor, String player, String discord) {
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        body.addProperty("actor", actor);
        body.addProperty("player", player);
        body.addProperty("discord", discord);
        body.addProperty("boot", BOOT);
        try {
            return switch (post("/v1/identity", body).get("status").getAsString()) {
                case "CONNECTED" -> "Servidor autenticado. API disponible.";
                case "APPROVED" -> "Solicitud aprobada para un ingreso en este servidor.";
                case "PENDING" -> "Vínculo pendiente de comprobar ambas cuentas. Sin acceso.";
                case "CONFLICT" -> "Vínculo ocupado o sin solicitud pendiente única y válida.";
                default -> "Operación rechazada.";
            };
        } catch (Exception ignored) {
            return "No se pudo confirmar la operación. Revisa la configuración y el servicio.";
        }
    }

    private static final String BOOT = java.util.UUID.randomUUID().toString();

    private static JsonObject post(String path, JsonObject body) throws Exception {
        String baseUrl = base.trim().replaceAll("/+$", "");
        String pluginKey = key.trim();

        if (!baseUrl.startsWith("https://") || pluginKey.isEmpty()) {
            throw new IllegalStateException("Falta configurar apiBaseUrl o pluginKey.");
        }

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        if (!REGISTERED.get()) {
            JsonObject registration = new JsonObject();
            registration.addProperty("pluginKey", pluginKey);


            HttpRequest registerRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/v1/servers/register"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(registration.toString()))
                    .build();

            HttpResponse<String> registerResponse =
                    client.send(registerRequest, HttpResponse.BodyHandlers.ofString());

            if (registerResponse.statusCode() != 200) {
                throw new IllegalStateException("Aanon rechazó el registro del servidor (HTTP "
                        + registerResponse.statusCode() + "). Comprueba la plugin key.");
            }
            REGISTERED.set(true);
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("X-Plugin-Key", pluginKey)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<String> response =
                client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IllegalStateException("Aanon no pudo verificar el acceso (HTTP "
                    + response.statusCode() + ").");
        }

        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    static AccessResult verify(String minecraftName, String ip, java.util.UUID onlineProfile) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("minecraftName", minecraftName);
        body.addProperty("ip", ip);
        if (onlineProfile != null) body.addProperty("onlineProfile", onlineProfile.toString());
        JsonObject json = post("/v1/access/check", body);
        String status = json.has("status") ? json.get("status").getAsString() : "UNKNOWN";
        long requestId = json.has("pendingRequestId")
                ? json.get("pendingRequestId").getAsLong() : -1L;

        String code = json.has("code") ? json.get("code").getAsString() : "";
        if (!code.matches("[0-9a-f]{16}") || onlineProfile == null) code = "";
        return new AccessResult(status, requestId, code);
    }

    record AccessResult(String status, long requestId, String code) {
        String prompt() {
            return code.isEmpty() ? "No se pudo confirmar tu identidad."
                : "Solo si solicitaste el vínculo, introduce " + code
                    + " en /vincular de Discord en esta comunidad. No compartas el código.";
        }
    }
}
