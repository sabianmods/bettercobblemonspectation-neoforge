package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleActionEvent;
import com.batmite2b.battlecam.client.BattleActionKind;
import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.ReflectionUtil;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    targets = {"com.cobblemon.mod.common.client.net.animation.PlayPosableAnimationHandler"},
    remap = false
)
public abstract class PlayPosableAnimationHandlerMixin {
    public PlayPosableAnimationHandlerMixin() {
    }

    @Inject(
        method = {"handle"},
        at = {@At("HEAD")}
    )
    private void battlecam$queueMoveScene(@Coerce Object packet, Minecraft client, CallbackInfo ci) {
        if (BattleCamClient.STATE.isBattleContextActive() && client.level != null) {
            Object entityIdValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getEntityId"});
            Object animationValue = ReflectionUtil.invokeNoArg(packet, new String[]{"getAnimation"});
            if (entityIdValue instanceof Number) {
                Number entityId = (Number) entityIdValue;
                if (animationValue instanceof Set) {
                    Set<?> animations = (Set) animationValue;
                    Entity entity = client.level.getEntity(entityId.intValue());
                    if (entity != null && !entity.isSpectator() && entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity") && ReflectionUtil.entityMatchesBattle(entity, BattleCamClient.STATE.activeBattleId)) {
                        if (containsCryAnimation(animations)) {
                            BattleCamClient.STATE.notifyPokemonCry(entity.getUUID(), ReflectionUtil.entityPokemonUuid(entity));
                        }

                        if (isMinorAnimation(animations)) {
                            return;
                        }

                        BattleCamClient.STATE.enqueueActionEvent(new BattleActionEvent(entity.getUUID(), BattleActionKind.MOVE, System.currentTimeMillis(), estimateDurationMs(animations)));
                        return;
                    }

                    return;
                }
            }
        }
    }

    private static long estimateDurationMs(Set<?> animations) {
        long duration = 2200L;

        for (Object animationValue : animations) {
            String normalized = String.valueOf(animationValue).toLowerCase(Locale.ROOT);
            if (normalized.contains("charge") || normalized.contains("beam") || normalized.contains("blast") || normalized.contains("special") || normalized.contains("attack") || normalized.contains("move")) {
                duration = Math.max(duration, 3000L);
            }

            if (normalized.contains("quick") || normalized.contains("tackle") || normalized.contains("scratch") || normalized.contains("bite")) {
                duration = Math.max(duration, 1700L);
            }

            if (normalized.contains("loop") || normalized.contains("continuous") || normalized.contains("channel")) {
                duration = Math.max(duration, 4200L);
            }
        }

        return duration;
    }

    private static boolean containsCryAnimation(Set<?> animations) {
        for (Object animationValue : animations) {
            String normalized = String.valueOf(animationValue).toLowerCase(Locale.ROOT);
            if (normalized.contains("cry")) {
                return true;
            }
        }

        return false;
    }

    private static boolean isMinorAnimation(Set<?> animations) {
        for (Object animationValue : animations) {
            String normalized = String.valueOf(animationValue).toLowerCase(Locale.ROOT);
            if (normalized.contains("recoil") || normalized.contains("faint") || normalized.contains("cry") || normalized.contains("recall") || normalized.contains("withdraw") || normalized.contains("return") || normalized.contains("switch") || normalized.contains("send_out") || normalized.contains("sendout") || normalized.contains("capture") || normalized.contains("sleep")) {
                return true;
            }
        }

        return animations.isEmpty();
    }
}