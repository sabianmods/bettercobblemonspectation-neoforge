package com.batmite2b.battlecam.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.world.entity.Entity;

public final class ReflectionUtil {
    private ReflectionUtil() {
    }

    public static Object invokeNoArg(Object target, String... methodNames) {
        if (target == null) {
            return null;
        } else {
            for (String methodName : methodNames) {
                try {
                    Method method = target.getClass().getMethod(methodName);
                    method.setAccessible(true);
                    return method.invoke(target);
                } catch (Exception var7) {
                }
            }

            return null;
        }
    }

    public static String normalizedValue(Object value) {
        if (value == null) {
            return "";
        } else if (value instanceof Iterable) {
            Iterable<?> iterable = (Iterable) value;
            List<String> parts = new ArrayList();

            for (Object element : iterable) {
                String s = normalizedValue(element);
                if (!s.isBlank()) {
                    parts.add(s);
                }
            }

            Collections.sort(parts);
            return String.join("|", parts);
        } else {
            return String.valueOf(value).toLowerCase(Locale.ROOT).trim();
        }
    }

    public static String entityBattleId(Entity entity) {
        return normalizedValue(invokeNoArg(entity, "getBattleId"));
    }

    public static UUID entityPokemonUuid(Entity entity) {
        Object pokemon = invokeNoArg(entity, "getPokemon");
        Object uuid = invokeNoArg(pokemon, "getUuid");
        UUID var10000;
        if (uuid instanceof UUID value) {
            var10000 = value;
        } else {
            var10000 = null;
        }

        return var10000;
    }

    public static boolean entityMatchesEntityOrPokemonUuid(Entity entity, UUID uuid) {
        if (entity != null && uuid != null) {
            return uuid.equals(entity.getUUID()) ? true : uuid.equals(entityPokemonUuid(entity));
        } else {
            return false;
        }
    }

    public static boolean entityMatchesBattle(Entity entity, String battleId) {
        String expected = normalizedValue(battleId);
        return expected.isBlank() ? true : expected.equals(entityBattleId(entity));
    }

    public static boolean containsAny(String source, String... needles) {
        if (source != null && !source.isBlank()) {
            String normalized = source.toLowerCase(Locale.ROOT);

            for (String needle : needles) {
                if (normalized.contains(needle.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }
}