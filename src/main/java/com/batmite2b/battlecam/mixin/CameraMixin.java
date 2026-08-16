package com.batmite2b.battlecam.mixin;

import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.BattleCameraRig;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    // NOTE: NeoForge also exposes setRotation(float, float, float) with a roll
    // parameter (Fabric/Yarn has no equivalent). Kept the 2-arg call here to
    // match original Fabric behavior. If Camera Overhaul roll conflicts show
    // up in testing, switch to the 3-arg overload and pass through the
    // camera's current roll instead of implicitly zeroing it.
    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(
        method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
        at = @At("TAIL")
    )
    private void battlecam$overrideCamera(BlockGetter area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (BattleCamClient.STATE.shouldOverrideCamera()) {
            BattleCameraRig rig = BattleCamClient.STATE.rig;
            rig.renderStep();
            this.setPosition(rig.getRenderPos().x, rig.getRenderPos().y, rig.getRenderPos().z);
            this.setRotation(rig.getRenderYaw(), rig.getRenderPitch());
        }
    }
}