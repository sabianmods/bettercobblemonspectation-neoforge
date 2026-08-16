package com.batmite2b.battlecam.client;

import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public final class BattleGimmickMessageWatcher {
    private static final long LOG_COOLDOWN_MS = 9000L;
    private final Map<String, Long> lastLogEventAt = new HashMap();
    private String trackedBattleId = "";

    public BattleGimmickMessageWatcher() {
    }

    public void onBattleMessage(Minecraft client, BattleCamState state, String message) {
        if (state.isBattleContextActive() && client.level != null && client.player != null && message != null) {
            String battleId = ReflectionUtil.normalizedValue(state.activeBattleId);
            if (!battleId.isBlank()) {
                if (!battleId.equals(this.trackedBattleId)) {
                    this.trackedBattleId = battleId;
                    this.lastLogEventAt.clear();
                }

                String normalized = normalize(message);
                if (isMegaStartingMessage(normalized)) {
                    String pokemonName = extractMegaPokemonName(normalized);
                    Entity entity = this.resolvePokemon(client, battleId, pokemonName);
                    if (entity != null) {
                        UUID uuid = pokemonOrEntityUuid(entity);
                        long now = System.currentTimeMillis();
                        String key = battleId + "|" + String.valueOf(uuid) + "|mega";
                        long last = (Long) this.lastLogEventAt.getOrDefault(key, 0L);
                        if (now - last >= 9000L) {
                            this.lastLogEventAt.put(key, now);
                            state.enqueueGimmickEvent(new GimmickEvent(uuid, GimmickKind.MEGA, now));
                        }
                    }
                }
            }
        }
    }

    private static boolean isMegaStartingMessage(String message) {
        if (!message.contains("has mega evolved") && !message.contains("mega evolved into") && !message.contains("megaevoluciono") && !message.contains("mega evoluciono") && !message.contains("megaevolucionado")) {
            return message.contains("is reacting to the key stone") || message.contains("esta reaccionando ante la piedra activadora") || message.contains("transformed into its mega form") || message.contains("se ha transformado en su forma mega") || message.contains("is mega evolving") || message.contains("is mega-evolving") || message.contains("mega evolving") || message.contains("mega-evolving") || message.contains("megaevolving") || message.contains("esta megaevolucionando") || message.contains("esta mega evolucionando") || message.contains("megaevolucionando") || message.contains("mega evolucionando") || message.contains("reacting") && message.contains("mega");
        } else {
            return false;
        }
    }

    private Entity resolvePokemon(Minecraft client, String battleId, String pokemonName) {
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

    private List<Entity> currentBattlePokemonEntities(Minecraft client, String battleId) {
        AABB box = new AABB(client.player.getX() - 96.0F, client.player.getY() - 32.0F, client.player.getZ() - 96.0F, client.player.getX() + 96.0F, client.player.getY() + 32.0F, client.player.getZ() + 96.0F);
        return client.level.getEntities((Entity) null, box, (entity) -> entity != null && !entity.isSpectator() && entity.getClass().getName().equals("com.cobblemon.mod.common.entity.pokemon.PokemonEntity") && ReflectionUtil.entityMatchesBattle(entity, battleId));
    }

    private static UUID pokemonOrEntityUuid(Entity entity) {
        UUID uuid = ReflectionUtil.entityPokemonUuid(entity);
        return uuid != null ? uuid : entity.getUUID();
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
            Object var10000;
            if (value instanceof Component) {
                Component text = (Component) value;
                var10000 = text.getString();
            } else {
                var10000 = ReflectionUtil.invokeNoArg(value, new String[]{"getString"});
            }

            Object stringValue = var10000;
            String normalized = normalize(stringValue != null ? String.valueOf(stringValue) : String.valueOf(value));
            if (!normalized.isBlank()) {
                candidates.add(normalized);
            }
        }
    }

    private static String extractMegaPokemonName(String message) {
        String name = beforeFirst(message, " is reacting to the key stone", " esta reaccionando ante la piedra activadora", " transformed into its mega form", " se ha transformado en su forma mega", " is mega evolving", " is mega-evolving", " mega evolving", " mega-evolving", " esta megaevolucionando", " esta mega evolucionando", " megaevolucionando", " mega evolucionando");
        if (name.isBlank() && message.contains("reacting")) {
            int possessive = message.indexOf("'s");
            if (possessive > 0) {
                name = message.substring(0, possessive);
            }
        }

        return cleanupName(name);
    }

    private static String beforeFirst(String value, String... markers) {
        int index = -1;

        for (String marker : markers) {
            int markerIndex = value.indexOf(marker);
            if (markerIndex >= 0 && (index < 0 || markerIndex < index)) {
                index = markerIndex;
            }
        }

        return index < 0 ? "" : value.substring(0, index);
    }

    private static String cleanupName(String value) {
        String cleaned = value.replace("!", "").replace(".", "").replace("?", "").replace("¡", "").replace(":", "").replace(",", "").trim();
        cleaned = stripPrefix(cleaned, "the opposing ");
        cleaned = stripPrefix(cleaned, "opposing ");
        cleaned = stripPrefix(cleaned, "opponent's ");
        cleaned = stripPrefix(cleaned, "opponents ");
        cleaned = stripPrefix(cleaned, "wild ");
        cleaned = stripPrefix(cleaned, "el ");
        cleaned = stripPrefix(cleaned, "la ");
        return cleaned.trim();
    }

    private static String stripPrefix(String value, String prefix) {
        return value.startsWith(prefix) ? value.substring(prefix.length()) : value;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        } else {
            String normalized = Normalizer.normalize(value.toLowerCase(Locale.ROOT).trim(), Form.NFD);
            return normalized.replaceAll("\\p{M}", "");
        }
    }
}