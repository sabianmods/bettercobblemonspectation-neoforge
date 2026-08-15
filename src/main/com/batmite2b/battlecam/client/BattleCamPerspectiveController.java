package com.batmite2b.battlecam.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

public final class BattleCamPerspectiveController {
    private static boolean forced = false;
    private static CameraType savedPerspective = CameraType.FIRST_PERSON;

    private BattleCamPerspectiveController() {
    }

    public static void update(Minecraft client) {
        if (client != null && client.options != null) {
            BattleCamState state = BattleCamClient.STATE;
            boolean ownBattleActive = state.context == BattleViewContext.OWN_BATTLE && state.shouldOverrideCamera();
            if (ownBattleActive) {
                CameraType desired = state.showOwnBody ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
                if (!forced) {
                    savedPerspective = client.options.getCameraType();
                    forced = true;
                }
                if (client.options.getCameraType() != desired) {
                    client.options.setCameraType(desired);
                }
            } else {
                if (forced) {
                    if (client.options.getCameraType() != savedPerspective) {
                        client.options.setCameraType(savedPerspective);
                    }
                    forced = false;
                }
            }
        }
    }

    public static void reset(Minecraft client) {
        if (client != null && client.options != null) {
            if (forced && client.options.getCameraType() != savedPerspective) {
                client.options.setCameraType(savedPerspective);
            }
            forced = false;
        } else {
            forced = false;
        }
    }
}