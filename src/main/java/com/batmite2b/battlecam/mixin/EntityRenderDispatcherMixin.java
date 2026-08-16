//The refmap confirms which method we're hooking; it doesn't independently confirm the Mojmap parameter type spelling.
// If this one fails to compile, PoseStack/MultiBufferSource import paths are the first place to check.

package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleCamClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    public EntityRenderDispatcherMixin() {
    }

    @Inject(
        method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private <E extends Entity> void battlecam$hideOwnPlayerBody(E entity, double x, double y, double z, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            if (entity == client.player && BattleCamClient.STATE.shouldHideOwnBody()) {
                ci.cancel();
            } else {
                if (BattleCamClient.STATE.shouldHideObstructingEntity(entity)) {
                    ci.cancel();
                }
            }
        }
    }
}