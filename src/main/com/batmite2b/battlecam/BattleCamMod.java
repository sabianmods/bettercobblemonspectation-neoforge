// BattleCamMod.java — new file, the actual @Mod entry point
package com.batmite2b.battlecam;

import com.batmite2b.battlecam.client.BattleCamKeybinds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(BattleCamMod.MOD_ID)
public final class BattleCamMod {
    public static final String MOD_ID = "battlecam";
    public static final Logger LOGGER = LoggerFactory.getLogger("battlecam");

    public BattleCamMod(IEventBus modEventBus) {
        LOGGER.info("BattleCam starting...");

        // Guard: this mod is client-only (mirrors the Fabric original's
        // "client"-only entrypoint). Everything referencing Minecraft/render
        // event classes lives in BattleCamClientEvents, which we only touch
        // inside this check — so a dedicated server never has to resolve
        // those client-only classes during event-bus registration.
        if (FMLEnvironment.dist.isClient()) {
            modEventBus.addListener(BattleCamKeybinds::register);
            NeoForge.EVENT_BUS.register(BattleCamKeybinds.class);
            NeoForge.EVENT_BUS.register(new BattleCamClientEvents());
        }
    }
}