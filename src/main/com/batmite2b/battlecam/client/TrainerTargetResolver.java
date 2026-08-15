package com.batmite2b.battlecam.client;

import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TrainerTargetResolver {
    public TrainerTargetResolver() {
    }

    public Targets resolve(Minecraft client) {
        if (client.level != null && client.player != null) {
            double px = client.player.getX();
            double py = client.player.getY();
            double pz = client.player.getZ();
            AABB box = new AABB(px - 64.0F, py - 24.0F, pz - 64.0F, px + 64.0F, py + 24.0F, pz + 64.0F);
            List<AbstractClientPlayer> players = client.level.getEntitiesOfClass(AbstractClientPlayer.class, box, (entity) -> entity != null && !entity.isSpectator() && entity != client.player);
            players.sort(Comparator.comparingDouble((entity) -> client.player.distanceToSqr(entity)));
            if (players.isEmpty()) {
                return TrainerTargetResolver.Targets.invalid();
            } else if (players.size() == 1) {
                Vec3 p = anchor((Entity) players.get(0));
                return new Targets(p, p, p, Vec3.ZERO, Vec3.ZERO, false, true);
            } else {
                AbstractClientPlayer a = (AbstractClientPlayer) players.get(0);
                AbstractClientPlayer b = (AbstractClientPlayer) players.get(1);
                Vec3 left = anchor(a);
                Vec3 right = anchor(b);
                Vec3 center = left.add(right).scale(0.5F);
                Vec3 delta = right.subtract(left);
                Vec3 flat = new Vec3(delta.x, 0.0F, delta.z);
                if (flat.lengthSqr() < 1.0E-4) {
                    return new Targets(left, right, center, Vec3.ZERO, Vec3.ZERO, true, true);
                } else {
                    Vec3 forward = flat.normalize();
                    Vec3 perp = new Vec3(-forward.z, 0.0F, forward.x);
                    return new Targets(left, right, center, forward, perp, true, true);
                }
            }
        } else {
            return TrainerTargetResolver.Targets.invalid();
        }
    }

    private static Vec3 anchor(Entity entity) {
        return entity.position().add(0.0F, entity.getBbHeight() * 0.85, 0.0F);
    }

    public static record Targets(Vec3 left, Vec3 right, Vec3 center, Vec3 forward, Vec3 perp, boolean duel, boolean valid) {
        public static Targets invalid() {
            return new Targets(Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, false, false);
        }
    }
}