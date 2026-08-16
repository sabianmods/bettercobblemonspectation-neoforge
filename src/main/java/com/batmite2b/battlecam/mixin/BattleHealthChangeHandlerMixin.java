package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleActionEvent;
import com.batmite2b.battlecam.client.BattleActionKind;
import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.ReflectionUtil;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.battle.ClientBattle;
import com.cobblemon.mod.common.client.battle.ClientBattlePokemon;
import com.cobblemon.mod.common.net.messages.client.battle.BattleHealthChangePacket;
import kotlin.Pair;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    targets = {"com.cobblemon.mod.common.client.net.battle.BattleHealthChangeHandler"},
    remap = false
)
public abstract class BattleHealthChangeHandlerMixin {
    public BattleHealthChangeHandlerMixin() {
    }

    @Inject(
        method = {"handle"},
        at = {@At("HEAD")}
    )
    private void battlecam$queueDamageScene(BattleHealthChangePacket packet, Minecraft client, CallbackInfo ci) {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        if (battle != null && BattleCamClient.STATE.isBattleContextActive()) {
            try {
                Object pnxValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getPnx"});
                Object healthValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getNewHealth"});
                if (pnxValue instanceof String) {
                    String pnx = (String) pnxValue;
                    if (healthValue instanceof Number) {
                        Number newHealth = (Number) healthValue;
                        Pair<?, ActiveClientBattlePokemon> pair = battle.getPokemonFromPNX(pnx);
                        ActiveClientBattlePokemon activePokemon = (ActiveClientBattlePokemon) pair.getSecond();
                        ClientBattlePokemon battlePokemon = activePokemon.getBattlePokemon();
                        if (battlePokemon == null) {
                            return;
                        }

                        if (newHealth.floatValue() < battlePokemon.getHpValue()) {
                            BattleCamClient.STATE.enqueueActionEvent(new BattleActionEvent(battlePokemon.getUuid(), BattleActionKind.DAMAGE, System.currentTimeMillis(), 1900L));
                        }

                        return;
                    }
                }

            } catch (Exception var12) {
            }
        }
    }
}