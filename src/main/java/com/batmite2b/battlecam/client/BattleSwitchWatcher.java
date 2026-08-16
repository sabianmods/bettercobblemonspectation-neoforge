package com.batmite2b.battlecam.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public final class BattleSwitchWatcher {
    private static final long SWITCH_LOG_COOLDOWN_MS = 1800L;
    private static final long INITIAL_SETTLE_MS = 2500L;
    private static final long FALLBACK_ENTITY_COOLDOWN_MS = 6000L;
    private static final long FALLBACK_COOLDOWN_PRUNE_MS = 30000L;
    private String lastSwitchKey = "";
    private long lastSwitchAtMs = 0L;
    private String trackedBattleId = "";
    private long initialPokemonSeenAtMs = 0L;
    private boolean fallbackInitialized = false;
    private final Set<UUID> knownPokemon = new HashSet();
    private final Map<UUID, Long> fallbackSwitchAtByUuid = new HashMap();

    public BattleSwitchWatcher() {
    }

    public void tick(Minecraft client, BattleCamState state) {
        if (state.isBattleContextActive() && client.level != null && client.player != null) {
            String battleId = ReflectionUtil.normalizedValue(state.activeBattleId);
            if (battleId.isBlank()) {
                this.resetFallbackTracking();
            } else {
                long now = System.currentTimeMillis();
                if (!battleId.equals(this.trackedBattleId)) {
                    this.trackedBattleId = battleId;
                    this.initialPokemonSeenAtMs = 0L;
                    this.fallbackInitialized = false;
                    this.knownPokemon.clear();
                    this.fallbackSwitchAtByUuid.clear();
                    this.lastSwitchKey = "";
                    this.lastSwitchAtMs = 0L;
                }

                List<Entity> entities = this.currentBattlePokemonEntities(client, battleId);
                Set<UUID> currentPokemon = new HashSet();

                for (Entity entity : entities) {
                    UUID uuid = pokemonOrEntityUuid(entity);
                    if (uuid != null) {
                        currentPokemon.add(uuid);
                    }
                }

                if (currentPokemon.isEmpty()) {
                    this.knownPokemon.clear();
                } else if (!this.fallbackInitialized) {
                    this.knownPokemon.clear();
                    this.knownPokemon.addAll(currentPokemon);
                    this.initialPokemonSeenAtMs = now;
                    this.fallbackInitialized = true;
                } else if (now - this.initialPokemonSeenAtMs < 2500L) {
                    this.knownPokemon.clear();
                    this.knownPokemon.addAll(currentPokemon);
                } else {
                    this.fallbackSwitchAtByUuid.entrySet().removeIf((entry) -> now - (Long) entry.getValue() > 30000L);

                    for (UUID uuid : currentPokemon) {
                        if (!this.knownPokemon.contains(uuid)) {
                            long lastFallbackAt = (Long) this.fallbackSwitchAtByUuid.getOrDefault(uuid, 0L);
                            if (now - lastFallbackAt >= 6000L) {
                                this.fallbackSwitchAtByUuid.put(uuid, now);
                                this.lastSwitchKey = battleId + "|" + String.valueOf(uuid);
                                this.lastSwitchAtMs = now;
                                state.enqueueActionEvent(new BattleActionEvent(uuid, BattleActionKind.SWITCH, now, 2600L));
                                break;
                            }
                        }
                    }

                    this.knownPokemon.clear();
                    this.knownPokemon.addAll(currentPokemon);
                }
            }
        } else {
            this.resetFallbackTracking();
        }
    }

    public void onBattleMessage(Minecraft client, BattleCamState state, String message) {
        if (state.isBattleContextActive() && client.level != null && client.player != null && message != null) {
            String normalized = normalize(message);
            if (normalized.contains("come back")) {
                String pokemonName = extractComeBackName(normalized);
                Entity entity = this.resolveReturningPokemon(client, state.activeBattleId, pokemonName);
                if (entity != null) {
                    UUID uuid = pokemonOrEntityUuid(entity);
                    long now = System.currentTimeMillis();
                    String var10000 = ReflectionUtil.normalizedValue(state.activeBattleId);
                    String key = var10000 + "|" + String.valueOf(uuid);
                    if (!key.equals(this.lastSwitchKey) || now - this.lastSwitchAtMs >= 1800L) {
                        this.lastSwitchKey = key;
                        this.lastSwitchAtMs = now;
                        this.knownPokemon.add(uuid);
                        state.enqueueActionEvent(new BattleActionEvent(uuid, BattleActionKind.SWITCH, now, 3200L));
                    }
                }
            }
        }
    }

    private void resetFallbackTracking() {
        this.trackedBattleId = "";
        this.initialPokemonSeenAtMs = 0L;
        this.fallbackInitialized = false;
        this.knownPokemon.clear();
        this.fallbackSwitchAtByUuid.clear();
        this.lastSwitchKey = "";
        this.lastSwitchAtMs = 0L;
    }

    private Entity resolveReturningPokemon(Minecraft client, String battleId, String pokemonName) {
        List<Entity> entities = this.currentBattlePokemonEntities(client, battleId);
        if (entities.isEmpty()) {
            return null;
        } else {
            if (!pokemonName.isBlank()) {
                for (Entity entity : entities) {
                    if (entityNameMatches(entity, pokemonName)) {
                        return entity;
                    }
                }
            }

            return entities.size() == 1 ? (Entity) entities.get(0) : null;
        }
    }

    private static UUID pokemonOrEntityUuid(Entity entity) {
        UUID uuid = ReflectionUtil.entityPokemonUuid(entity);
        return uuid != null ? uuid : entity.getUUID();
    }

    private List<Entity> currentBattlePokemonEntities(Minecraft client, String battleId) {
        AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
        return client.level.getEntities((Entity) null, box, (entity) -> entity != null && !entity.isSpectator() && entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity") && ReflectionUtil.entityMatchesBattle(entity, battleId));
    }

    private static boolean entityNameMatches(Entity entity, String pokemonName) {
        List<String> candidates = new ArrayList();
        addNameCandidate(candidates, entity.getCustomName());
        Object pokemon = ReflectionUtil.invokeNoArg(entity, new String[]{"getPokemon"});
        addNameCandidate(candidates, ReflectionUtil.invokeNoArg(pokemon, new String[]{"getDisplayName"}));
        addNameCandidate(candidates, ReflectionUtil.invokeNoArg(pokemon, new String[]{"getNickname"}));
        addNameCandidate(candidates, ReflectionUtil.invokeNoArg(pokemon, new String[]{"getSpecies"}));

        for (String candidate : candidates) {
            if (candidate.equals(pokemonName) || candidate.contains(pokemonName) || pokemonName.contains(candidate)) {
                return true;
            }
        }

        return false;
    }

    private static void addNameCandidate(List<String> candidates, Object value) {
        if (value != null) {
            Object stringValue = ReflectionUtil.invokeNoArg(value, new String[]{"getString"});
            String normalized = normalize(stringValue != null ? String.valueOf(stringValue) : String.valueOf(value));
            if (!normalized.isBlank()) {
                candidates.add(normalized);
            }
        }
    }

    private static String extractComeBackName(String normalizedMessage) {
        int comma = normalizedMessage.indexOf(44);
        int comeBack = normalizedMessage.indexOf("come back");
        String name;
        if (comma >= 0 && comma < comeBack) {
            name = normalizedMessage.substring(0, comma);
        } else if (comma >= 0 && comma > comeBack) {
            name = normalizedMessage.substring(comma + 1);
        } else {
            name = normalizedMessage.replace("come back", "");
        }

        return cleanupName(name);
    }

    private static String cleanupName(String value) {
        return value.replace("!", "").replace(".", "").replace("?", "").replace(":", "").trim();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).trim();
    }
}