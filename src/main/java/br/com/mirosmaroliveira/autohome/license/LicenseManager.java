package br.com.mirosmaroliveira.autohome.license;

import br.com.mirosmaroliveira.autohome.AutoHomeConfig;
import net.minecraft.client.MinecraftClient;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

/**
 * Gerenciador de estado da licença no ciclo de vida do mod.
 *
 * Responsabilidades:
 * - Disparar validação inicial ao entrar num servidor.
 * - Agendar heartbeats a cada 5 minutos.
 * - Manter estado thread-safe acessível pelo game loop.
 * - Detectar revogações em tempo real via resposta do heartbeat.
 * - Nunca expor a licenseKey fora desta classe.
 */
public final class LicenseManager {

    private static final Logger LOG = Logger.getLogger("AutoHome/License");
    private static final long HEARTBEAT_INTERVAL_MINUTES = 5;
    private static final String CLIENT_VERSION = "1.0.0";

    // ── Estado global (thread-safe) ──────────────────────────────────────────
    private static final AtomicBoolean valid = new AtomicBoolean(false);
    private static final AtomicReference<LicenseStatus> currentStatus =
            new AtomicReference<>(LicenseStatus.UNKNOWN);
    private static final AtomicReference<String> currentMessage =
            new AtomicReference<>("");
    /**
     * Data de expiração em UTC (ISO-8601), ou null se sem prazo/desconhecida.
     * Usada pelo HUD para exibir o tempo restante.
     */
    private static final AtomicReference<String> expiresAt =
            new AtomicReference<>(null);

    // ── Scheduler de heartbeats ──────────────────────────────────────────────
    private static final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "AutoHome-Heartbeat");
                t.setDaemon(true);
                return t;
            });
    private static ScheduledFuture<?> heartbeatTask;

    // ── Client HTTP ──────────────────────────────────────────────────────────
    private static LicenseClient httpClient;

    // ────────────────────────────────────────────────────────────────────────

    private LicenseManager() {}

    /** Chamado ao entrar num servidor Minecraft. */
    public static void onServerJoin(MinecraftClient mc, AutoHomeConfig config) {
        cancelHeartbeat();

        if (config.licenseKey == null || config.licenseKey.isBlank()) {
            setStatus(LicenseStatus.INVALID,
                    "⚠ Nenhuma licença configurada. Use /autohome license set <chave>",
                    null);
            notifyPlayer(mc);
            return;
        }

        // Reconstrói o cliente HTTP com as configs atuais
        httpClient = new LicenseClient(config.apiUrl, config.clientSecret);

        String uuid = getPlayerUuid(mc);
        if (uuid == null) {
            setStatus(LicenseStatus.UNKNOWN, "⚠ UUID do jogador não disponível.", null);
            return;
        }

        // Validação inicial assíncrona
        httpClient.validate(config.licenseKey, uuid, CLIENT_VERSION)
                .thenAccept(result -> {
                    setStatus(result.status(), buildMessage(result.status(), result.expiresAt()), result.expiresAt());
                    notifyPlayer(mc);

                    if (result.status().isOperational()) {
                        scheduleHeartbeat(config.licenseKey, uuid);
                    }
                });
    }

    /** Chamado ao desconectar de um servidor. */
    public static void onServerLeave() {
        cancelHeartbeat();
        setStatus(LicenseStatus.UNKNOWN, "", null);
    }

    // ── Getters para uso no game loop (thread main) ──────────────────────────

    public static boolean isValid() {
        return valid.get();
    }

    public static LicenseStatus getStatus() {
        return currentStatus.get();
    }

    public static String getMessage() {
        return currentMessage.get();
    }

    public static String getExpiresAt() {
        return expiresAt.get();
    }

    /**
     * Formata o tempo restante da licença como "Xm Xd Xh Xmin" para o HUD.
     * Retorna "Sem prazo" se não houver data de expiração.
     */
    public static String formatTimeRemaining() {
        String exp = expiresAt.get();
        if (exp == null || exp.isBlank()) return "Sem prazo";

        try {
            LocalDateTime expTime = LocalDateTime.parse(exp.replace("Z", "")).atOffset(ZoneOffset.UTC)
                    .toLocalDateTime();
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            if (expTime.isBefore(now)) return "Expirada";

            long totalMinutes = ChronoUnit.MINUTES.between(now, expTime);
            long months = totalMinutes / (30L * 24L * 60L);
            long days = (totalMinutes % (30L * 24L * 60L)) / (24L * 60L);
            long hours = (totalMinutes % (24L * 60L)) / 60L;
            long minutes = totalMinutes % 60L;

            return months + "m " + days + "d " + hours + "h " + minutes + "min";
        } catch (DateTimeParseException e) {
            return "?";
        }
    }

    // ── Internos ─────────────────────────────────────────────────────────────

    private static void scheduleHeartbeat(String licenseKey, String uuid) {
        heartbeatTask = scheduler.scheduleAtFixedRate(() -> {
            if (httpClient == null) return;
            httpClient.heartbeat(licenseKey, uuid).thenAccept(status -> {
                if (status != currentStatus.get()) {
                    // Status mudou (ex: licença revogada) — atualiza e notifica
                    setStatus(status, buildMessage(status, null), null);
                    // Notifica o jogador na próxima oportunidade de tick
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc != null) {
                        mc.execute(() -> notifyPlayer(mc));
                    }
                    if (!status.isOperational()) {
                        cancelHeartbeat();
                    }
                }
            });
        }, HEARTBEAT_INTERVAL_MINUTES, HEARTBEAT_INTERVAL_MINUTES, TimeUnit.MINUTES);
    }

    private static void cancelHeartbeat() {
        if (heartbeatTask != null && !heartbeatTask.isDone()) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
    }

    private static void setStatus(LicenseStatus status, String message, String expires) {
        valid.set(status.isOperational());
        currentStatus.set(status);
        currentMessage.set(message != null ? message : "");
        expiresAt.set(expires);
    }

    private static void notifyPlayer(MinecraftClient mc) {
        if (mc == null) return;
        String msg = currentMessage.get();
        if (msg == null || msg.isBlank()) return;
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.sendMessage(
                        net.minecraft.text.Text.literal("[AutoHome] " + msg), false);
            }
        });
    }

    private static String buildMessage(LicenseStatus status, String expiresAtVal) {
        return switch (status) {
            case ACTIVE -> "✅ Licença válida. Mod ativo.";
            case EXPIRED -> "⛔ Sua licença expirou. Renove para continuar usando.";
            case REVOKED -> "⛔ Sua licença foi revogada. Entre em contato com o suporte.";
            case SUSPENDED -> "⛔ Sua licença está suspensa temporariamente.";
            case ACCOUNT_MISMATCH -> "⛔ Esta licença pertence a outra conta Minecraft.";
            case INVALID -> "⛔ Licença inválida. Verifique a chave com /autohome license set <chave>.";
            case PENDING -> "⚠ Licença pendente de ativação.";
            default -> "⚠ Não foi possível verificar a licença. Funcionalidades desativadas.";
        };
    }

    private static String getPlayerUuid(MinecraftClient mc) {
        if (mc == null || mc.player == null) return null;
        return mc.player.getUuidAsString();
    }
}
