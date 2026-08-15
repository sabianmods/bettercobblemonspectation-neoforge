//Need to check against Cobblemon's network-handler code if camera doesn't jump on pokemon fainting. At least thats how I think its supposed to work?

package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleActionEvent;
import com.batmite2b.battlecam.client.BattleActionKind;
import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.ReflectionUtil;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.battle.ClientBattle;
import com.cobblemon.mod.common.client.battle.ClientBattlePokemon;
import com.cobblemon.mod.common.net.messages.client.battle.BattleFaintPacket;
import kotlin.Pair;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    targets = {"com.cobblemon.mod.common.client.net.battle.BattleFaintHandler"},
    remap = false
)
public abstract class BattleFaintHandlerMixin {
    public BattleFaintHandlerMixin() {
    }

    @Inject(
        method = {"handle"},
        at = {@At("HEAD")}
    )
    private void battlecam$queueFaintScene(BattleFaintPacket packet, Minecraft client, CallbackInfo ci) {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        if (battle != null && BattleCamClient.STATE.isBattleContextActive()) {
            try {
                Object pnxValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getPnx"});
                if (!(pnxValue instanceof String)) {
                    return;
                }

                String pnx = (String) pnxValue;
                Pair<?, ActiveClientBattlePokemon> pair = battle.getPokemonFromPNX(pnx);
                ActiveClientBattlePokemon activePokemon = (ActiveClientBattlePokemon) pair.getSecond();
                ClientBattlePokemon battlePokemon = activePokemon.getBattlePokemon();
                if (battlePokemon == null) {
                    return;
                }

                BattleCamClient.STATE.enqueueActionEvent(new BattleActionEvent(battlePokemon.getUuid(), BattleActionKind.FAINT, System.currentTimeMillis(), 2600L));
            } catch (Exception var10) {
            }
        }
    }
}