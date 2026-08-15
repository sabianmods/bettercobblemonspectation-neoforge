package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.ReflectionUtil;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    targets = {"com.cobblemon.mod.common.client.net.battle.BattleMessageHandler"},
    remap = false
)
public abstract class BattleMessageHandlerMixin {
    public BattleMessageHandlerMixin() {
    }

    @Inject(
        method = {"handle"},
        at = {@At("HEAD")}
    )
    private void battlecam$queueSwitchSceneOnComeBack(@Coerce Object packet, Minecraft client, CallbackInfo ci) {
        Object messagesValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getMessages"});
        if (messagesValue instanceof Iterable) {
            for (Object message : (Iterable) messagesValue) {
                Object textValue = ReflectionUtil.invokeNoArg(message, new String[]{"getString"});
                String text = textValue != null ? String.valueOf(textValue) : String.valueOf(message);
                BattleCamClient.SWITCH_WATCHER.onBattleMessage(client, BattleCamClient.STATE, text);
                BattleCamClient.GIMMICK_MESSAGE_WATCHER.onBattleMessage(client, BattleCamClient.STATE, text);
            }
        }
    }
}