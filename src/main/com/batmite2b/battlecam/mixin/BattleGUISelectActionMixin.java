package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.GimmickEvent;
import com.batmite2b.battlecam.client.GimmickKind;
import com.cobblemon.mod.common.battles.MoveActionResponse;
import com.cobblemon.mod.common.battles.ShowdownActionResponse;
import com.cobblemon.mod.common.client.battle.SingleActionRequest;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({BattleGUI.class})
public abstract class BattleGUISelectActionMixin {
    public BattleGUISelectActionMixin() {
    }

    @Inject(
        method = {"selectAction(Lcom/cobblemon/mod/common/client/battle/SingleActionRequest;Lcom/cobblemon/mod/common/battles/ShowdownActionResponse;)V"},
        at = {@At("HEAD")},
        remap = false
    )
    private void battlecam$queueBattleGimmickSceneEarly(SingleActionRequest request, ShowdownActionResponse response, CallbackInfo ci) {
        if (response instanceof MoveActionResponse moveResponse) {
            String gimmickId = moveResponse.getGimmickID();
            if (gimmickId != null && !gimmickId.isBlank()) {
                GimmickKind var10000;
                switch (gimmickId) {
                    case "mega" -> var10000 = GimmickKind.MEGA;
                    case "ultra" -> var10000 = GimmickKind.ULTRA_BURST;
                    case "terastal" -> var10000 = GimmickKind.TERA;
                    case "max" -> var10000 = GimmickKind.DYNAMAX;
                    default -> var10000 = null;
                }

                GimmickKind kind = var10000;
                if (kind != null) {
                    UUID uuid = null;

                    try {
                        uuid = request.getActivePokemon().getBattlePokemon().getUuid();
                    } catch (Exception var9) {
                    }

                    BattleCamClient.STATE.enqueueGimmickEvent(new GimmickEvent(uuid, kind, System.currentTimeMillis() + 1800L));
                }
            }
        }
    }
}