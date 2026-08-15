package com.batmite2b.battlecam.client;

import java.util.UUID;

public final class GimmickScene {
    private final GimmickKind kind;
    private UUID entityUuid;
    private final long startedAtMs;
    private final long visualDurationMs;
    private final long maxDurationMs;
    private long crySeenAtMs = 0L;

    private GimmickScene(GimmickKind kind, UUID entityUuid, long startedAtMs, long visualDurationMs, long maxDurationMs) {
        this.kind = kind;
        this.entityUuid = entityUuid;
        this.startedAtMs = startedAtMs;
        this.visualDurationMs = visualDurationMs;
        this.maxDurationMs = maxDurationMs;
    }

    public static GimmickScene start(GimmickEvent event) {
        long var10000;
        switch (event.kind()) {
            case MEGA -> var10000 = 6800L;
            case ULTRA_BURST -> var10000 = 4200L;
            case TERA -> var10000 = 4600L;
            case DYNAMAX -> var10000 = 5200L;
            case FORM_CHANGE -> var10000 = 2400L;
            default -> throw new MatchException((String) null, (Throwable) null);
        }

        long visualDuration = var10000;
        long maxDuration = event.kind() == GimmickKind.MEGA ? 11000L : visualDuration;
        return new GimmickScene(event.kind(), event.entityUuid(), System.currentTimeMillis(), visualDuration, maxDuration);
    }

    public GimmickKind kind() {
        return this.kind;
    }

    public UUID entityUuid() {
        return this.entityUuid;
    }

    public long startedAtMs() {
        return this.startedAtMs;
    }

    public boolean canAbsorb(GimmickEvent event, long nowMs) {
        if (event == null) {
            return false;
        } else if (event.kind() != this.kind) {
            return false;
        } else if (event.entityUuid() == null) {
            return false;
        } else {
            return this.entityUuid == null || event.entityUuid().equals(this.entityUuid);
        }
    }

    public void absorb(GimmickEvent event) {
        if (event != null && event.entityUuid() != null) {
            this.entityUuid = event.entityUuid();
        }
    }

    public void markCrySeen(UUID entityUuid, UUID pokemonUuid, long nowMs) {
        if (this.kind == GimmickKind.MEGA && this.crySeenAtMs <= 0L) {
            if (this.entityUuid == null) {
                this.entityUuid = entityUuid != null ? entityUuid : pokemonUuid;
                this.crySeenAtMs = nowMs;
            } else {
                if (this.entityUuid.equals(entityUuid) || this.entityUuid.equals(pokemonUuid)) {
                    this.crySeenAtMs = nowMs;
                }
            }
        }
    }

    public float progress(long nowMs) {
        if (this.visualDurationMs <= 0L) {
            return 1.0F;
        } else {
            float t = (float) (nowMs - this.startedAtMs) / (float) this.visualDurationMs;
            if (t < 0.0F) {
                return 0.0F;
            } else {
                return t > 1.0F ? 1.0F : t;
            }
        }
    }

    public float postCryProgress(long nowMs) {
        if (this.kind == GimmickKind.MEGA && this.crySeenAtMs > 0L) {
            float t = (float) (nowMs - this.crySeenAtMs) / 2400.0F;
            if (t < 0.0F) {
                return 0.0F;
            } else {
                return t > 1.0F ? 1.0F : t;
            }
        } else {
            return 0.0F;
        }
    }

    public boolean isFinished(long nowMs) {
        if (this.kind == GimmickKind.MEGA && this.crySeenAtMs > 0L) {
            return nowMs - this.crySeenAtMs >= 2400L && nowMs - this.startedAtMs >= 3600L;
        } else {
            return nowMs - this.startedAtMs >= this.maxDurationMs;
        }
    }
}