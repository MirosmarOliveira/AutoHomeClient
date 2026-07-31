package br.com.mirosmaroliveira.autohome;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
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

    private static double lastX;
    private static double lastY;
    private static double lastZ;
    private static boolean haveLastPosition;
    private static int cooldownTicks;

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

        registerCommands();
        registerTick();
        registerHud();

        System.out.println("[AutoHome] carregado. Autor: Mirosmar Oliveira");
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(
                    ClientCommandManager.literal("autohome")
                            .executes(context -> {
                                sendMessage("Use /autohome status, /autohome distance <blocos> ou /autohome hud <opcao>");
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
                                                        java.util.Locale.US,
                                                        "Limite de teleporte definido para %.1f blocos.",
                                                        distance
                                                ));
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
                                                config.hudX = 5;
                                                config.hudY = 5;
                                                config.hudVisible = true;
                                                config.save();
                                                sendMessage("HUD restaurado para a posição padrão.");
                                                return 1;
                                            })))
            );
        });
    }

    private static void registerTick() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                toggle();
            }

            while (toggleHudKey.wasPressed()) {
                toggleHudVisibility();
            }

            if (client.player == null || client.world == null) {
                haveLastPosition = false;
                cooldownTicks = 0;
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
            if (distanceSquared > thresholdSquared && cooldownTicks == 0) {
                sendHome(client);
                cooldownTicks = 40; // 2 segundos
            }

            setLastPosition(x, y, z);
        });
    }

    private static void registerHud() {
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (!config.hudEnabled || !config.hudVisible) {
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.textRenderer == null) {
                return;
            }

            // Build HUD lines with simple styling
            String status = config.enabled ? "ATIVADO" : "DESATIVADO";
            int statusColor = config.enabled ? 0xFF22C55E : 0xFFEF4444; // green / red

            Text header = Text.literal("AutoHome").copy().setStyle(Style.EMPTY.withColor(0xFF60A5FA));
            Text homeLine = Text.literal("Home: " + config.homeName).copy().setStyle(Style.EMPTY.withColor(0xFF34D399));
            Text statusLine = Text.literal("Status: " + status).copy().setStyle(Style.EMPTY.withColor(statusColor));
            Text limitLine = Text.literal("Limite: " + format(config.teleportDistance) + " blocos").copy().setStyle(Style.EMPTY.withColor(0xFFE6E6E6));

            int padding = 6;
            int spacing = 2;
            int headerHeight = client.textRenderer.fontHeight;
            int lineHeight = client.textRenderer.fontHeight;

            int contentWidth = Math.max(Math.max(client.textRenderer.getWidth(header), client.textRenderer.getWidth(homeLine)), Math.max(client.textRenderer.getWidth(statusLine), client.textRenderer.getWidth(limitLine)));
            int boxW = contentWidth + padding * 2 + 8;
            int boxH = headerHeight + spacing + 3 * lineHeight + padding * 2;

            int x = config.hudX;
            int y = config.hudY;

            // semi-transparent background
            drawContext.fill(x, y, x + boxW, y + boxH, 0x88000000);
            // left accent bar
            drawContext.fill(x, y, x + 5, y + boxH, 0xFF60A5FA);

            int tx = x + padding + 6;
            int ty = y + padding;

            drawContext.drawTextWithShadow(client.textRenderer, header, tx, ty, 0xFFFFFFFF);
            ty += headerHeight + spacing;
            drawContext.drawTextWithShadow(client.textRenderer, homeLine, tx, ty, 0xFF34D399);
            ty += lineHeight + spacing;
            drawContext.drawTextWithShadow(client.textRenderer, statusLine, tx, ty, statusColor);
            ty += lineHeight + spacing;
            drawContext.drawTextWithShadow(client.textRenderer, limitLine, tx, ty, 0xFFE6E6E6);
        });
    }

    private static void sendHome(MinecraftClient client) {
        if (client.player == null) return;

        String home = config.homeName.trim();
        if (home.isEmpty()) {
            home = "casa";
        }

        client.player.networkHandler.sendChatCommand("home " + home);
        sendMessage("Teleporte detectado → /home " + home);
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

    private static String format(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(java.util.Locale.US, "%.1f", value);
    }
}
