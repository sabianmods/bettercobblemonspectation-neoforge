package com.batmite2b.battlecam.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class BattleCamState {
    public BattleViewContext context;
    public String activeBattleId;
    public Mode mode;
    public String activeShotId;
    public boolean showOwnBody;
    private boolean ownBattleUiSeen;
    private boolean ownBattleCameraPaused;
    private Vec3 cinematicCameraPos;
    private Vec3 cinematicFocusPos;
    private Set<UUID> cinematicFocusUuids;
    private boolean cinematicHideBattlePokemon;
    private boolean cinematicHideDynamaxPokemon;
    private final ArrayDeque<GimmickEvent> gimmickQueue;
    private final ArrayDeque<BattleActionEvent> actionQueue;
    private long lastMegaAt;
    private long lastUltraAt;
    private long lastTeraAt;
    private long lastDynamaxAt;
    private long lastFormChangeAt;
    private String lastQueuedGimmickKey;
    private long lastQueuedGimmickAt;
    private String lastQueuedActionKey;
    private long lastQueuedActionAt;
    public final BattleCameraRig rig;
    private final BattleCameraDirector director;

    public BattleCamState() {
        this.context = BattleViewContext.NONE;
        this.activeBattleId = "";
        this.mode = BattleCamClient.CONFIG.defaultMode;
        this.activeShotId = "establish_wide";
        this.showOwnBody = true;
        this.ownBattleUiSeen = false;
        this.ownBattleCameraPaused = false;
        this.cinematicCameraPos = null;
        this.cinematicFocusPos = null;
        this.cinematicFocusUuids = Set.of();
        this.cinematicHideBattlePokemon = false;
        this.cinematicHideDynamaxPokemon = false;
        this.gimmickQueue = new ArrayDeque();
        this.actionQueue = new ArrayDeque();
        this.lastMegaAt = 0L;
        this.lastUltraAt = 0L;
        this.lastTeraAt = 0L;
        this.lastDynamaxAt = 0L;
        this.lastFormChangeAt = 0L;
        this.lastQueuedGimmickKey = "";
        this.lastQueuedGimmickAt = 0L;
        this.lastQueuedActionKey = "";
        this.lastQueuedActionAt = 0L;
        this.rig = new BattleCameraRig();
        this.director = new BattleCameraDirector();
    }

    public void setContext(BattleViewContext newContext) {
        this.setContext(newContext, "");
    }

    public void setContext(BattleViewContext newContext, String newBattleId) {
        String normalizedBattleId = ReflectionUtil.normalizedValue(newBattleId);
        if (this.context != newContext || !this.activeBattleId.equals(normalizedBattleId)) {
            this.context = newContext;
            this.activeBattleId = newContext == BattleViewContext.NONE ? "" : normalizedBattleId;
            this.director.reset();
            this.rig.reset();
            this.gimmickQueue.clear();
            this.actionQueue.clear();
            this.clearCinematicFocus();
            this.ownBattleUiSeen = false;
            this.ownBattleCameraPaused = false;
            this.activeShotId = this.director.getCurrentShotId();
            this.lastMegaAt = 0L;
            this.lastUltraAt = 0L;
            this.lastTeraAt = 0L;
            this.lastDynamaxAt = 0L;
            this.lastFormChangeAt = 0L;
            this.lastQueuedGimmickKey = "";
            this.lastQueuedGimmickAt = 0L;
            this.lastQueuedActionKey = "";
            this.lastQueuedActionAt = 0L;
            switch (newContext) {
                case NONE:
                    this.mode = BattleCamClient.CONFIG.defaultModeFor(newContext);
                    this.showOwnBody = true;
                    break;
                case SPECTATING:
                    this.mode = BattleCamClient.CONFIG.defaultModeFor(newContext);
                    this.showOwnBody = true;
                    break;
                case OWN_BATTLE:
                    this.mode = BattleCamClient.CONFIG.defaultModeFor(newContext);
                    this.showOwnBody = true;
            }
        }
    }

    public void tick(Minecraft client) {
        if (this.isBattleContextActive() && this.mode != BattleCamState.Mode.OFF && !this.isCameraTemporarilyPaused()) {
            this.director.update(client, this, this.rig);
            this.activeShotId = this.director.getCurrentShotId();
        } else {
            this.rig.active = false;
        }
    }

    public void updateOwnBattleUiPause(boolean battleScreenOpen) {
        if (this.context == BattleViewContext.OWN_BATTLE && BattleCamClient.CONFIG.pauseOwnBattleCameraWhenBattleUiCloses) {
            if (battleScreenOpen) {
                this.ownBattleUiSeen = true;
                this.ownBattleCameraPaused = false;
            } else {
                this.ownBattleCameraPaused = this.ownBattleUiSeen;
            }
        } else {
            this.ownBattleUiSeen = false;
            this.ownBattleCameraPaused = false;
        }
    }

    public boolean isCameraTemporarilyPaused() {
        return this.ownBattleCameraPaused;
    }

    public boolean isBattleContextActive() {
        return this.context != BattleViewContext.NONE;
    }

    public boolean shouldOverrideCamera() {
        return this.isBattleContextActive() && this.mode != BattleCamState.Mode.OFF && !this.isCameraTemporarilyPaused() && this.rig.active;
    }

    public boolean shouldShowHud() {
        return this.isBattleContextActive() && this.mode != BattleCamState.Mode.OFF && !this.isCameraTemporarilyPaused();
    }

    public boolean shouldHideOwnBody() {
        return this.context == BattleViewContext.OWN_BATTLE && this.shouldOverrideCamera() && !this.showOwnBody;
    }

    public void cycleMode() {
        Mode var10001;
        switch (this.mode.ordinal()) {
            case 0 -> var10001 = BattleCamState.Mode.AUTO;
            case 1 -> var10001 = BattleCamState.Mode.MANUAL;
            case 2 -> var10001 = BattleCamState.Mode.OFF;
            default -> throw new MatchException((String) null, (Throwable) null);
        }
        this.mode = var10001;
    }

    public void toggleOwnBody() {
        if (this.context == BattleViewContext.OWN_BATTLE) {
            this.showOwnBody = !this.showOwnBody;
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                client.player.displayClientMessage(Component.literal(this.showOwnBody ? "BattleCam body view: ON" : "BattleCam body view: OFF"), true);
            }
        }
    }

    public void nextShot() {
        this.director.nextShot();
        this.activeShotId = this.director.getCurrentShotId();
    }

    public void previousShot() {
        this.director.previousShot();
        this.activeShotId = this.director.getCurrentShotId();
    }

    public void enqueueGimmickEvent(GimmickEvent event) {
        if (this.isBattleContextActive()) {
            long now = System.currentTimeMillis();
            String key = event.kind().name();
            if (event.entityUuid() != null) {
                key = key + "|" + String.valueOf(event.entityUuid());
            }
            if (!key.equals(this.lastQueuedGimmickKey) || now - this.lastQueuedGimmickAt >= 1200L) {
                this.lastQueuedGimmickKey = key;
                this.lastQueuedGimmickAt = now;
                this.gimmickQueue.offerLast(event);
            }
        }
    }

    public boolean wasGimmickTriggeredRecently(GimmickKind kind, long cooldownMs) {
        long now = System.currentTimeMillis();
        long var10000;
        switch (kind) {
            case MEGA -> var10000 = this.lastMegaAt;
            case ULTRA_BURST -> var10000 = this.lastUltraAt;
            case TERA -> var10000 = this.lastTeraAt;
            case DYNAMAX -> var10000 = this.lastDynamaxAt;
            case FORM_CHANGE -> var10000 = this.lastFormChangeAt;
            default -> throw new MatchException((String) null, (Throwable) null);
        }
        long last = var10000;
        return now - last < cooldownMs;
    }

    public void markGimmickTriggeredNow(GimmickKind kind) {
        long now = System.currentTimeMillis();
        switch (kind) {
            case MEGA -> this.lastMegaAt = now;
            case ULTRA_BURST -> this.lastUltraAt = now;
            case TERA -> this.lastTeraAt = now;
            case DYNAMAX -> this.lastDynamaxAt = now;
            case FORM_CHANGE -> this.lastFormChangeAt = now;
        }
    }

    public GimmickEvent pollGimmickEvent() {
        long now = System.currentTimeMillis();
        Iterator<GimmickEvent> iterator = this.gimmickQueue.iterator();
        while (iterator.hasNext()) {
            GimmickEvent event = (GimmickEvent) iterator.next();
            if (event.timestampMs() <= now) {
                iterator.remove();
                return event;
            }
        }
        return null;
    }

    public void deferGimmickEvent(GimmickEvent event) {
        if (event != null) {
            this.gimmickQueue.offerFirst(event);
        }
    }

    public void notifyPokemonCry(UUID entityUuid, UUID pokemonUuid) {
        this.director.onPokemonCry(entityUuid, pokemonUuid);
    }

    public void enqueueActionEvent(BattleActionEvent event) {
        if (this.isBattleContextActive() && event.entityUuid() != null) {
            long now = System.currentTimeMillis();
            String var10000 = event.kind().name();
            String key = var10000 + "|" + String.valueOf(event.entityUuid());
            long var7;
            switch (event.kind()) {
                case DAMAGE -> var7 = 450L;
                case FAINT -> var7 = 1400L;
                case MOVE -> var7 = 900L;
                case SWITCH -> var7 = 1800L;
                default -> throw new MatchException((String) null, (Throwable) null);
            }
            long cooldownMs = var7;
            if (!key.equals(this.lastQueuedActionKey) || now - this.lastQueuedActionAt >= cooldownMs) {
                this.lastQueuedActionKey = key;
                this.lastQueuedActionAt = now;
                while (this.actionQueue.size() >= 4) {
                    this.actionQueue.pollFirst();
                }
                this.actionQueue.offerLast(event);
            }
        }
    }

    public BattleActionEvent pollActionEvent() {
        BattleActionEvent damage = this.pollDamageEventGroup();
        if (damage != null) {
            return damage;
        } else {
            BattleActionEvent faint = this.pollFirstActionOfKind(BattleActionKind.FAINT);
            return faint != null ? faint : (BattleActionEvent) this.actionQueue.pollFirst();
        }
    }

    public BattleActionEvent pollDamageEventGroup() {
        BattleActionEvent first = this.pollFirstActionOfKind(BattleActionKind.DAMAGE);
        if (first == null) {
            return null;
        } else {
            ArrayList<UUID> uuids = new ArrayList(first.entityUuids());
            long timestamp = first.timestampMs();
            long duration = first.durationMs();
            Iterator<BattleActionEvent> iterator = this.actionQueue.iterator();
            while (iterator.hasNext()) {
                BattleActionEvent event = (BattleActionEvent) iterator.next();
                if (event.kind() == BattleActionKind.DAMAGE && Math.abs(event.timestampMs() - timestamp) <= 650L) {
                    for (UUID uuid : event.entityUuids()) {
                        if (!uuids.contains(uuid)) {
                            uuids.add(uuid);
                        }
                    }
                    duration = Math.max(duration, event.durationMs());
                    timestamp = Math.min(timestamp, event.timestampMs());
                    iterator.remove();
                }
            }
            if (uuids.size() > 1) {
                duration = Math.max(duration, 2400L);
            }
            return new BattleActionEvent(uuids, BattleActionKind.DAMAGE, timestamp, duration);
        }
    }

    private BattleActionEvent pollFirstActionOfKind(BattleActionKind kind) {
        Iterator<BattleActionEvent> iterator = this.actionQueue.iterator();
        while (iterator.hasNext()) {
            BattleActionEvent event = (BattleActionEvent) iterator.next();
            if (event.kind() == kind) {
                iterator.remove();
                return event;
            }
        }
        return null;
    }

    public void setCinematicFocus(Vec3 cameraPos, Vec3 focusPos, UUID focusUuid) {
        this.setCinematicFocus(cameraPos, focusPos, focusUuid == null ? List.of() : List.of(focusUuid));
    }

    public void setCinematicFocus(Vec3 cameraPos, Vec3 focusPos, List<UUID> focusUuids) {
        this.setCinematicFocus(cameraPos, focusPos, focusUuids, false);
    }

    public void setCinematicFocus(Vec3 cameraPos, Vec3 focusPos, UUID focusUuid, boolean hideBattlePokemon) {
        this.setCinematicFocus(cameraPos, focusPos, focusUuid == null ? List.of() : List.of(focusUuid), hideBattlePokemon);
    }

    public void setCinematicFocus(Vec3 cameraPos, Vec3 focusPos, List<UUID> focusUuids, boolean hideBattlePokemon) {
        this.setCinematicFocus(cameraPos, focusPos, focusUuids, hideBattlePokemon, false);
    }

    public void setCinematicFocus(Vec3 cameraPos, Vec3 focusPos, List<UUID> focusUuids, boolean hideBattlePokemon, boolean hideDynamaxPokemon) {
        this.cinematicCameraPos = cameraPos;
        this.cinematicFocusPos = focusPos;
        this.cinematicFocusUuids = (Set<UUID>) (focusUuids != null && !focusUuids.isEmpty() ? new HashSet<>(focusUuids) : Set.of());
        this.cinematicHideBattlePokemon = hideBattlePokemon;
        this.cinematicHideDynamaxPokemon = hideDynamaxPokemon;
    }

    public void clearCinematicFocus() {
        this.cinematicCameraPos = null;
        this.cinematicFocusPos = null;
        this.cinematicFocusUuids = Set.of();
        this.cinematicHideBattlePokemon = false;
        this.cinematicHideDynamaxPokemon = false;
    }

    public boolean shouldHideObstructingEntity(Entity entity) {
        if (this.shouldOverrideCamera() && entity != null && !entity.isSpectator() && this.cinematicCameraPos != null && this.cinematicFocusPos != null) {
            for (UUID focusUuid : this.cinematicFocusUuids) {
                if (ReflectionUtil.entityMatchesEntityOrPokemonUuid(entity, focusUuid)) {
                    return false;
                }
            }
            boolean pokemon = entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity");
            boolean player = entity instanceof AbstractClientPlayer;
            if (!pokemon && !player) {
                return false;
            } else if (pokemon && !ReflectionUtil.entityMatchesBattle(entity, this.activeBattleId)) {
                return false;
            } else if (this.cinematicHideBattlePokemon && pokemon) {
                return true;
            } else if (this.cinematicHideDynamaxPokemon && pokemon && PokemonVisualSnapshot.from(entity).dynamaxLike()) {
                return true;
            } else {
                Vec3 sight = this.cinematicFocusPos.subtract(this.cinematicCameraPos);
                double sightLengthSquared = sight.lengthSqr();
                if (sightLengthSquared < 1.0E-4) {
                    return false;
                } else {
                    Vec3 entityCenter = entity.getBoundingBox().getCenter();
                    double t = entityCenter.subtract(this.cinematicCameraPos).dot(sight) / sightLengthSquared;
                    if (!(t <= 0.08) && !(t >= 0.94)) {
                        Vec3 closest = this.cinematicCameraPos.add(sight.scale(t));
                        double distanceSquared = entityCenter.distanceToSqr(closest);
                        double radius = Math.max(0.55, Math.max((double) entity.getBbWidth() * (double) 0.75F, (double) entity.getBbHeight() * 0.28));
                        return distanceSquared <= radius * radius;
                    } else {
                        return false;
                    }
                }
            }
        } else {
            return false;
        }
    }

    public String getHudText() {
        String var10000;
        switch (this.context) {
            case NONE -> var10000 = "Idle";
            case SPECTATING -> var10000 = "Spectate";
            case OWN_BATTLE -> var10000 = "Self";
            default -> throw new MatchException((String) null, (Throwable) null);
        }
        String source = var10000;
        String bodyInfo = this.context == BattleViewContext.OWN_BATTLE ? " | Body: " + (this.showOwnBody ? "ON" : "OFF") : "";
        return "BattleCam: " + source + " | " + this.mode.name() + " | Shot: " + this.activeShotId + " | Camera: " + (this.isCameraTemporarilyPaused() ? "PAUSED" : (this.rig.active ? "LIVE" : "WAIT")) + bodyInfo;
    }

    public static enum Mode {
        OFF,
        AUTO,
        MANUAL;

        private Mode() {
        }
    }
}