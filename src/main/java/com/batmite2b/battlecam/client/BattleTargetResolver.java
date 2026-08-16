package com.batmite2b.battlecam.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BattleTargetResolver {
    public BattleTargetResolver() {
    }

    public Targets resolve(Minecraft client) {
        return this.resolve(client, BattleCamClient.STATE.activeBattleId);
    }

    public Targets resolve(Minecraft client, String battleId) {
        if (client.level != null && client.player != null) {
            double px = client.player.getX();
            double py = client.player.getY();
            double pz = client.player.getZ();
            AABB box = new AABB(px - 64.0F, py - 24.0F, pz - 64.0F, px + 64.0F, py + 24.0F, pz + 64.0F);
            List<Entity> nearby = client.level.getEntities((Entity) null, box, (entity) -> entity != null && !entity.isSpectator() && isCobblemonPokemon(entity) && isBattling(entity) && ReflectionUtil.entityMatchesBattle(entity, battleId));
            nearby.sort(Comparator.comparingDouble((entity) -> client.player.distanceToSqr(entity)));
            if (nearby.size() == 1) {
                return this.resolveSingleRemaining((Entity) nearby.get(0), client.player.position());
            } else if (nearby.size() < 2) {
                return BattleTargetResolver.Targets.invalid();
            } else {
                return nearby.size() >= 4 ? this.resolveDoubles(nearby.subList(0, 4)) : this.resolveSingles((Entity) nearby.get(0), (Entity) nearby.get(1));
            }
        } else {
            return BattleTargetResolver.Targets.invalid();
        }
    }

    private Targets resolveSingles(Entity a, Entity b) {
        Vec3 left = anchor(a);
        Vec3 right = anchor(b);
        Vec3 center = left.add(right).scale(0.5F);
        Vec3 delta = right.subtract(left);
        Vec3 flat = new Vec3(delta.x, 0.0F, delta.z);
        if (flat.lengthSqr() < 1.0E-4) {
            return BattleTargetResolver.Targets.invalid();
        } else {
            Vec3 forward = flat.normalize();
            Vec3 perp = new Vec3(-forward.z, 0.0F, forward.x);
            return new Targets(left, right, center, forward, perp, left, left, right, right, left, right, false, false, true);
        }
    }

    private Targets resolveDoubles(List<Entity> entities) {
        List<Vec3> points = new ArrayList();

        for (Entity entity : entities) {
            points.add(anchor(entity));
        }

        Vec3 center = average(points);
        int bestI = 0;
        int bestJ = 1;
        double bestDist = -1.0F;

        for (int i = 0; i < points.size(); ++i) {
            for (int j = i + 1; j < points.size(); ++j) {
                double d = ((Vec3) points.get(i)).distanceToSqr((Vec3) points.get(j));
                if (d > bestDist) {
                    bestDist = d;
                    bestI = i;
                    bestJ = j;
                }
            }
        }

        Vec3 axisRaw = ((Vec3) points.get(bestJ)).subtract((Vec3) points.get(bestI));
        Vec3 axisFlat = new Vec3(axisRaw.x, 0.0F, axisRaw.z);
        if (axisFlat.lengthSqr() < 1.0E-4) {
            return BattleTargetResolver.Targets.invalid();
        } else {
            Vec3 forward = axisFlat.normalize();
            new Vec3(-forward.z, 0.0F, forward.x);
            points.sort(Comparator.comparingDouble((point) -> projection(point.subtract(center), forward)));
            Vec3 teamA1 = (Vec3) points.get(0);
            Vec3 teamA2 = (Vec3) points.get(1);
            Vec3 teamB1 = (Vec3) points.get(2);
            Vec3 teamB2 = (Vec3) points.get(3);
            Vec3 teamACenter = teamA1.add(teamA2).scale(0.5F);
            Vec3 teamBCenter = teamB1.add(teamB2).scale(0.5F);
            Vec3 overallCenter = teamACenter.add(teamBCenter).scale(0.5F);
            Vec3 fightAxis = teamBCenter.subtract(teamACenter);
            Vec3 fightAxisFlat = new Vec3(fightAxis.x, 0.0F, fightAxis.z);
            if (fightAxisFlat.lengthSqr() < 1.0E-4) {
                return BattleTargetResolver.Targets.invalid();
            } else {
                Vec3 correctedForward = fightAxisFlat.normalize();
                Vec3 correctedPerp = new Vec3(-correctedForward.z, 0.0F, correctedForward.x);
                return new Targets(teamACenter, teamBCenter, overallCenter, correctedForward, correctedPerp, teamA1, teamA2, teamB1, teamB2, teamACenter, teamBCenter, true, false, true);
            }
        }
    }

    private Targets resolveSingleRemaining(Entity entity, Vec3 playerPos) {
        Vec3 focus = anchor(entity);
        Vec3 playerToFocus = focus.subtract(playerPos);
        Vec3 flat = new Vec3(playerToFocus.x, 0.0F, playerToFocus.z);
        Vec3 forward = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : new Vec3(1.0F, 0.0F, 0.0F);
        Vec3 perp = new Vec3(-forward.z, 0.0F, forward.x);
        return new Targets(focus, focus, focus, forward, perp, focus, focus, focus, focus, focus, focus, false, true, true);
    }

    private static double projection(Vec3 a, Vec3 ontoUnit) {
        return a.x * ontoUnit.x + a.y * ontoUnit.y + a.z * ontoUnit.z;
    }

    private static Vec3 average(List<Vec3> points) {
        Vec3 sum = Vec3.ZERO;

        for (Vec3 point : points) {
            sum = sum.add(point);
        }

        return sum.scale(1.0F / (double) points.size());
    }

    private static boolean isCobblemonPokemon(Entity entity) {
        return entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity");
    }

    private static boolean isBattling(Entity entity) {
        try {
            Method method = entity.getClass().getMethod("isBattling");
            Object result = method.invoke(entity);
            if (result instanceof Boolean b) {
                return b;
            }
        } catch (Exception var5) {
        }

        try {
            Method method = entity.getClass().getMethod("getBattleId");
            Object result = method.invoke(entity);
            return result != null;
        } catch (Exception var4) {
            return false;
        }
    }

    private static Vec3 anchor(Entity entity) {
        return entity.position().add(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
    }

    public static record Targets(Vec3 left, Vec3 right, Vec3 center, Vec3 forward, Vec3 perp, Vec3 teamA1, Vec3 teamA2, Vec3 teamB1, Vec3 teamB2, Vec3 teamACenter, Vec3 teamBCenter, boolean doubles, boolean singleRemaining, boolean valid) {
        public static Targets invalid() {
            return new Targets(Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, false, false, false);
        }
    }
}