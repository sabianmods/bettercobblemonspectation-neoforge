// BattleCamKeybinds.java — registration finalized
package com.batmite2b.battlecam.client;

import com.batmite2b.battlecam.client.BattleCamState.Mode;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

public final class BattleCamKeybinds {
    private static final long SCREEN_KEY_DEBOUNCE_MS = 250L;
    private static final int GLFW_KEY_F6 = 295;
    public static KeyMapping TOGGLE_OWN_BODY;
    public static KeyMapping CYCLE_MODE;
    public static KeyMapping NEXT_SHOT;
    public static KeyMapping PREV_SHOT;
    private static long lastScreenCycleModeAtMs = 0L;

    private BattleCamKeybinds() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        TOGGLE_OWN_BODY = new KeyMapping("key.battlecam.toggle_own_body", InputConstants.Type.KEYSYM, 298, "category.battlecam");
        event.register(TOGGLE_OWN_BODY);
        CYCLE_MODE = new KeyMapping("key.battlecam.cycle_mode", InputConstants.Type.KEYSYM, GLFW_KEY_F6, "category.battlecam");
        event.register(CYCLE_MODE);
        NEXT_SHOT = new KeyMapping("key.battlecam.next_shot", InputConstants.Type.KEYSYM, 297, "category.battlecam");
        event.register(NEXT_SHOT);
        PREV_SHOT = new KeyMapping("key.battlecam.prev_shot", InputConstants.Type.KEYSYM, 296, "category.battlecam");
        event.register(PREV_SHOT);
    }

    @SubscribeEvent
    public static void onScreenKeyPress(ScreenEvent.KeyboardKeyPressed.Pre event) {
        if (event.getKeyCode() == GLFW_KEY_F6 && BattleCamClient.STATE.isBattleContextActive()) {
            if (BattleScreenUtil.isCobblemonBattleScreenOpen(event.getScreen())) {
                long now = System.currentTimeMillis();
                if (now - lastScreenCycleModeAtMs >= SCREEN_KEY_DEBOUNCE_MS) {
                    lastScreenCycleModeAtMs = now;
                    BattleCamClient.STATE.cycleMode();
                }
                event.setCanceled(true);
            }
        }
    }

    public static void handleInput(BattleCamState state) {
        while (TOGGLE_OWN_BODY.consumeClick()) {
            state.toggleOwnBody();
        }

        while (CYCLE_MODE.consumeClick()) {
            state.cycleMode();
        }

        while (NEXT_SHOT.consumeClick()) {
            if (state.mode == Mode.MANUAL) {
                state.nextShot();
            }
        }

        while (PREV_SHOT.consumeClick()) {
            if (state.mode == Mode.MANUAL) {
                state.previousShot();
            }
        }
    }
}