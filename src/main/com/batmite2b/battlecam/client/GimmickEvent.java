package com.batmite2b.battlecam.client;

import java.util.UUID;

public record GimmickEvent(UUID entityUuid, GimmickKind kind, long timestampMs) {
}