package br.com.mirosmaroliveira.autohome;

import br.com.mirosmaroliveira.autohome.license.LicenseManager;
import br.com.mirosmaroliveira.autohome.license.LicenseStatus;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class AutoHomeClient implements ClientModInitializer {
    public static final String MOD_ID = "autohome";
    private static final String WEBSITE = "https://mirosmaroliveira.github.io/me/";

    private static AutoHomeConfig config;
    private static KeyBinding toggleKey;
    private static KeyBinding toggleHudKey;
    private static KeyBinding toggleReconnectKey;

    private static double lastX;
    private static double lastY;
    private static double lastZ;
    private static boolean haveLastPosition;
    private static int cooldownTicks;
    private static long lastRestartMsgTime = 0;
    private static final double DEFAULT_LOBBY_X = -41.0;
    private static final double DEFAULT_LOBBY_Y = 48.0;
    private static final double DEFAULT_LOBBY_Z = 0.0;
    private static final double DEFAULT_LOBBY_TOLERANCE = 4.0;

    @Override
    public void onInitializeClient() {
        config = AutoHomeConfig.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autohome.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F6,
                KeyBinding.Category.MISC
        ));

        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autohome.togglehud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                KeyBinding.Category.MISC
        ));

        toggleReconnectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autohome.togglereconnect",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F7,
                KeyBinding.Category.MISC
        ));

        registerServerEvents();
        registerCommands();
        registerTick();
        registerHud();

        System.out.println("[AutoHome] carregado. Autor: Mirosmar Oliveira");
    }

    // ── Eventos de conexão — dispara validação de licença ────────────────────

    private static void registerServerEvents() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            // Ao entrar num servidor, valida a licença contra a API
            LicenseManager.onServerJoin(client, config);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            // Cancela heartbeats e limpa estado
            LicenseManager.onServerLeave();
            haveLastPosition = false;
            cooldownTicks = 0;
        });
    }

    // ── Comandos ─────────────────────────────────────────────────────────────

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(
                    ClientCommandManager.literal("autohome")
                            .executes(context -> {
                                sendMessage("Use /autohome status, /autohome distance <blocos>, /autohome license, ou /autohome hud <opcao>");
                                return 1;
                            })
                            .then(ClientCommandManager.literal("status")
                                    .executes(context -> {
                                        toggle();
                                        return 1;
                                    }))
                            .then(ClientCommandManager.literal("home")
                                    .then(ClientCommandManager.argument("home", StringArgumentType.word())
                                            .executes(context -> {
                                                String home = StringArgumentType.getString(context, "home").trim();

                                                if (home.isBlank()) {
                                                    home = "casa";
                                                }

                                                config.homeName = home;
                                                config.save();

                                                sendMessage("Home definida para: /home " + config.homeName);
                                                return 1;
                                            })))
                            .then(ClientCommandManager.literal("distance")
                                    .then(ClientCommandManager.argument(
                                                    "blocks",
                                                    DoubleArgumentType.doubleArg(1.0, 10000.0)
                                            )
                                            .executes(context -> {
                                                double distance = DoubleArgumentType.getDouble(context, "blocks");
                                                config.teleportDistance = distance;
                                                config.save();

                                                sendMessage(String.format(
                                                        Locale.US,
                                                        "Limite de teleporte definido para %.1f blocos.",
                                                        distance
                                                ));
                                                return 1;
                                            })))
                            .then(ClientCommandManager.literal("reconnect")
                                    .executes(context -> {
                                        toggleReconnect();
                                        return 1;
                                    })
                                    .then(ClientCommandManager.argument("command", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                String command = StringArgumentType.getString(context, "command").trim();
                                                if (command.isBlank()) {
                                                    command = "/server sharkcraft";
                                                }
                                                config.reconnectCommand = command;
                                                config.save();
                                                sendMessage("Comando de retorno configurado para: " + command);
                                                return 1;
                                            })))
                            .then(ClientCommandManager.literal("lobby")
                                    .executes(context -> {
                                        sendMessage(String.format(Locale.US,
                                                "Coordenadas atuais do lobby: %.1f, %.1f, %.1f (tolerância %.1f).",
                                                getLobbyX(), getLobbyY(), getLobbyZ(), getLobbyTolerance()));
                                        return 1;
                                    })
                                    .then(ClientCommandManager.literal("set")
                                            .then(ClientCommandManager.argument("x", DoubleArgumentType.doubleArg())
                                                    .then(ClientCommandManager.argument("y", DoubleArgumentType.doubleArg())
                                                            .then(ClientCommandManager.argument("z", DoubleArgumentType.doubleArg())
                                                                    .executes(context -> {
                                                                        double x = DoubleArgumentType.getDouble(context, "x");
                                                                        double y = DoubleArgumentType.getDouble(context, "y");
                                                                        double z = DoubleArgumentType.getDouble(context, "z");
                                                                        config.lobbyX = x;
                                                                        config.lobbyY = y;
                                                                        config.lobbyZ = z;
                                                                        config.save();
                                                                        sendMessage(String.format(Locale.US,
                                                                                "Coordenadas do lobby ajustadas para %.1f, %.1f, %.1f.",
                                                                                x, y, z));
                                                                        return 1;
                                                                    })))))
                                    .then(ClientCommandManager.literal("tolerance")
                                            .then(ClientCommandManager.argument("radius", DoubleArgumentType.doubleArg(1.0, 100.0))
                                                    .executes(context -> {
                                                        double radius = DoubleArgumentType.getDouble(context, "radius");
                                                        config.lobbyTolerance = radius;
                                                        config.save();
                                                        sendMessage(String.format(Locale.US,
                                                                "Tolerância do lobby ajustada para %.1f blocos.", radius));
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("reset")
                                            .executes(context -> {
                                                config.lobbyX = DEFAULT_LOBBY_X;
                                                config.lobbyY = DEFAULT_LOBBY_Y;
                                                config.lobbyZ = DEFAULT_LOBBY_Z;
                                                config.lobbyTolerance = DEFAULT_LOBBY_TOLERANCE;
                                                config.save();
                                                sendMessage("Coordenadas do lobby restauradas para o padrão.");
                                                return 1;
                                            })))
                            // ── Comandos de Licença ──────────────────────────────────
                            .then(ClientCommandManager.literal("license")
                                    .executes(context -> {
                                        String statusStr = LicenseManager.getStatus().name();
                                        String timeLeft = LicenseManager.formatTimeRemaining();
                                        String keyPreview = config.licenseKey.isBlank()
                                                ? "nenhuma"
                                                : config.licenseKey.substring(0, Math.min(8, config.licenseKey.length())) + "****";
                                        sendMessage("Licença: " + keyPreview + " | Status: " + statusStr + " | Restante: " + timeLeft);
                                        return 1;
                                    })
                                    .then(ClientCommandManager.literal("set")
                                            .then(ClientCommandManager.argument("key", StringArgumentType.greedyString())
                                                    .executes(context -> {
                                                        String key = StringArgumentType.getString(context, "key").trim();
                                                        if (key.isBlank()) {
                                                            sendMessage("Uso: /autohome license set <chave>");
                                                            return 1;
                                                        }
                                                        config.licenseKey = key;
                                                        config.save();
                                                        // Mostra apenas os primeiros 8 chars
                                                        String preview = key.substring(0, Math.min(8, key.length())) + "****";
                                                        sendMessage("✅ Licença configurada: " + preview + ". Reconecte para validar.");
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("status")
                                            .executes(context -> {
                                                String statusStr = LicenseManager.getStatus().name();
                                                String timeLeft = LicenseManager.formatTimeRemaining();
                                                sendMessage("Status: " + statusStr + " | Tempo restante: " + timeLeft);
                                                return 1;
                                            })))
                            // ── Comando de URL da API ────────────────────────────────
                            .then(ClientCommandManager.literal("api")
                                    .executes(context -> {
                                        sendMessage("API URL atual: " + config.apiUrl);
                                        return 1;
                                    })
                                    .then(ClientCommandManager.argument("url", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                String url = StringArgumentType.getString(context, "url").trim();
                                                if (url.isBlank()) {
                                                    sendMessage("API URL atual: " + config.apiUrl);
                                                    return 1;
                                                }
                                                config.apiUrl = url;
                                                config.save();
                                                sendMessage("API URL configurada para: " + url);
                                                return 1;
                                            })))
                            .then(ClientCommandManager.literal("hud")
                                    .then(ClientCommandManager.literal("toggle")
                                            .executes(context -> {
                                                toggleHudVisibility();
                                                return 1;
                                            }))
                                    .then(ClientCommandManager.literal("show")
                                            .executes(context -> {
                                                config.hudVisible = true;
                                                config.save();
                                                sendMessage("HUD visível.");
                                                return 1;
                                            }))
                                    .then(ClientCommandManager.literal("hide")
                                            .executes(context -> {
                                                config.hudVisible = false;
                                                config.save();
                                                sendMessage("HUD oculto.");
                                                return 1;
                                            }))
                                    .then(ClientCommandManager.literal("x")
                                            .then(ClientCommandManager.argument("x", IntegerArgumentType.integer())
                                                    .executes(context -> {
                                                        int x = IntegerArgumentType.getInteger(context, "x");
                                                        config.hudX = x;
                                                        config.save();
                                                        sendMessage("Posição X do HUD ajustada para " + x + ".");
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("y")
                                            .then(ClientCommandManager.argument("y", IntegerArgumentType.integer())
                                                    .executes(context -> {
                                                        int y = IntegerArgumentType.getInteger(context, "y");
                                                        config.hudY = y;
                                                        config.save();
                                                        sendMessage("Posição Y do HUD ajustada para " + y + ".");
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("reset")
                                            .executes(context -> {
                                                config.hudX = 790;
                                                config.hudY = 35;
                                                config.hudVisible = true;
                                                config.hudScale = 1.0;
                                                config.hudOpacity = 0.3;
                                                config.save();
                                                sendMessage("HUD restaurado para a posição padrão.");
                                                return 1;
                                            }))
                                    .then(ClientCommandManager.literal("scale")
                                            .then(ClientCommandManager.argument("scale", DoubleArgumentType.doubleArg(0.5, 3.0))
                                                    .executes(context -> {
                                                        double s = DoubleArgumentType.getDouble(context, "scale");
                                                        config.hudScale = s;
                                                        config.save();
                                                        sendMessage(String.format(java.util.Locale.US, "HUD escala ajustada para %.2f.", s));
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("opacity")
                                            .then(ClientCommandManager.argument("alpha", DoubleArgumentType.doubleArg(0.1, 1.0))
                                                    .executes(context -> {
                                                        double a = DoubleArgumentType.getDouble(context, "alpha");
                                                        config.hudOpacity = a;
                                                        config.save();
                                                        sendMessage(String.format(java.util.Locale.US, "HUD opacidade ajustada para %.2f.", a));
                                                        return 1;
                                                    }))))
                            // ── Comando para ver UUID ─────────────────────────────────
                            .then(ClientCommandManager.literal("uuid")
                                    .executes(context -> {
                                        MinecraftClient c = MinecraftClient.getInstance();
                                        if (c.getSession() != null) {
                                            sendMessage("Seu Minecraft UUID: " + c.getSession().getUuidOrNull());
                                            sendMessage("Seu Minecraft Name: " + c.getSession().getUsername());
                                        } else {
                                            sendMessage("Não foi possível recuperar a sessão do Minecraft.");
                                        }
                                        return 1;
                                    }))
                            // ── Comandos de Restart ──────────────────────────────────
                            .then(ClientCommandManager.literal("restart")
                                    .then(ClientCommandManager.literal("list")
                                            .executes(context -> {
                                                sendMessage("Horários de reinício: " + String.join(", ", config.restartTimes) + " (Atraso: " + config.restartDelayMinutes + " min)");
                                                return 1;
                                            }))
                                    .then(ClientCommandManager.literal("delay")
                                            .then(ClientCommandManager.argument("minutes", IntegerArgumentType.integer(1, 60))
                                                    .executes(context -> {
                                                        int min = IntegerArgumentType.getInteger(context, "minutes");
                                                        config.restartDelayMinutes = min;
                                                        config.save();
                                                        sendMessage("Atraso pós-reinício ajustado para " + min + " minutos.");
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("add")
                                            .then(ClientCommandManager.argument("time", StringArgumentType.word())
                                                    .executes(context -> {
                                                        String time = StringArgumentType.getString(context, "time");
                                                        try {
                                                            java.time.LocalTime.parse(time);
                                                            if (!config.restartTimes.contains(time)) {
                                                                config.restartTimes.add(time);
                                                                config.save();
                                                                sendMessage("Horário " + time + " adicionado.");
                                                            } else {
                                                                sendMessage("Horário " + time + " já existe.");
                                                            }
                                                        } catch (Exception e) {
                                                            sendMessage("Formato inválido. Use HH:mm (ex: 05:00).");
                                                        }
                                                        return 1;
                                                    })))
                                    .then(ClientCommandManager.literal("remove")
                                            .then(ClientCommandManager.argument("time", StringArgumentType.word())
                                                    .executes(context -> {
                                                        String time = StringArgumentType.getString(context, "time");
                                                        if (config.restartTimes.remove(time)) {
                                                            config.save();
                                                            sendMessage("Horário " + time + " removido.");
                                                        } else {
                                                            sendMessage("Horário " + time + " não encontrado.");
                                                        }
                                                        return 1;
                                                    }))))
            );
        });
    }

    // ── Tick — bloqueado quando licença inválida ─────────────────────────────

    private static void registerTick() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                toggle();
            }

            while (toggleHudKey.wasPressed()) {
                toggleHudVisibility();
            }

            while (toggleReconnectKey.wasPressed()) {
                toggleReconnect();
            }

            if (client.player == null || client.world == null) {
                haveLastPosition = false;
                cooldownTicks = 0;
                return;
            }

            // ── Licença inválida → mod não opera ─────────────────────────
            if (!LicenseManager.isValid()) {
                setLastPosition(client.player.getX(), client.player.getY(), client.player.getZ());
                return;
            }

            if (cooldownTicks > 0) {
                cooldownTicks--;
            }

            double x = client.player.getX();
            double y = client.player.getY();
            double z = client.player.getZ();

            if (!haveLastPosition) {
                setLastPosition(x, y, z);
                return;
            }

            if (!config.enabled) {
                setLastPosition(x, y, z);
                return;
            }

            double dx = x - lastX;
            double dy = y - lastY;
            double dz = z - lastZ;
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            double thresholdSquared = config.teleportDistance * config.teleportDistance;

            // Uma mudança maior que o limite é considerada teleporte.
            // A referência é atualizada a cada tick, permitindo andar normalmente.
            boolean triggeredReconnect = shouldTriggerReconnect(distanceSquared, thresholdSquared, cooldownTicks, config.enabled);
            boolean triggeredLobby = !triggeredReconnect && shouldTriggerLobbyReconnect(x, y, z, cooldownTicks, config.enabled);

            if (triggeredReconnect || triggeredLobby) {
                if (isDuringRestartWindow()) {
                    long currentTime = System.currentTimeMillis();
                    if (currentTime - lastRestartMsgTime > 10000) { // A cada 10 segundos
                        sendMessage("Aguardando fim do reinício do servidor...");
                        lastRestartMsgTime = currentTime;
                    }
                    cooldownTicks = 20; // Tentar de novo em 1 segundo
                } else {
                    if (config.reconnectEnabled) {
                        executeReconnectCommand(client);
                    }
                    sendHome(client);
                    cooldownTicks = 40; // 2 segundos
                }
            }

            setLastPosition(x, y, z);
        });
    }

    // ── HUD — agora inclui status da licença e tempo restante ────────────────

    private static void registerHud() {
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (!config.hudEnabled || !config.hudVisible) {
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.textRenderer == null) {
                return;
            }

            // Build HUD lines with polished styling
            String status = config.enabled ? "ATIVADO" : "DESATIVADO";
            int statusColor = config.enabled ? 0xFF22C55E : 0xFFEF4444; // green / red

            String reconnectStatus = config.reconnectEnabled ? "ATIVADO" : "DESATIVADO";
            int reconnectColor = config.reconnectEnabled ? 0xFF22C55E : 0xFFEF4444; // green / red

            // ── Licença: status e tempo restante ────────────────────────
            boolean licenseValid = LicenseManager.isValid();
            String licStatusStr = formatLicenseStatusForHud(LicenseManager.getStatus());
            int licStatusColor = licenseValid ? 0xFF22C55E : 0xFFEF4444;
            String timeRemainingStr = LicenseManager.formatTimeRemaining();

            Text header = Text.literal("🏠 AutoHome 🏠").copy().setStyle(Style.EMPTY.withColor(0xFF60A5FA));
            Text authorLine = Text.literal("Criado por Mirosmar Oliveira").copy().setStyle(Style.EMPTY.withColor(0xFF94A3B8));
            Text licenseLine = Text.literal("Licença: " + licStatusStr).copy().setStyle(Style.EMPTY.withColor(licStatusColor));
            Text timeLine = Text.literal("Duração: " + timeRemainingStr).copy().setStyle(Style.EMPTY.withColor(0xFFFBBF24));
            Text homeLine = Text.literal("Home: " + config.homeName).copy().setStyle(Style.EMPTY.withColor(0xFF93C5FD));
            Text statusLine = Text.literal("Status: " + status).copy().setStyle(Style.EMPTY.withColor(statusColor));
            Text reconnectLine = Text.literal("Reconnect: " + reconnectStatus).copy().setStyle(Style.EMPTY.withColor(reconnectColor));
            Text limitLine = Text.literal("Limite: " + format(config.teleportDistance) + " blocos").copy().setStyle(Style.EMPTY.withColor(0xFFD1D5DB));
            Text hintLine = Text.literal("Pressione H para ocultar").copy().setStyle(Style.EMPTY.withColor(0xFF94A3B8));

            int padding = 8;
            int spacing = 3;
            int headerHeight = client.textRenderer.fontHeight;
            int lineHeight = client.textRenderer.fontHeight;

            // Calcular a largura de todas as linhas (incluindo as novas de licença)
            int contentWidth = client.textRenderer.getWidth(header);
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(authorLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(licenseLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(timeLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(homeLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(statusLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(reconnectLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(limitLine));
            contentWidth = Math.max(contentWidth, client.textRenderer.getWidth(hintLine));

            int boxW = contentWidth + padding * 2 + 10;
            int numLines = 9;
            int boxH = headerHeight + spacing + (numLines) * lineHeight + padding * 2 + (lineHeight / 2);

            int x = config.hudX;
            int y = config.hudY;

            // apply opacity and scale
            int alpha = (int) Math.round(Math.max(0.0, Math.min(1.0, config.hudOpacity)) * 255.0);
            int bgColor = (alpha << 24) | 0x0F172A;
            int innerColor = (alpha << 24) | 0x111827;
            int borderColor = (alpha << 24) | 0x334155;
            int accentColor = (alpha << 24) | 0x60A5FA;

            double scale = config.hudScale > 0 ? config.hudScale : 1.0;

            // scaled box dimensions
            int boxWs = (int) Math.ceil(boxW * scale);
            int boxHs = (int) Math.ceil(boxH * scale);

            // clamp x and y to stay within screen boundaries
            int screenWidth = client.getWindow().getScaledWidth();
            int screenHeight = client.getWindow().getScaledHeight();
            if (x + boxWs > screenWidth) {
                x = screenWidth - boxWs;
            }
            if (x < 0) {
                x = 0;
            }
            if (y + boxHs > screenHeight) {
                y = screenHeight - boxHs;
            }
            if (y < 0) {
                y = 0;
            }

            // Draw background, inner panel, accent bar and border at scaled size
            drawContext.fill(x, y, x + boxWs, y + boxHs, bgColor);
            drawContext.fill(x + 1, y + 1, x + boxWs - 1, y + boxHs - 1, innerColor);

            // Accent bar — green if license valid, red if not
            int accentBarColor = licenseValid ? ((alpha << 24) | 0x22C55E) : ((alpha << 24) | 0xEF4444);
            drawContext.fill(x + 1, y + (int)Math.ceil(4 * scale), x + (int)Math.ceil(6 * scale), y + boxHs - (int)Math.ceil(4 * scale), accentBarColor);

            drawContext.fill(x, y, x + boxWs, y + 1, borderColor);
            drawContext.fill(x, y + boxHs - 1, x + boxWs, y + boxHs, borderColor);
            drawContext.fill(x, y, x + 1, y + boxHs, borderColor);
            drawContext.fill(x + boxWs - 1, y, x + boxWs, y + boxHs, borderColor);

            // prepare text positions scaled (text size remains unchanged)
            int txi = x + (int)Math.round((padding + 10) * scale);
            int tyi = y + (int)Math.round((padding + 2) * scale);

            drawContext.drawTextWithShadow(client.textRenderer, header, txi, tyi, 0xFF60A5FA);
            tyi += (int)Math.round(headerHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, authorLine, txi, tyi, 0xFF94A3B8);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);

            // Licença
            drawContext.drawTextWithShadow(client.textRenderer, licenseLine, txi, tyi, licStatusColor);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, timeLine, txi, tyi, 0xFFFBBF24);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);

            drawContext.drawTextWithShadow(client.textRenderer, homeLine, txi, tyi, 0xFFBFDBFE);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, statusLine, txi, tyi, statusColor);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, reconnectLine, txi, tyi, reconnectColor);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, limitLine, txi, tyi, 0xFFCBD5E1);
            tyi += (int)Math.round(lineHeight * scale) + (int)Math.round(spacing * scale);
            drawContext.drawTextWithShadow(client.textRenderer, hintLine, txi, tyi, 0xFF94A3B8);
        });
    }

    // ── Helpers existentes (preservados) ─────────────────────────────────────

    private static void sendHome(MinecraftClient client) {
        if (client.player == null) return;

        String home = config.homeName.trim();
        if (home.isEmpty()) {
            home = "casa";
        }

        client.player.networkHandler.sendChatCommand("home " + home);
        sendMessage("Teleporte detectado → /home " + home);
    }

    private static void executeReconnectCommand(MinecraftClient client) {
        if (client.player == null) return;

        String command = config.reconnectCommand == null ? "/server sharkcraft" : config.reconnectCommand.trim();
        if (command.isBlank()) {
            command = "/server sharkcraft";
        }

        client.player.networkHandler.sendChatCommand(command.startsWith("/") ? command.substring(1) : command);
        sendMessage("Retorno automático para: " + command);
    }

    private static boolean isDuringRestartWindow() {
        if (config.restartTimes == null || config.restartTimes.isEmpty()) return false;
        java.time.LocalTime now = java.time.LocalTime.now();
        for (String timeStr : config.restartTimes) {
            try {
                java.time.LocalTime restartTime = java.time.LocalTime.parse(timeStr.trim());
                java.time.LocalTime endTime = restartTime.plusMinutes(config.restartDelayMinutes);
                
                // Lidar com a virada da meia-noite (ex: 23:59 até 00:01)
                if (endTime.isBefore(restartTime)) {
                    if (now.isAfter(restartTime) || now.isBefore(endTime)) return true;
                } else {
                    if (!now.isBefore(restartTime) && now.isBefore(endTime)) return true;
                }
            } catch (Exception e) {
                // Ignore formato inválido silenciosamente
            }
        }
        return false;
    }

    static boolean shouldTriggerReconnect(double distanceSquared, double thresholdSquared, int cooldownTicks, boolean enabled) {
        return enabled && cooldownTicks == 0 && distanceSquared > thresholdSquared;
    }

    static boolean shouldTriggerLobbyReconnect(double x, double y, double z, int cooldownTicks, boolean enabled) {
        if (!enabled || cooldownTicks != 0) {
            return false;
        }

        double dx = x - getLobbyX();
        double dy = y - getLobbyY();
        double dz = z - getLobbyZ();
        double distanceSquared = dx * dx + dy * dy + dz * dz;
        return distanceSquared <= getLobbyTolerance() * getLobbyTolerance();
    }

    private static double getLobbyX() {
        return config != null && Double.isFinite(config.lobbyX) ? config.lobbyX : DEFAULT_LOBBY_X;
    }

    private static double getLobbyY() {
        return config != null && Double.isFinite(config.lobbyY) ? config.lobbyY : DEFAULT_LOBBY_Y;
    }

    private static double getLobbyZ() {
        return config != null && Double.isFinite(config.lobbyZ) ? config.lobbyZ : DEFAULT_LOBBY_Z;
    }

    private static double getLobbyTolerance() {
        return config != null && Double.isFinite(config.lobbyTolerance) && config.lobbyTolerance >= 1.0 ? config.lobbyTolerance : DEFAULT_LOBBY_TOLERANCE;
    }

    private static void setLastPosition(double x, double y, double z) {
        lastX = x;
        lastY = y;
        lastZ = z;
        haveLastPosition = true;
    }

    private static void toggle() {
        config.enabled = !config.enabled;
        config.save();

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            sendStatusMessage();
        }
    }

    private static void toggleHudVisibility() {
        config.hudVisible = !config.hudVisible;
        config.save();
        sendMessage(config.hudVisible ? "HUD visível." : "HUD oculto.");
    }

    private static void toggleReconnect() {
        config.reconnectEnabled = !config.reconnectEnabled;
        config.save();
        sendMessage(config.reconnectEnabled ? "Retorno automático ativado." : "Retorno automático desativado.");
    }

    private static void sendStatusMessage() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;

        Text message = Text.literal(getHudText() + " | Limite: " + format(config.teleportDistance) + " blocos");

        Text link = Text.literal(" [Meu site]")
                .copy()
                .setStyle(Style.EMPTY
                        .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(WEBSITE)))
                        .withHoverEvent(new HoverEvent.ShowText(Text.literal("Abrir meu site"))));

        client.player.sendMessage(message.copy().append(link), false);
    }

    private static void sendMessage(String text) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.literal("[AutoHome] " + text), false);
        }
    }

    private static String getHudText() {
        return "[AutoHome] " + (config.enabled ? "ATIVADO" : "DESATIVADO")
                + " | Home: /home " + config.homeName;
    }

    private static String formatLicenseStatusForHud(LicenseStatus status) {
        return switch (status) {
            case ACTIVE -> "ativa";
            case EXPIRED -> "expirada";
            case REVOKED -> "revogada";
            case SUSPENDED -> "suspensa";
            case ACCOUNT_MISMATCH -> "conta diferente";
            case INVALID -> "inválida";
            case PENDING -> "pendente";
            default -> "desconhecida";
        };
    }

    private static String format(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(java.util.Locale.US, "%.1f", value);
    }
}
