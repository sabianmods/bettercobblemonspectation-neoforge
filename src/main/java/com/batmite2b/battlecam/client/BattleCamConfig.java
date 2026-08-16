package com.batmite2b.battlecam.client;

import com.batmite2b.battlecam.client.BattleCamState.Mode;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

public final class BattleCamConfig {
    private static final int CURRENT_CONFIG_VERSION = 3;
    public int configVersion = 3;
    public BattleCamState.Mode defaultMode;
    public BattleCamState.Mode defaultOwnBattleMode;
    public BattleCamState.Mode defaultSpectateMode;
    public boolean defaultEnabledInSpectate;
    public boolean pauseOwnBattleCameraWhenBattleUiCloses;
    public boolean debugLogging;
    private static final Gson GSON = (new GsonBuilder()).setPrettyPrinting().create();

    public BattleCamConfig() {
        this.defaultMode = Mode.AUTO;
        this.defaultOwnBattleMode = null;
        this.defaultSpectateMode = null;
        this.defaultEnabledInSpectate = true;
        this.pauseOwnBattleCameraWhenBattleUiCloses = true;
        this.debugLogging = true;
    }

    public static BattleCamConfig loadOrCreate() {
        Path path = FMLPaths.CONFIGDIR.get().resolve("battlecam.json");
        if (Files.exists(path, new LinkOption[0])) {
            BattleCamConfig cfg = load(path);
            save(path, cfg);
            return cfg;
        } else {
            BattleCamConfig cfg = new BattleCamConfig();
            cfg.normalize();
            save(path, cfg);
            return cfg;
        }
    }

    public static BattleCamConfig load(Path path) {
        try {
            Reader reader = Files.newBufferedReader(path);
            BattleCamConfig var3;
            try {
                BattleCamConfig cfg = (BattleCamConfig) GSON.fromJson(reader, BattleCamConfig.class);
                if (cfg == null) {
                    cfg = new BattleCamConfig();
                }
                cfg.normalize();
                var3 = cfg;
            } catch (Throwable var5) {
                if (reader != null) {
                    try {
                        reader.close();
                    } catch (Throwable var4) {
                        var5.addSuppressed(var4);
                    }
                }
                throw var5;
            }
            if (reader != null) {
                reader.close();
            }
            return var3;
        } catch (Exception var6) {
            BattleCamConfig cfg = new BattleCamConfig();
            cfg.normalize();
            return cfg;
        }
    }

    public static void save(Path path, BattleCamConfig cfg) {
        try {
            Files.createDirectories(path.getParent());
            Writer writer = Files.newBufferedWriter(path);
            try {
                GSON.toJson(cfg, writer);
            } catch (Throwable var6) {
                if (writer != null) {
                    try {
                        writer.close();
                    } catch (Throwable var5) {
                        var6.addSuppressed(var5);
                    }
                }
                throw var6;
            }
            if (writer != null) {
                writer.close();
            }
        } catch (Exception var7) {
        }
    }

    public BattleCamState.Mode defaultModeFor(BattleViewContext context) {
        BattleCamState.Mode var10000;
        switch (context) {
            case NONE -> var10000 = this.defaultMode;
            case SPECTATING -> var10000 = this.defaultEnabledInSpectate ? this.defaultSpectateMode : Mode.OFF;
            case OWN_BATTLE -> var10000 = this.defaultOwnBattleMode;
            default -> throw new MatchException((String) null, (Throwable) null);
        }
        return var10000;
    }

    private void normalize() {
        this.configVersion = 3;
        if (this.defaultMode == null) {
            this.defaultMode = Mode.AUTO;
        }
        if (this.defaultOwnBattleMode == null) {
            this.defaultOwnBattleMode = this.defaultMode;
        }
        if (this.defaultSpectateMode == null) {
            this.defaultSpectateMode = this.defaultMode;
        }
    }
}