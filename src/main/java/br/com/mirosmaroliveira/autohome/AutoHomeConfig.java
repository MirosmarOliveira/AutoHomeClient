package br.com.mirosmaroliveira.autohome;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class AutoHomeConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("autohome.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public double teleportDistance = 20.0;
    public String homeName = "casa";
    public boolean hudEnabled = true;
    public boolean hudVisible = true;
    public int hudX = 790;
    public int hudY = 35;
    public double hudScale = 1.0;
    public double hudOpacity = 0.3;
    public boolean reconnectEnabled = true;
    public String reconnectCommand = "/server sharkcraft";
    public double lobbyX = -41.0;
    public double lobbyY = 48.0;
    public double lobbyZ = 0.0;
    public double lobbyTolerance = 4.0;

    // ── Licença ────────────────────────────────────────────────────────────
    /** Chave de licença fornecida pelo autor após confirmação de pagamento. */
    public String licenseKey = "";
    /** URL base da API de licenças. */
    public String apiUrl = "http://localhost:8080";
    /**
     * Shared secret compartilhado entre o mod e a API (header X-AH-Token).
     * Nunca é logado. Troque para o valor de producao quando necessario.
     */
    public String clientSecret = "ah-dev-secret-change-me-in-production";

    // ── Prevenção de Kick no Reinício ──────────────────────────────────────
    public List<String> restartTimes = new ArrayList<>(Arrays.asList("05:00", "17:00"));
    public int restartDelayMinutes = 2;

    public static AutoHomeConfig load() {
        if (!Files.exists(FILE)) {
            AutoHomeConfig config = new AutoHomeConfig();
            config.save();
            return config;
        }

        try {
            String json = Files.readString(FILE);
            AutoHomeConfig config = GSON.fromJson(json, AutoHomeConfig.class);
            if (config == null) config = new AutoHomeConfig();
            config.normalize();
            return config;
        } catch (Exception e) {
            System.err.println("[AutoHome] Não foi possível ler a configuração: " + e.getMessage());
            return new AutoHomeConfig();
        }
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("[AutoHome] Não foi possível salvar a configuração: " + e.getMessage());
        }
    }

    private void normalize() {
        if (!Double.isFinite(teleportDistance) || teleportDistance < 1.0) {
            teleportDistance = 20.0;
        }
        if (homeName == null || homeName.isBlank()) {
            homeName = "casa";
        }
        homeName = homeName.trim();
        if (hudX == 5) {
            hudX = 790;
        }
        if (hudX < 0) {
            hudX = 790;
        }
        if (hudY < 0) {
            hudY = 5;
        }
        if (!Double.isFinite(hudScale) || hudScale < 0.5) {
            hudScale = 1.0;
        }
        if (Double.isFinite(hudOpacity) && Math.abs(hudOpacity - 0.85) < 0.001) {
            hudOpacity = 0.3;
        }
        if (!Double.isFinite(hudOpacity) || hudOpacity <= 0.0 || hudOpacity > 1.0) {
            hudOpacity = 0.3;
        }
        if (reconnectCommand == null || reconnectCommand.isBlank()) {
            reconnectCommand = "/server sharkcraft";
        }
        reconnectCommand = reconnectCommand.trim();
        if (!Double.isFinite(lobbyX)) {
            lobbyX = -41.0;
        }
        if (!Double.isFinite(lobbyY)) {
            lobbyY = 48.0;
        }
        if (!Double.isFinite(lobbyZ)) {
            lobbyZ = 0.0;
        }
        if (!Double.isFinite(lobbyTolerance) || lobbyTolerance < 1.0) {
            lobbyTolerance = 4.0;
        }
        if (licenseKey == null) {
            licenseKey = "";
        }
        licenseKey = licenseKey.trim();
        if (apiUrl == null || apiUrl.isBlank()) {
            apiUrl = "http://localhost:8080";
        }
        apiUrl = apiUrl.trim();
        if (clientSecret == null || clientSecret.isBlank()) {
            clientSecret = "ah-dev-secret-change-me-in-production";
        }
        if (restartTimes == null) {
            restartTimes = new ArrayList<>(Arrays.asList("05:00", "17:00"));
        }
        if (restartDelayMinutes < 1) {
            restartDelayMinutes = 2;
        }
    }
}
