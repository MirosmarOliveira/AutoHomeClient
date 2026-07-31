package br.com.mirosmaroliveira.autohome.license;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Cliente HTTP assíncrono para a AutoHomeLicenseAPI.
 *
 * Design de segurança:
 * - Nunca loga a licenseKey nem o clientSecret.
 * - Todas as chamadas são não-bloqueantes (thread virtual daemon).
 * - Timeout de 10 s para não travar o game loop.
 * - Respostas minimalistas: o mod só precisa de {status, expiresAt}.
 */
public final class LicenseClient {

    private static final Logger LOG = Logger.getLogger("AutoHome/License");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    /** Executor de threads virtuais — não bloqueia a thread do Minecraft. */
    private static final Executor EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

    private final HttpClient http;
    private final String baseUrl;
    private final String clientSecret;

    public LicenseClient(String baseUrl, String clientSecret) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.clientSecret = clientSecret;
        this.http = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .executor(EXECUTOR)
                .build();
    }

    // ── Validate ─────────────────────────────────────────────────────────────

    /**
     * Valida a licença contra a API.
     * @return ValidateResult com status e expiresAt (ou null se sem prazo).
     */
    public CompletableFuture<ValidateResult> validate(
            String licenseKey, String minecraftUuid, String clientVersion) {

        String body = String.format(
                "{\"licenseKey\":\"%s\",\"minecraftUuid\":\"%s\",\"clientVersion\":\"%s\"}",
                escape(licenseKey), escape(minecraftUuid), escape(clientVersion));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/licenses/validate"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("X-AH-Token", clientSecret)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        LOG.warning("[AutoHome] Validate respondeu HTTP " + response.statusCode());
                        return new ValidateResult(LicenseStatus.UNKNOWN, null);
                    }
                    return parseValidateResponse(response.body());
                })
                .exceptionally(ex -> {
                    LOG.warning("[AutoHome] Falha ao contactar a API: " + ex.getMessage());
                    return new ValidateResult(LicenseStatus.UNKNOWN, null);
                });
    }

    // ── Heartbeat ────────────────────────────────────────────────────────────

    /**
     * Envia heartbeat periódico. Retorna o status atual da licença
     * para que o mod detecte revogações em tempo real.
     */
    public CompletableFuture<LicenseStatus> heartbeat(String licenseKey, String minecraftUuid) {
        String body = String.format(
                "{\"licenseKey\":\"%s\",\"minecraftUuid\":\"%s\"}",
                escape(licenseKey), escape(minecraftUuid));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/licenses/heartbeat"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("X-AH-Token", clientSecret)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        return LicenseStatus.UNKNOWN;
                    }
                    return parseStatus(response.body());
                })
                .exceptionally(ex -> {
                    LOG.warning("[AutoHome] Heartbeat falhou: " + ex.getMessage());
                    return LicenseStatus.UNKNOWN;
                });
    }

    // ── Parsing minimalista (sem dependência de GSON para não conflitar) ──────

    private ValidateResult parseValidateResponse(String json) {
        LicenseStatus status = parseStatus(json);
        String expiresAt = extractString(json, "expiresAt");
        return new ValidateResult(status, expiresAt);
    }

    private LicenseStatus parseStatus(String json) {
        String raw = extractString(json, "status");
        if (raw == null) return LicenseStatus.UNKNOWN;
        try {
            return LicenseStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return LicenseStatus.UNKNOWN;
        }
    }

    /** Extrai o valor de uma chave string do JSON manualmente (evita dependência). */
    private static String extractString(String json, String key) {
        String search = "\"" + key + "\":";
        int idx = json.indexOf(search);
        if (idx < 0) return null;
        int start = json.indexOf('"', idx + search.length());
        if (start < 0) {
            // Pode ser null literal
            String rest = json.substring(idx + search.length()).trim();
            if (rest.startsWith("null")) return null;
            return null;
        }
        int end = json.indexOf('"', start + 1);
        if (end < 0) return null;
        return json.substring(start + 1, end);
    }

    /** Escapa caracteres especiais para não quebrar o JSON construído manualmente. */
    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // ── Result record ────────────────────────────────────────────────────────

    public record ValidateResult(LicenseStatus status, String expiresAt) {}
}
