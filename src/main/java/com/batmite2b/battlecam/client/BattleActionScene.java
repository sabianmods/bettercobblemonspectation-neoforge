package com.batmite2b.battlecam.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BattleActionScene {
    private final BattleActionKind kind;
    private final ArrayList<UUID> entityUuids;
    private final long startedAtMs;
    private long durationMs;

    private BattleActionScene(BattleActionKind kind, List<UUID> entityUuids, long startedAtMs, long durationMs) {
        this.kind = kind;
        this.entityUuids = new ArrayList(entityUuids);
        this.startedAtMs = startedAtMs;
        this.durationMs = durationMs;
    }

    public static BattleActionScene start(BattleActionEvent event) {
        long var10000;
        if (event.durationMs() > 0L) {
            var10000 = event.durationMs();
        } else {
            switch (event.kind()) {
                case MOVE -> var10000 = 2200L;
                case DAMAGE -> var10000 = 1900L;
                case FAINT -> var10000 = 2600L;
                case SWITCH -> var10000 = 2600L;
                default -> throw new MatchException((String) null, (Throwable) null);
            }
        }

        long duration = var10000;
        return new BattleActionScene(event.kind(), event.entityUuids(), System.currentTimeMillis(), duration);
    }

    public BattleActionKind kind() {
        return this.kind;
    }

    public UUID entityUuid() {
        return this.entityUuids.isEmpty() ? null : (UUID) this.entityUuids.get(0);
    }

    public List<UUID> entityUuids() {
        return List.copyOf(this.entityUuids);
    }

    public boolean canExtend(BattleActionEvent event) {
        if (event != null && event.kind() == this.kind && event.entityUuid() != null) {
            return this.kind == BattleActionKind.DAMAGE ? true : event.entityUuid().equals(this.entityUuid());
        } else {
            return false;
        }
    }

    public void extend(BattleActionEvent event, long nowMs) {
        for (UUID uuid : event.entityUuids()) {
            if (!this.entityUuids.contains(uuid)) {
                this.entityUuids.add(uuid);
            }
        }

        long requestedDuration = event.durationMs() > 0L ? event.durationMs() : this.durationMs;
        long requestedEnd = nowMs - this.startedAtMs + requestedDuration;
        this.durationMs = Math.max(this.durationMs, Math.min(requestedEnd, this.maxDurationMs()));
    }

    private long maxDurationMs() {
        long var10000;
        switch (this.kind) {
            case MOVE -> var10000 = 5200L;
            case DAMAGE -> var10000 = 3400L;
            case FAINT -> var10000 = 3600L;
            case SWITCH -> var10000 = 3600L;
            default -> throw new MatchException((String) null, (Throwable) null);
        }
        return var10000;
    }

    public float progress(long nowMs) {
        if (this.durationMs <= 0L) {
            return 1.0F;
        } else {
            float t = (float) (nowMs - this.startedAtMs) / (float) this.durationMs;
            if (t < 0.0F) {
                return 0.0F;
            } else {
                return t > 1.0F ? 1.0F : t;
            }
        }
    }

    public boolean isFinished(long nowMs) {
        return nowMs - this.startedAtMs >= this.durationMs;
    }
}