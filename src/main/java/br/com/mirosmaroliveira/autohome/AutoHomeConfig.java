package br.com.mirosmaroliveira.autohome;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AutoHomeConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("autohome.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public double teleportDistance = 20.0;
    public String homeName = "casa";
    public boolean hudEnabled = true;
    public boolean hudVisible = true;
    public int hudX = 5;
    public int hudY = 35;
    public double hudScale = 1.0;
    public double hudOpacity = 0.85;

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
        if (hudX < 0) {
            hudX = 5;
        }
        if (hudY < 0) {
            hudY = 5;
        }
        if (!Double.isFinite(hudScale) || hudScale < 0.5) {
            hudScale = 1.0;
        }
        if (!Double.isFinite(hudOpacity) || hudOpacity <= 0.0 || hudOpacity > 1.0) {
            hudOpacity = 0.85;
        }
    }
}
