package com.batmite2b.battlecam.client;

import com.batmite2b.battlecam.client.BattleCamState.Mode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class BattleCameraDirector {
    private static final long SHOT_DURATION_MS = 8500L;
    private static final long TARGET_LOST_GRACE_MS = 2500L;
    private final List<String> singleShots = List.of("establish_wide", "left_angle", "duel_wide", "right_angle", "top_down");
    private final List<String> doubleShots = List.of("doubles_establish", "doubles_diagonal", "doubles_team_a", "doubles_team_b", "doubles_top");
    private final BattleTargetResolver targetResolver = new BattleTargetResolver();
    private final TrainerTargetResolver trainerTargetResolver = new TrainerTargetResolver();
    private int index = 0;
    private long shotStartMs = System.currentTimeMillis();
    private boolean lastDoubles = false;
    private long lastValidTargetsMs = 0L;
    private GimmickScene activeGimmickScene = null;
    private BattleActionScene activeActionScene = null;
    private final Map<UUID, Long> recentPokemonCryAt = new HashMap();
    private String activeBattleId = "";
    private boolean cutNextPose = false;

    public BattleCameraDirector() {
    }

    public void reset() {
        this.index = 0;
        this.shotStartMs = System.currentTimeMillis();
        this.lastDoubles = false;
        this.lastValidTargetsMs = 0L;
        this.activeGimmickScene = null;
        this.activeActionScene = null;
        this.recentPokemonCryAt.clear();
        this.activeBattleId = "";
        this.cutNextPose = true;
    }

    public void onPokemonCry(UUID entityUuid, UUID pokemonUuid) {
        long now = System.currentTimeMillis();
        if (entityUuid != null) {
            this.recentPokemonCryAt.put(entityUuid, now);
        }
        if (pokemonUuid != null) {
            this.recentPokemonCryAt.put(pokemonUuid, now);
        }
        if (this.activeGimmickScene != null) {
            this.activeGimmickScene.markCrySeen(entityUuid, pokemonUuid, now);
        }
    }

    private void applyRecentCryToScene(GimmickScene scene, long now) {
        if (scene != null && scene.kind() == GimmickKind.MEGA && scene.entityUuid() != null) {
            Iterator<Map.Entry<UUID, Long>> iterator = this.recentPokemonCryAt.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, Long> entry = (Map.Entry) iterator.next();
                if (now - (Long) entry.getValue() > 12000L) {
                    iterator.remove();
                }
            }
            Long cryAt = (Long) this.recentPokemonCryAt.get(scene.entityUuid());
            if (cryAt != null && now - cryAt <= 12000L) {
                scene.markCrySeen(scene.entityUuid(), (UUID) null, cryAt);
            }
        }
    }

    public void update(Minecraft client, BattleCamState state, BattleCameraRig rig) {
        this.activeBattleId = state.activeBattleId;
        BattleTargetResolver.Targets targets = this.targetResolver.resolve(client, state.activeBattleId);
        long now = System.currentTimeMillis();
        boolean cutThisPose = this.cutNextPose;
        this.cutNextPose = false;
        GimmickEvent queued = state.pollGimmickEvent();
        if (this.activeGimmickScene == null) {
            if (queued != null) {
                this.activeGimmickScene = GimmickScene.start(queued);
                this.applyRecentCryToScene(this.activeGimmickScene, now);
                state.markGimmickTriggeredNow(queued.kind());
                cutThisPose = true;
            }
        } else if (queued != null) {
            if (this.activeGimmickScene.canAbsorb(queued, now)) {
                this.activeGimmickScene.absorb(queued);
            } else {
                state.deferGimmickEvent(queued);
            }
        }

        if (this.activeGimmickScene != null) {
            if (this.updateGimmickScene(client, targets, rig, this.activeGimmickScene, now, cutThisPose)) {
                return;
            }
            this.activeGimmickScene = null;
            BattleCamClient.STATE.clearCinematicFocus();
            cutThisPose = true;
        }

        BattleActionEvent actionEvent = this.activeActionScene != null && this.activeActionScene.kind() == BattleActionKind.DAMAGE ? state.pollDamageEventGroup() : state.pollActionEvent();
        if (this.activeActionScene != null && this.activeActionScene.canExtend(actionEvent)) {
            this.activeActionScene.extend(actionEvent, now);
            actionEvent = null;
        }

        if (this.activeActionScene != null && shouldInterruptActionScene(this.activeActionScene, actionEvent)) {
            this.activeActionScene = BattleActionScene.start(actionEvent);
            actionEvent = null;
            cutThisPose = true;
        }

        if (this.activeActionScene == null && actionEvent != null) {
            this.activeActionScene = BattleActionScene.start(actionEvent);
            cutThisPose = true;
        }

        if (this.activeActionScene != null) {
            if (this.updateActionScene(client, targets, rig, this.activeActionScene, now, cutThisPose)) {
                return;
            }
            this.activeActionScene = null;
            BattleCamClient.STATE.clearCinematicFocus();
            cutThisPose = true;
        }

        BattleCamClient.STATE.clearCinematicFocus();
        if (!targets.valid()) {
            TrainerTargetResolver.Targets trainerTargets = this.trainerTargetResolver.resolve(client);
            if (trainerTargets.valid()) {
                CameraPose trainerPose = trainerTargets.duel() ? this.computeTrainerDuelPose(trainerTargets) : this.computeTrainerSinglePose(trainerTargets);
                rig.setDesired(trainerPose.pos(), trainerPose.yaw(), trainerPose.pitch(), trainerPose.fov(), cutThisPose);
            } else if (!rig.active || now - this.lastValidTargetsMs > 2500L) {
                rig.active = false;
            }
        } else {
            this.lastValidTargetsMs = now;
            if (targets.doubles() != this.lastDoubles) {
                this.lastDoubles = targets.doubles();
                this.index = 0;
                this.shotStartMs = now;
                cutThisPose = true;
            }

            if (state.mode == Mode.AUTO && now - this.shotStartMs >= 8500L) {
                this.nextShot();
                now = System.currentTimeMillis();
                cutThisPose = true;
            }

            float progress = clamp01((float) (now - this.shotStartMs) / 8500.0F);
            String shotId = this.getCurrentShotId();
            BattleFlags flags = this.resolveBattleFlags(client, state.activeBattleId);
            CameraPose pose = targets.singleRemaining() ? this.computeSingleRemainingPose(shotId, targets, progress) : (targets.doubles() ? this.computeDoublePose(shotId, targets, progress, flags) : this.computeSinglePose(shotId, targets, progress, flags));
            rig.setDesired(pose.pos(), pose.yaw(), pose.pitch(), pose.fov(), cutThisPose);
        }
    }

    private static boolean shouldInterruptActionScene(BattleActionScene activeScene, BattleActionEvent incoming) {
        if (incoming == null) {
            return false;
        } else {
            BattleActionKind activeKind = activeScene.kind();
            boolean var10000;
            switch (incoming.kind()) {
                case FAINT -> var10000 = activeKind != BattleActionKind.FAINT && activeKind != BattleActionKind.DAMAGE;
                case DAMAGE -> var10000 = activeKind == BattleActionKind.MOVE;
                case SWITCH -> var10000 = activeKind == BattleActionKind.SWITCH && incoming.entityUuid() != null && !incoming.entityUuid().equals(activeScene.entityUuid());
                case MOVE -> var10000 = false;
                default -> throw new MatchException((String) null, (Throwable) null);
            }
            return var10000;
        }
    }

    private boolean updateGimmickScene(Minecraft client, BattleTargetResolver.Targets targets, BattleCameraRig rig, GimmickScene scene, long now, boolean cut) {
        if (scene.isFinished(now)) {
            return false;
        } else {
            Entity focusEntity = scene.entityUuid() != null ? this.findBattleEntityByUuid(client, scene.entityUuid()) : null;
            GimmickFocus gimmickFocus;
            if (targets.valid()) {
                Vec3 center = targets.center();
                Vec3 forward = targets.forward();
                Vec3 focus;
                if (focusEntity != null) {
                    focus = anchor(focusEntity);
                } else if (client.player != null && BattleCamClient.STATE.context == BattleViewContext.OWN_BATTLE) {
                    double dl = client.player.distanceToSqr(targets.left().x, targets.left().y, targets.left().z);
                    double dr = client.player.distanceToSqr(targets.right().x, targets.right().y, targets.right().z);
                    focus = dl <= dr ? targets.left() : targets.right();
                } else {
                    focus = center;
                }

                Vec3 facingTarget = scene.kind() == GimmickKind.MEGA ? opposingTeamCenterFor(focus, targets) : center;
                gimmickFocus = focusEntity != null ? BattleCameraDirector.GimmickFocus.fromEntity(focusEntity, facingTarget, forward, scene.kind() == GimmickKind.MEGA) : BattleCameraDirector.GimmickFocus.fallback(focus, facingTarget, forward);
            } else {
                TrainerTargetResolver.Targets trainerTargets = this.trainerTargetResolver.resolve(client);
                if (trainerTargets.valid()) {
                    Vec3 center = trainerTargets.center();
                    Vec3 forward = trainerTargets.forward().lengthSqr() > 1.0E-4 ? trainerTargets.forward() : new Vec3(1.0F, 0.0F, 0.0F);
                    Vec3 focus = focusEntity != null ? anchor(focusEntity) : center;
                    gimmickFocus = focusEntity != null ? BattleCameraDirector.GimmickFocus.fromEntity(focusEntity, center, forward, scene.kind() == GimmickKind.MEGA) : BattleCameraDirector.GimmickFocus.fallback(focus, center, forward);
                } else {
                    if (client.player == null) {
                        return true;
                    }
                    Vec3 center = client.player.position().add(0.0F, 1.0F, 0.0F);
                    Vec3 forward = new Vec3(1.0F, 0.0F, 0.0F);
                    gimmickFocus = BattleCameraDirector.GimmickFocus.fallback(center, center.add(forward), forward);
                }
            }

            CameraPose pose = this.computeGimmickPose(scene.kind(), gimmickFocus, scene.progress(now), scene.postCryProgress(now));
            pose = scene.kind() == GimmickKind.MEGA ? this.adjustFrontalCinematicPoseForObstructions(client, pose, gimmickFocus.face()) : this.adjustCinematicPoseForObstructions(client, pose, gimmickFocus.face());
            BattleCamClient.STATE.setCinematicFocus(pose.pos(), gimmickFocus.face(), scene.entityUuid(), scene.kind() == GimmickKind.MEGA);
            rig.setDesired(pose.pos(), pose.yaw(), pose.pitch(), pose.fov(), cut);
            return true;
        }
    }

    private boolean updateActionScene(Minecraft client, BattleTargetResolver.Targets targets, BattleCameraRig rig, BattleActionScene scene, long now, boolean cut) {
        if (scene.isFinished(now)) {
            return false;
        } else {
            List<Entity> focusEntities = this.findBattleEntitiesByUuids(client, scene.entityUuids());
            if (!focusEntities.isEmpty() && targets.valid()) {
                Vec3 focus = scene.kind() == BattleActionKind.DAMAGE ? averageAnchor(focusEntities) : anchor((Entity) focusEntities.get(0));
                double focusRadius = horizontalRadius(focus, focusEntities);
                CameraPose var10000;
                switch (scene.kind()) {
                    case FAINT -> var10000 = this.computeFaintActionPose(focus, targets, scene.progress(now));
                    case DAMAGE -> var10000 = this.computeDamageActionPose(focus, targets, scene.progress(now), focusRadius);
                    case SWITCH -> var10000 = this.computeSwitchActionPose(focus, targets, scene.progress(now));
                    case MOVE -> var10000 = this.computeMoveActionPose(focus, targets, scene.progress(now));
                    default -> throw new MatchException((String) null, (Throwable) null);
                }

                CameraPose pose = var10000;
                pose = this.adjustCinematicPoseForObstructions(client, pose, focus);
                boolean hideDynamaxPokemon = scene.kind() == BattleActionKind.MOVE || scene.kind() == BattleActionKind.DAMAGE || scene.kind() == BattleActionKind.FAINT || scene.kind() == BattleActionKind.SWITCH;
                BattleCamClient.STATE.setCinematicFocus(pose.pos(), focus, scene.entityUuids(), false, hideDynamaxPokemon);
                rig.setDesired(pose.pos(), pose.yaw(), pose.pitch(), pose.fov(), cut);
                return true;
            } else {
                return false;
            }
        }
    }

    private CameraPose adjustCinematicPoseForObstructions(Minecraft client, CameraPose pose, Vec3 focus) {
        if (client.level != null && !this.hasClearSight(client, pose.pos(), focus)) {
            Vec3 offset = pose.pos().subtract(focus);
            Vec3 flatOffset = new Vec3(offset.x, 0.0F, offset.z);
            if (flatOffset.lengthSqr() < 1.0E-4) {
                return pose;
            } else {
                double[] angles = new double[]{35.0F, -35.0F, 70.0F, -70.0F, 110.0F, -110.0F, 155.0F, -155.0F};
                double[] heightOffsets = new double[]{0.0F, 1.2, -0.6, 2.0F};
                Vec3 best = null;
                double bestDistance = Double.MAX_VALUE;

                for (double heightOffset : heightOffsets) {
                    for (double angle : angles) {
                        Vec3 candidate = focus.add(rotateY(offset, angle)).add(0.0F, heightOffset, 0.0F);
                        if (this.isCameraSpotUsable(client, candidate) && this.hasClearSight(client, candidate, focus)) {
                            double distance = candidate.distanceToSqr(pose.pos());
                            if (distance < bestDistance) {
                                best = candidate;
                                bestDistance = distance;
                            }
                        }
                    }
                }

                if (best == null) {
                    Vec3 direction = offset.normalize();
                    double distance = offset.length();
                    double[] scales = new double[]{0.82, 0.68, 0.54, 0.42, 0.32};

                    for (double scale : scales) {
                        Vec3 candidate = focus.add(direction.scale(distance * scale));
                        if (this.isCameraSpotUsable(client, candidate) && this.hasClearSight(client, candidate, focus)) {
                            best = candidate;
                            break;
                        }
                    }
                }

                if (best == null) {
                    return pose;
                } else {
                    return this.buildPose(best, focus, pose.fov());
                }
            }
        } else {
            return pose;
        }
    }

    private CameraPose adjustFrontalCinematicPoseForObstructions(Minecraft client, CameraPose pose, Vec3 focus) {
        if (client.level != null && !this.hasClearSight(client, pose.pos(), focus)) {
            Vec3 offset = pose.pos().subtract(focus);
            if (offset.lengthSqr() < 1.0E-4) {
                return pose;
            } else {
                double distance = offset.length();
                Vec3 direction = offset.normalize();
                double[] heightOffsets = new double[]{0.45, 0.9, 1.35, -0.35};
                double[] scales = new double[]{0.9, 0.78, 0.66, 0.54, 1.12};

                for (double heightOffset : heightOffsets) {
                    for (double scale : scales) {
                        Vec3 candidate = focus.add(direction.scale(distance * scale)).add(0.0F, heightOffset, 0.0F);
                        if (this.isCameraSpotUsable(client, candidate) && this.hasClearSight(client, candidate, focus)) {
                            return this.buildPose(candidate, focus, pose.fov());
                        }
                    }
                }

                return pose;
            }
        } else {
            return pose;
        }
    }

    private static Vec3 rotateY(Vec3 vector, double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vec3(vector.x * cos - vector.z * sin, vector.y, vector.x * sin + vector.z * cos);
    }

    private boolean hasClearSight(Minecraft client, Vec3 from, Vec3 to) {
        if (client.level == null) {
            return true;
        } else {
            HitResult hit = client.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            } else {
                double totalDistance = from.distanceTo(to);
                double hitDistance = from.distanceTo(hit.getLocation());
                return hitDistance >= totalDistance - 0.35;
            }
        }
    }

    private boolean isCameraSpotUsable(Minecraft client, Vec3 pos) {
        if (client.level == null) {
            return true;
        } else {
            BlockPos blockPos = BlockPos.containing(pos);
            return client.level.getBlockState(blockPos).getCollisionShape(client.level, blockPos).isEmpty();
        }
    }

    private CameraPose computeMoveActionPose(Vec3 focus, BattleTargetResolver.Targets targets, float progress) {
        float eased = easeInOut(progress);
        Vec3 center = targets.center();
        Vec3 toCenter = new Vec3(center.x - focus.x, 0.0F, center.z - focus.z);
        Vec3 front = toCenter.lengthSqr() > 1.0E-4 ? toCenter.normalize() : targets.forward();
        Vec3 side = new Vec3(-front.z, 0.0F, front.x);
        double distance = lerp(5.0F, 3.9, eased);
        double sideOffset = lerp(1.2, 0.4, eased);
        double height = lerp(1.75F, 1.35, eased);
        Vec3 cameraPos = focus.add(front.scale(distance)).add(side.scale(sideOffset)).add(0.0F, height, 0.0F);
        Vec3 lookAt = focus.add(0.0F, 0.18, 0.0F);
        float fov = (float) lerp(58.0F, 47.0F, eased);
        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeDamageActionPose(Vec3 focus, BattleTargetResolver.Targets targets, float progress, double focusRadius) {
        float eased = easeOut(progress);
        Vec3 center = targets.center();
        Vec3 toBattleCenter = new Vec3(center.x - focus.x, 0.0F, center.z - focus.z);
        Vec3 front = toBattleCenter.lengthSqr() > 1.0E-4 ? toBattleCenter.normalize() : targets.forward();
        Vec3 side = new Vec3(-front.z, 0.0F, front.x);
        double impact = Math.sin((Math.min(progress, 0.55F) / 0.55F) * Math.PI) * 0.35;
        double groupSpace = Math.min(2.2, focusRadius * 0.65);
        double distance = lerp(4.1 + groupSpace, 5.4 + groupSpace, eased) - impact;
        double height = lerp(1.28, 1.85 + groupSpace * 0.18, eased);
        double sideOffset = focusRadius > 1.2 ? 0.15 : 0.55;
        Vec3 cameraPos = focus.add(front.scale(distance)).add(side.scale(sideOffset)).add(0.0F, height, 0.0F);
        Vec3 lookAt = focus.add(0.0F, 0.12, 0.0F);
        float fov = (float) lerp(43.0F + groupSpace * 4.0F, 58.0F + groupSpace * 4.0F, eased);
        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeFaintActionPose(Vec3 focus, BattleTargetResolver.Targets targets, float progress) {
        float eased = easeInOut(progress);
        Vec3 center = targets.center();
        Vec3 toBattleCenter = new Vec3(center.x - focus.x, 0.0F, center.z - focus.z);
        Vec3 front = toBattleCenter.lengthSqr() > 1.0E-4 ? toBattleCenter.normalize() : targets.forward();
        Vec3 side = new Vec3(-front.z, 0.0F, front.x);
        double distance = lerp(4.6, 6.2, eased);
        double height = lerp(1.25F, 2.15, eased);
        double sideDrift = lerp(0.45, 1.1, eased);
        Vec3 cameraPos = focus.add(front.scale(distance)).add(side.scale(sideDrift)).add(0.0F, height, 0.0F);
        Vec3 lookAt = focus.add(0.0F, lerp(0.18, -0.18, eased), 0.0F);
        float fov = (float) lerp(48.0F, 62.0F, eased);
        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeSwitchActionPose(Vec3 focus, BattleTargetResolver.Targets targets, float progress) {
        float eased = easeOut(progress);
        Vec3 opposing = opposingTeamCenterFor(focus, targets);
        Vec3 toOpposing = new Vec3(opposing.x - focus.x, 0.0F, opposing.z - focus.z);
        Vec3 front = toOpposing.lengthSqr() > 1.0E-4 ? toOpposing.normalize() : targets.forward();
        Vec3 side = new Vec3(-front.z, 0.0F, front.x);
        double introArc = Math.sin(eased * Math.PI) * 0.9;
        double distance = lerp(6.4, 4.4, eased);
        double sideOffset = lerp(1.8, 0.35, eased) + introArc;
        double height = lerp(2.45, 1.35, eased);
        Vec3 cameraPos = focus.add(front.scale(distance)).add(side.scale(sideOffset)).add(0.0F, height, 0.0F);
        Vec3 lookAt = focus.add(0.0F, 0.18, 0.0F);
        float fov = (float) lerp(68.0F, 48.0F, eased);
        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeGimmickPose(GimmickKind kind, GimmickFocus focus, float progress, float postCryProgress) {
        float eased = easeInOut(progress);
        Vec3 body = focus.body();
        Vec3 face = focus.face();
        Vec3 front = focus.front();
        Vec3 side = focus.side();
        double scale = focus.scale();
        Vec3 cameraPos;
        float fov;
        switch (kind) {
            case MEGA:
                return this.computeMegaRevealPoseFrontal(focus, postCryProgress);
            case ULTRA_BURST: {
                double pulse = Math.sin(progress * Math.PI * 3.0F) * 0.18 * scale;
                double distance = lerp(6.4, 3.5F, eased) * scale - pulse;
                double sideOffset = lerp(-2.4, 0.55, eased) * scale;
                double height = lerp(1.45, 0.05, eased) * scale;
                double orbit = Math.sin(eased * Math.PI) * 1.15 * scale;
                cameraPos = cameraAroundFace(focus, distance, sideOffset + orbit, height);
                fov = (float) lerp(72.0F, 40.0F, eased);
                break;
            }
            case TERA: {
                double sparkleBeat = Math.sin(progress * Math.PI * 4.0F) * 0.12 * scale;
                double distance = lerp(10.5F, 4.9, eased) * scale - sparkleBeat;
                double sideOffset = lerp(4.8, -0.45, eased) * scale;
                double height = lerp(3.4, 0.55, eased) * scale;
                double drift = Math.sin(eased * Math.PI) * 1.35 * scale;
                cameraPos = cameraAroundFace(focus, distance, sideOffset + drift, height);
                fov = (float) lerp(86.0F, 48.0F, eased);
                break;
            }
            case DYNAMAX: {
                double distance = lerp(12.5F, 8.4, eased) * scale;
                double sideOffset = lerp(3.8, 0.8, eased) * scale;
                double height = lerp(4.4, 1.65, eased) * scale;
                double arc = Math.sin(eased * Math.PI) * 1.7 * scale;
                cameraPos = cameraAroundFace(focus, distance + arc, sideOffset, height);
                fov = (float) lerp(92.0F, 58.0F, eased);
                break;
            }
            case FORM_CHANGE: {
                double distance = lerp(6.1, 3.8, eased) * scale;
                double sideOffset = lerp(-1.7, 0.25F, eased) * scale;
                double height = lerp(1.05, 0.08, eased) * scale;
                double orbit = Math.sin(eased * Math.PI) * 0.8 * scale;
                cameraPos = cameraAroundFace(focus, distance, sideOffset + orbit, height);
                fov = (float) lerp(70.0F, 46.0F, eased);
                break;
            }
            default:
                cameraPos = body.add(front.scale(5.4 * scale)).add(side.scale(0.9 * scale)).add(0.0F, 0.6 * scale, 0.0F);
                fov = 64.0F;
        }

        return this.buildPose(cameraPos, face, fov);
    }

    private CameraPose computeMegaRevealPoseFrontal(GimmickFocus focus, float postCryProgress) {
        double scale = focus.scale();
        float zoomOut = easeOut(postCryProgress);
        double frontalDistance = lerp(5.9, 6.55, zoomOut) * scale;
        double height = lerp(0.32, 0.42, zoomOut) * scale;
        float fov = (float) lerp(56.0F, 61.0F, zoomOut);
        Vec3 cameraPos = cameraAroundFace(focus, frontalDistance, 0.0F, height);
        return this.buildPose(cameraPos, focus.face(), fov);
    }

    private CameraPose computeTrainerDuelPose(TrainerTargetResolver.Targets t) {
        Vec3 center = t.center();
        Vec3 forward = t.forward().lengthSqr() > 1.0E-4 ? t.forward() : new Vec3(1.0F, 0.0F, 0.0F);
        Vec3 side = t.perp().lengthSqr() > 1.0E-4 ? t.perp() : new Vec3(0.0F, 0.0F, 1.0F);
        Vec3 cameraPos = center.add(side.scale(4.8)).add(forward.scale(0.8)).add(0.0F, 1.9, 0.0F);
        Vec3 lookAt = center.add(0.0F, 1.1, 0.0F);
        return this.buildPose(cameraPos, lookAt, 58.0F);
    }

    private CameraPose computeTrainerSinglePose(TrainerTargetResolver.Targets t) {
        Vec3 trainer = t.center();
        Vec3 cameraPos = trainer.add(2.2, 1.6, 2.2);
        Vec3 lookAt = trainer.add(0.0F, 0.9, 0.0F);
        return this.buildPose(cameraPos, lookAt, 52.0F);
    }

    private CameraPose computeSinglePose(String shotId, BattleTargetResolver.Targets t, float progress, BattleFlags flags) {
        if (flags.hasDynamax) {
            return this.computeSingleDynamaxPose(shotId, t, progress);
        } else {
            Vec3 center = t.center();
            Vec3 left = t.left();
            Vec3 right = t.right();
            Vec3 side = t.perp();
            Vec3 forward = t.forward();
            float eased = easeInOut(progress);
            Vec3 cameraPos;
            Vec3 lookAt;
            float fov;
            switch (shotId) {
                case "duel_wide":
                    double distance = lerp(7.8, 6.0F, eased);
                    double height = lerp(3.4, 2.8, eased);
                    double drift = lerp(-1.5F, 1.5F, eased);
                    cameraPos = center.add(side.scale(-distance)).add(forward.scale(drift)).add(0.0F, height, 0.0F);
                    lookAt = center.add(0.0F, 0.35, 0.0F);
                    fov = (float) lerp(70.0F, 61.0F, eased);
                    break;
                case "left_angle":
                    double sideOffset = lerp(3.6, 2.4, eased);
                    double backOffset = lerp(-2.2, -1.0F, eased);
                    double rise = lerp(1.45, 1.15, eased);
                    double orbit = Math.sin(eased * Math.PI) * 0.9;
                    cameraPos = left.add(side.scale(sideOffset)).add(forward.scale(backOffset + orbit)).add(0.0F, rise, 0.0F);
                    lookAt = right.add(0.0F, 0.25F, 0.0F);
                    fov = (float) lerp(64.0F, 54.0F, eased);
                    break;
                case "right_angle":
                    double sideOffset2 = lerp(-3.6, -2.4, eased);
                    double backOffset2 = lerp(2.2, 1.0F, eased);
                    double rise2 = lerp(1.45, 1.15, eased);
                    double orbit2 = Math.sin(eased * Math.PI) * 0.9;
                    cameraPos = right.add(side.scale(sideOffset2)).add(forward.scale(backOffset2 - orbit2)).add(0.0F, rise2, 0.0F);
                    lookAt = left.add(0.0F, 0.25F, 0.0F);
                    fov = (float) lerp(64.0F, 54.0F, eased);
                    break;
                case "top_down":
                    double height2 = lerp(9.4, 7.8, eased);
                    double drift2 = Math.sin(eased * Math.PI) * 1.0F;
                    cameraPos = center.add(side.scale(drift2)).add(0.0F, height2, 0.01);
                    lookAt = center.add(0.0F, 0.12, 0.0F);
                    fov = (float) lerp(72.0F, 66.0F, eased);
                    break;
                case "establish_wide":
                    double distance2 = lerp(9.0F, 6.8, eased);
                    double height3 = lerp(4.2, 3.1, eased);
                    double arc = Math.sin(eased * Math.PI) * 1.4;
                    cameraPos = center.add(side.scale(distance2)).add(forward.scale(arc)).add(0.0F, height3, 0.0F);
                    lookAt = center.add(0.0F, 0.35, 0.0F);
                    fov = (float) lerp(76.0F, 64.0F, eased);
                    break;
                default:
                    cameraPos = center.add(side.scale(7.5F)).add(0.0F, 3.4, 0.0F);
                    lookAt = center.add(0.0F, 0.35, 0.0F);
                    fov = 68.0F;
            }

            return this.buildPose(cameraPos, lookAt, fov);
        }
    }

    private CameraPose computeSingleRemainingPose(String shotId, BattleTargetResolver.Targets t, float progress) {
        Vec3 focus = t.center();
        Vec3 forward = t.forward().lengthSqr() > 1.0E-4 ? t.forward() : new Vec3(1.0F, 0.0F, 0.0F);
        Vec3 side = t.perp().lengthSqr() > 1.0E-4 ? t.perp() : new Vec3(0.0F, 0.0F, 1.0F);
        float eased = easeInOut(progress);
        Vec3 cameraPos;
        float fov;
        switch (shotId) {
            case "top_down":
                double drift = Math.sin(eased * Math.PI) * 1.0F;
                cameraPos = focus.add(side.scale(drift)).add(forward.scale(0.4)).add(0.0F, 7.0F, 0.01);
                fov = (float) lerp(66.0F, 60.0F, eased);
                break;
            case "left_angle":
                double distance = lerp(4.8, 4.0F, eased);
                double sideOffset = lerp(2.8, 1.8, eased);
                cameraPos = focus.add(forward.scale(distance)).add(side.scale(sideOffset)).add(0.0F, 1.35, 0.0F);
                fov = (float) lerp(56.0F, 48.0F, eased);
                break;
            case "right_angle":
                double distance2 = lerp(4.8, 4.0F, eased);
                double sideOffset2 = lerp(-2.8, -1.8, eased);
                cameraPos = focus.add(forward.scale(distance2)).add(side.scale(sideOffset2)).add(0.0F, 1.35, 0.0F);
                fov = (float) lerp(56.0F, 48.0F, eased);
                break;
            case "duel_wide":
                double distance3 = lerp(6.2, 5.2, eased);
                double drift2 = lerp(-0.8, 0.8, eased);
                cameraPos = focus.add(forward.scale(distance3)).add(side.scale(drift2)).add(0.0F, 2.25F, 0.0F);
                fov = (float) lerp(62.0F, 54.0F, eased);
                break;
            default:
                double distance4 = lerp(6.8, 5.6, eased);
                double sideOffset3 = Math.sin(eased * Math.PI) * 1.15;
                cameraPos = focus.add(forward.scale(distance4)).add(side.scale(sideOffset3)).add(0.0F, 2.6, 0.0F);
                fov = (float) lerp(68.0F, 58.0F, eased);
        }

        Vec3 lookAt = focus.add(0.0F, 0.12, 0.0F);
        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeSingleDynamaxPose(String shotId, BattleTargetResolver.Targets t, float progress) {
        Vec3 center = t.center();
        Vec3 left = t.left();
        Vec3 right = t.right();
        Vec3 side = t.perp();
        Vec3 forward = t.forward();
        float eased = easeInOut(progress);
        Vec3 cameraPos;
        Vec3 lookAt;
        float fov;
        switch (shotId) {
            case "left_angle":
                cameraPos = left.add(side.scale(6.6)).add(forward.scale(-2.4 + Math.sin(eased * Math.PI) * 1.0F)).add(0.0F, 3.2, 0.0F);
                lookAt = right.add(0.0F, 0.9, 0.0F);
                fov = (float) lerp(80.0F, 68.0F, eased);
                break;
            case "right_angle":
                cameraPos = right.add(side.scale(-6.6)).add(forward.scale(2.4 - Math.sin(eased * Math.PI) * 1.0F)).add(0.0F, 3.2, 0.0F);
                lookAt = left.add(0.0F, 0.9, 0.0F);
                fov = (float) lerp(80.0F, 68.0F, eased);
                break;
            case "top_down":
                cameraPos = center.add(side.scale(Math.sin(eased * Math.PI) * 1.6)).add(0.0F, 13.0F, 0.01);
                lookAt = center.add(0.0F, 0.75F, 0.0F);
                fov = (float) lerp(84.0F, 76.0F, eased);
                break;
            case "duel_wide":
                cameraPos = center.add(side.scale(-12.0F)).add(forward.scale(lerp(-2.0F, 2.0F, eased))).add(0.0F, 5.0F, 0.0F);
                lookAt = center.add(0.0F, 0.8, 0.0F);
                fov = (float) lerp(86.0F, 74.0F, eased);
                break;
            case "establish_wide":
                cameraPos = center.add(side.scale(13.5F)).add(forward.scale(Math.sin(eased * Math.PI) * 2.2)).add(0.0F, 5.8, 0.0F);
                lookAt = center.add(0.0F, 0.85, 0.0F);
                fov = (float) lerp(90.0F, 76.0F, eased);
                break;
            default:
                cameraPos = center.add(side.scale(13.5F)).add(forward.scale(Math.sin(eased * Math.PI) * 2.2)).add(0.0F, 5.8, 0.0F);
                lookAt = center.add(0.0F, 0.85, 0.0F);
                fov = 80.0F;
        }

        return this.buildPose(cameraPos, lookAt, fov);
    }

    private CameraPose computeDoublePose(String shotId, BattleTargetResolver.Targets t, float progress, BattleFlags flags) {
        if (flags.hasDynamax) {
            return this.computeDoubleDynamaxPose(shotId, t, progress);
        } else {
            Vec3 center = t.center();
            Vec3 teamA = t.teamACenter();
            Vec3 teamB = t.teamBCenter();
            Vec3 side = t.perp();
            Vec3 forward = t.forward();
            float eased = easeInOut(progress);
            Vec3 cameraPos;
            Vec3 lookAt;
            float fov;
            switch (shotId) {
                case "doubles_diagonal":
                    double distance = lerp(10.0F, 8.0F, eased);
                    double height = lerp(4.4, 3.2, eased);
                    double arc = Math.sin(eased * Math.PI) * 2.0F;
                    cameraPos = center.add(side.scale(distance)).add(forward.scale(-4.0F + arc)).add(0.0F, height, 0.0F);
                    lookAt = center.add(0.0F, 0.32, 0.0F);
                    fov = (float) lerp(78.0F, 68.0F, eased);
                    break;
                case "doubles_team_a":
                    double sideOffset = lerp(5.0F, 3.3, eased);
                    double backOffset = lerp(-3.0F, -1.5F, eased);
                    double height2 = lerp(2.3, 1.7, eased);
                    double push = Math.sin(eased * Math.PI) * 0.8;
                    cameraPos = teamA.add(side.scale(sideOffset)).add(forward.scale(backOffset + push)).add(0.0F, height2, 0.0F);
                    lookAt = teamB.add(0.0F, 0.28, 0.0F);
                    fov = (float) lerp(66.0F, 56.0F, eased);
                    break;
                case "doubles_team_b":
                    double sideOffset2 = lerp(-5.0F, -3.3, eased);
                    double backOffset2 = lerp(3.0F, 1.5F, eased);
                    double height3 = lerp(2.3, 1.7, eased);
                    double push2 = Math.sin(eased * Math.PI) * 0.8;
                    cameraPos = teamB.add(side.scale(sideOffset2)).add(forward.scale(backOffset2 - push2)).add(0.0F, height3, 0.0F);
                    lookAt = teamA.add(0.0F, 0.28, 0.0F);
                    fov = (float) lerp(66.0F, 56.0F, eased);
                    break;
                case "doubles_top":
                    double height4 = lerp(11.0F, 9.0F, eased);
                    double drift = Math.sin(eased * Math.PI) * 1.4;
                    cameraPos = center.add(side.scale(drift)).add(0.0F, height4, 0.01);
                    lookAt = center.add(0.0F, 0.14, 0.0F);
                    fov = (float) lerp(74.0F, 68.0F, eased);
                    break;
                case "doubles_establish":
                    double distance2 = lerp(11.5F, 8.8, eased);
                    double height5 = lerp(4.8, 3.6, eased);
                    double arc2 = Math.sin(eased * Math.PI) * 2.2;
                    cameraPos = center.add(side.scale(distance2)).add(forward.scale(arc2)).add(0.0F, height5, 0.0F);
                    lookAt = center.add(0.0F, 0.32, 0.0F);
                    fov = (float) lerp(80.0F, 69.0F, eased);
                    break;
                default:
                    cameraPos = center.add(side.scale(10.0F)).add(0.0F, 4.0F, 0.0F);
                    lookAt = center.add(0.0F, 0.32, 0.0F);
                    fov = 70.0F;
            }

            return this.buildPose(cameraPos, lookAt, fov);
        }
    }

    private CameraPose computeDoubleDynamaxPose(String shotId, BattleTargetResolver.Targets t, float progress) {
        Vec3 center = t.center();
        Vec3 teamA = t.teamACenter();
        Vec3 teamB = t.teamBCenter();
        Vec3 side = t.perp();
        Vec3 forward = t.forward();
        float eased = easeInOut(progress);
        Vec3 cameraPos;
        Vec3 lookAt;
        float fov;
        switch (shotId) {
            case "doubles_team_a":
                cameraPos = teamA.add(side.scale(8.0F)).add(forward.scale(-4.2 + Math.sin(eased * Math.PI) * 1.0F)).add(0.0F, 4.0F, 0.0F);
                lookAt = teamB.add(0.0F, 0.85, 0.0F);
                fov = (float) lerp(82.0F, 70.0F, eased);
                break;
            case "doubles_team_b":
                cameraPos = teamB.add(side.scale(-8.0F)).add(forward.scale(4.2 - Math.sin(eased * Math.PI) * 1.0F)).add(0.0F, 4.0F, 0.0F);
                lookAt = teamA.add(0.0F, 0.85, 0.0F);
                fov = (float) lerp(82.0F, 70.0F, eased);
                break;
            case "doubles_top":
                cameraPos = center.add(side.scale(Math.sin(eased * Math.PI) * 1.8)).add(0.0F, 15.0F, 0.01);
                lookAt = center.add(0.0F, 0.75F, 0.0F);
                fov = (float) lerp(88.0F, 78.0F, eased);
                break;
            case "doubles_diagonal":
                cameraPos = center.add(side.scale(15.0F)).add(forward.scale(-5.5F + Math.sin(eased * Math.PI) * 2.8)).add(0.0F, 6.0F, 0.0F);
                lookAt = center.add(0.0F, 0.85, 0.0F);
                fov = (float) lerp(90.0F, 78.0F, eased);
                break;
            case "doubles_establish":
                cameraPos = center.add(side.scale(16.5F)).add(forward.scale(Math.sin(eased * Math.PI) * 3.0F)).add(0.0F, 6.8, 0.0F);
                lookAt = center.add(0.0F, 0.9, 0.0F);
                fov = (float) lerp(94.0F, 80.0F, eased);
                break;
            default:
                cameraPos = center.add(side.scale(16.5F)).add(forward.scale(Math.sin(eased * Math.PI) * 3.0F)).add(0.0F, 6.8, 0.0F);
                lookAt = center.add(0.0F, 0.9, 0.0F);
                fov = 82.0F;
        }

        return this.buildPose(cameraPos, lookAt, fov);
    }

    private BattleFlags resolveBattleFlags(Minecraft client, String battleId) {
        if (client.level != null && client.player != null) {
            AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
            List<Entity> entities = client.level.getEntities((Entity) null, box, (entityx) -> entityx != null && !entityx.isSpectator() && isBattlePokemon(entityx) && ReflectionUtil.entityMatchesBattle(entityx, battleId));
            boolean hasDynamax = false;
            boolean hasTera = false;

            for (Entity entity : entities) {
                PokemonVisualSnapshot snapshot = PokemonVisualSnapshot.from(entity);
                if (snapshot.dynamaxLike()) {
                    hasDynamax = true;
                }
                if (snapshot.teraLike()) {
                    hasTera = true;
                }
            }

            return new BattleFlags(hasDynamax, hasTera);
        } else {
            return new BattleFlags(false, false);
        }
    }

    private Entity findBattleEntityByUuid(Minecraft client, UUID uuid) {
        if (client.level != null && client.player != null) {
            AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
            List<Entity> entities = client.level.getEntities((Entity) null, box, (entity) -> entity != null && !entity.isSpectator() && ReflectionUtil.entityMatchesEntityOrPokemonUuid(entity, uuid) && ReflectionUtil.entityMatchesBattle(entity, this.activeBattleId));
            return entities.isEmpty() ? null : (Entity) entities.get(0);
        } else {
            return null;
        }
    }

    private List<Entity> findBattleEntitiesByUuids(Minecraft client, List<UUID> uuids) {
        if (client.level != null && client.player != null && uuids != null && !uuids.isEmpty()) {
            AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
            ArrayList<Entity> matched = new ArrayList();

            for (UUID uuid : uuids) {
                List<Entity> entities = client.level.getEntities((Entity) null, box, (entity) -> entity != null && !entity.isSpectator() && ReflectionUtil.entityMatchesEntityOrPokemonUuid(entity, uuid) && ReflectionUtil.entityMatchesBattle(entity, this.activeBattleId));
                if (!entities.isEmpty() && !matched.contains(entities.get(0))) {
                    matched.add((Entity) entities.get(0));
                }
            }

            return List.copyOf(matched);
        } else {
            return List.of();
        }
    }

    private static boolean isBattlePokemon(Entity entity) {
        if (!entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity")) {
            return false;
        } else {
            Object battleId = ReflectionUtil.invokeNoArg(entity, new String[]{"getBattleId"});
            if (battleId != null) {
                return true;
            } else {
                Object battling = ReflectionUtil.invokeNoArg(entity, new String[]{"isBattling"});
                boolean var10000;
                if (battling instanceof Boolean) {
                    Boolean b = (Boolean) battling;
                    if (b) {
                        var10000 = true;
                        return var10000;
                    }
                }
                var10000 = false;
                return var10000;
            }
        }
    }

    private static Vec3 anchor(Entity entity) {
        return entity.position().add(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
    }

    private static Vec3 averageAnchor(List<Entity> entities) {
        if (entities.isEmpty()) {
            return Vec3.ZERO;
        } else {
            Vec3 sum = Vec3.ZERO;
            for (Entity entity : entities) {
                sum = sum.add(anchor(entity));
            }
            return sum.scale(1.0F / (double) entities.size());
        }
    }

    private static double horizontalRadius(Vec3 focus, List<Entity> entities) {
        double radius = 0.0F;
        for (Entity entity : entities) {
            Vec3 anchor = anchor(entity);
            double dx = anchor.x - focus.x;
            double dz = anchor.z - focus.z;
            double distance = Math.sqrt(dx * dx + dz * dz) + entity.getBbWidth() * 0.5F;
            radius = Math.max(radius, distance);
        }
        return radius;
    }

    private static Vec3 opposingTeamCenterFor(Vec3 focus, BattleTargetResolver.Targets targets) {
        if (targets != null && targets.valid()) {
            double distanceToTeamA = horizontalDistanceSquared(focus, targets.teamACenter());
            double distanceToTeamB = horizontalDistanceSquared(focus, targets.teamBCenter());
            return distanceToTeamA <= distanceToTeamB ? targets.teamBCenter() : targets.teamACenter();
        } else {
            return focus;
        }
    }

    private static double horizontalDistanceSquared(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private static Vec3 cameraAroundFace(GimmickFocus focus, double frontDistance, double sideOffset, double heightOffset) {
        return focus.face().add(focus.front().scale(frontDistance)).add(focus.side().scale(sideOffset)).add(0.0F, heightOffset, 0.0F);
    }

    private CameraPose buildPose(Vec3 cameraPos, Vec3 lookAt, float fov) {
        float yaw = lookYaw(cameraPos, lookAt);
        float pitch = lookPitch(cameraPos, lookAt);
        return new CameraPose(cameraPos, yaw, pitch, fov);
    }

    private static float lookYaw(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        return (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0F);
    }

    private static float lookPitch(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        return (float) (-Math.toDegrees(Math.atan2(d.y, horizontal)));
    }

    private static double lerp(double a, double b, float t) {
        return a + (b - a) * (double) t;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static float easeInOut(float t) {
        return (float) (0.5F - 0.5F * Math.cos(Math.PI * t));
    }

    private static float easeOut(float t) {
        return (float) (1.0F - Math.pow(1.0F - t, 3.0F));
    }

    public void nextShot() {
        this.index = (this.index + 1) % this.getCurrentShotList().size();
        this.shotStartMs = System.currentTimeMillis();
        this.cutNextPose = true;
    }

    public void previousShot() {
        --this.index;
        if (this.index < 0) {
            this.index = this.getCurrentShotList().size() - 1;
        }
        this.shotStartMs = System.currentTimeMillis();
        this.cutNextPose = true;
    }

    public String getCurrentShotId() {
        if (this.activeGimmickScene != null) {
            return "gimmick_" + this.activeGimmickScene.kind().name().toLowerCase();
        } else if (this.activeActionScene != null) {
            return "action_" + this.activeActionScene.kind().name().toLowerCase();
        } else {
            List<String> shots = this.getCurrentShotList();
            if (this.index >= shots.size()) {
                this.index = 0;
            }
            return (String) shots.get(this.index);
        }
    }

    private List<String> getCurrentShotList() {
        return this.lastDoubles ? this.doubleShots : this.singleShots;
    }

    private static record GimmickFocus(Vec3 body, Vec3 face, Vec3 front, Vec3 side, double scale) {
        private static GimmickFocus fromEntity(Entity entity, Vec3 battleCenter, Vec3 fallbackForward, boolean strictEntityFront) {
            Vec3 body = entity.getBoundingBox().getCenter();
            Vec3 toCenter = horizontalDirection(battleCenter.subtract(body));
            Vec3 front = strictEntityFront ? toCenter : horizontalFacing(entity);
            if (front.lengthSqr() < 1.0E-4) {
                front = fallbackForward.lengthSqr() > 1.0E-4 ? fallbackForward.normalize() : new Vec3(1.0F, 0.0F, 0.0F);
            }

            if (!strictEntityFront && toCenter.lengthSqr() > 1.0E-4 && front.dot(toCenter) < 0.0F) {
                front = front.scale(-1.0);
            }

            Vec3 side = new Vec3(-front.z, 0.0F, front.x);
            double scale = Math.max(0.68, Math.min(3.6, Math.max(entity.getBbWidth() / 1.1, entity.getBbHeight() / 1.6)));
            double faceForward = Math.max(0.12, Math.min(1.4, entity.getBbWidth() * 0.32));
            Vec3 face = (new Vec3(body.x, entity.getY() + entity.getBbHeight() * 0.62, body.z)).add(front.scale(faceForward));
            return new GimmickFocus(body, face, front, side, scale);
        }

        private static GimmickFocus fallback(Vec3 body, Vec3 battleCenter, Vec3 fallbackForward) {
            Vec3 front = horizontalDirection(battleCenter.subtract(body));
            if (front.lengthSqr() < 1.0E-4) {
                front = fallbackForward.lengthSqr() > 1.0E-4 ? fallbackForward.normalize() : new Vec3(1.0F, 0.0F, 0.0F);
            }

            Vec3 side = new Vec3(-front.z, 0.0F, front.x);
            return new GimmickFocus(body, body.add(0.0F, 0.25F, 0.0F), front, side, 1.0F);
        }

        private static Vec3 horizontalFacing(Entity entity) {
            double yaw = Math.toRadians(entity.getYRot());
            return (new Vec3(-Math.sin(yaw), 0.0F, Math.cos(yaw))).normalize();
        }

        private static Vec3 horizontalDirection(Vec3 direction) {
            Vec3 horizontal = new Vec3(direction.x, 0.0F, direction.z);
            return horizontal.lengthSqr() > 1.0E-4 ? horizontal.normalize() : Vec3.ZERO;
        }
    }

    private static record BattleFlags(boolean hasDynamax, boolean hasTera) {
    }
}