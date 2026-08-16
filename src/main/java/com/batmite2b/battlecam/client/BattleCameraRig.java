package com.batmite2b.battlecam.client;

import net.minecraft.world.phys.Vec3;

public final class BattleCameraRig {
    private Vec3 currentPos;
    private float currentYaw;
    private float currentPitch;
    private float currentFov;
    private Vec3 targetPos;
    private float targetYaw;
    private float targetPitch;
    private float targetFov;
    public boolean active;
    private boolean initialized;

    public BattleCameraRig() {
        this.currentPos = Vec3.ZERO;
        this.currentYaw = 0.0F;
        this.currentPitch = 0.0F;
        this.currentFov = 70.0F;
        this.targetPos = Vec3.ZERO;
        this.targetYaw = 0.0F;
        this.targetPitch = 0.0F;
        this.targetFov = 70.0F;
        this.active = false;
        this.initialized = false;
    }

    public void reset() {
        this.currentPos = Vec3.ZERO;
        this.currentYaw = 0.0F;
        this.currentPitch = 0.0F;
        this.currentFov = 70.0F;
        this.targetPos = Vec3.ZERO;
        this.targetYaw = 0.0F;
        this.targetPitch = 0.0F;
        this.targetFov = 70.0F;
        this.active = false;
        this.initialized = false;
    }

    public void setDesired(Vec3 pos, float yaw, float pitch, float fov) {
        this.setDesired(pos, yaw, pitch, fov, false);
    }

    public void setDesired(Vec3 pos, float yaw, float pitch, float fov, boolean cut) {
        this.targetPos = pos;
        this.targetYaw = yaw;
        this.targetPitch = pitch;
        this.targetFov = fov;
        this.active = true;
        if (!this.initialized || cut) {
            this.currentPos = pos;
            this.currentYaw = yaw;
            this.currentPitch = pitch;
            this.currentFov = fov;
            this.initialized = true;
        }
    }

    public void renderStep() {
        if (this.active && this.initialized) {
            double posAlpha = 0.12;
            float angleAlpha = 0.16F;
            float fovAlpha = 0.12F;
            this.currentPos = this.currentPos.lerp(this.targetPos, posAlpha);
            this.currentYaw = lerpAngle(this.currentYaw, this.targetYaw, angleAlpha);
            this.currentPitch = lerpAngle(this.currentPitch, this.targetPitch, angleAlpha);
            this.currentFov = lerp(this.currentFov, this.targetFov, fovAlpha);
        }
    }

    public Vec3 getRenderPos() {
        return this.currentPos;
    }

    public float getRenderYaw() {
        return this.currentYaw;
    }

    public float getRenderPitch() {
        return this.currentPitch;
    }

    public float getRenderFov() {
        return this.currentFov;
    }

    private static float lerp(float from, float to, float alpha) {
        return from + (to - from) * alpha;
    }

    private static float lerpAngle(float from, float to, float alpha) {
        float delta = wrapDegrees(to - from);
        return from + delta * alpha;
    }

    private static float wrapDegrees(float value) {
        value %= 360.0F;
        if (value >= 180.0F) {
            value -= 360.0F;
        }
        if (value < -180.0F) {
            value += 360.0F;
        }
        return value;
    }
}