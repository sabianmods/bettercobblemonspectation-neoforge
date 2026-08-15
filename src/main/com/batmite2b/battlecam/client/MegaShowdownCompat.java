package com.batmite2b.battlecam.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public final class MegaShowdownCompat {
    private static final long EVENT_COOLDOWN_MS = 1200L;
    private final Map<UUID, PokemonVisualSnapshot> previousSnapshots = new HashMap();
    private final Map<UUID, Long> lastEventAt = new HashMap();
    private String lastBattleId = "";

    public MegaShowdownCompat() {
    }

    public void tick(Minecraft client, BattleCamState state) {
        if (client.level != null && client.player != null) {
            if (state.context == BattleViewContext.NONE) {
                this.previousSnapshots.clear();
                this.lastEventAt.clear();
                this.lastBattleId = "";
            } else {
                String battleId = ReflectionUtil.normalizedValue(state.activeBattleId);
                if (!battleId.equals(this.lastBattleId)) {
                    this.previousSnapshots.clear();
                    this.lastEventAt.clear();
                    this.lastBattleId = battleId;
                }

                AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
                List<Entity> tracked = client.level.getEntities((Entity) null, box, (entityx) -> entityx != null && !entityx.isSpectator() && isCobblemonPokemon(entityx) && isBattling(entityx) && ReflectionUtil.entityMatchesBattle(entityx, state.activeBattleId));
                Map<UUID, PokemonVisualSnapshot> currentSnapshots = new HashMap();

                for (Entity entity : tracked) {
                    PokemonVisualSnapshot current = PokemonVisualSnapshot.from(entity);
                    currentSnapshots.put(entity.getUUID(), current);
                    PokemonVisualSnapshot previous = (PokemonVisualSnapshot) this.previousSnapshots.get(entity.getUUID());
                    if (previous != null && current.visuallyChangedComparedTo(previous)) {
                        GimmickKind kind = this.classify(previous, current);
                        if (kind != null) {
                            long now = System.currentTimeMillis();
                            long last = (Long) this.lastEventAt.getOrDefault(entity.getUUID(), 0L);
                            if (now - last >= 1200L) {
                                this.lastEventAt.put(entity.getUUID(), now);
                                state.enqueueGimmickEvent(new GimmickEvent(entity.getUUID(), kind, now));
                            }
                        }
                    }
                }

                this.previousSnapshots.clear();
                this.previousSnapshots.putAll(currentSnapshots);
            }
        }
    }

    private GimmickKind classify(PokemonVisualSnapshot oldState, PokemonVisualSnapshot newState) {
        if (!oldState.megaLike() && newState.megaLike()) {
            return GimmickKind.MEGA;
        } else if (!oldState.ultraLike() && newState.ultraLike()) {
            return GimmickKind.ULTRA_BURST;
        } else if (!oldState.teraLike() && newState.teraLike()) {
            return GimmickKind.TERA;
        } else {
            return !oldState.dynamaxLike() && newState.dynamaxLike() ? GimmickKind.DYNAMAX : GimmickKind.FORM_CHANGE;
        }
    }

    private static boolean isCobblemonPokemon(Entity entity) {
        return entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity");
    }

    private static boolean isBattling(Entity entity) {
        Object battling = ReflectionUtil.invokeNoArg(entity, new String[]{"isBattling"});
        if (battling instanceof Boolean b) {
            return b;
        } else {
            return ReflectionUtil.invokeNoArg(entity, new String[]{"getBattleId"}) != null;
        }
    }
}