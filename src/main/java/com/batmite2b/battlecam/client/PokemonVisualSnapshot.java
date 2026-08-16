package com.batmite2b.battlecam.client;

import java.util.UUID;
import net.minecraft.world.entity.Entity;

public record PokemonVisualSnapshot(UUID entityUuid, String speciesKey, String formKey, String aspectsKey, double height) {
    public static PokemonVisualSnapshot from(Entity entity) {
        Object pokemon = ReflectionUtil.invokeNoArg(entity, new String[]{"getPokemon"});
        Object species = ReflectionUtil.invokeNoArg(pokemon, new String[]{"getSpecies"});
        Object form = firstNonNull(ReflectionUtil.invokeNoArg(pokemon, new String[]{"getForm"}), ReflectionUtil.invokeNoArg(pokemon, new String[]{"getForme"}));
        Object aspects = ReflectionUtil.invokeNoArg(pokemon, new String[]{"getAspects"});
        return new PokemonVisualSnapshot(entity.getUUID(), ReflectionUtil.normalizedValue(species), ReflectionUtil.normalizedValue(form), ReflectionUtil.normalizedValue(aspects), (double) entity.getBbHeight());
    }

    public boolean visuallyChangedComparedTo(PokemonVisualSnapshot previous) {
        if (previous == null) {
            return false;
        } else {
            return !this.formKey.equals(previous.formKey) || !this.aspectsKey.equals(previous.aspectsKey) || Math.abs(this.height - previous.height) > 0.45;
        }
    }

    public boolean megaLike() {
        return ReflectionUtil.containsAny(this.formKey, new String[]{"mega", "primal"}) || ReflectionUtil.containsAny(this.aspectsKey, new String[]{"mega", "primal"});
    }

    public boolean ultraLike() {
        return ReflectionUtil.containsAny(this.formKey, new String[]{"ultra", "burst"}) || ReflectionUtil.containsAny(this.aspectsKey, new String[]{"ultra", "burst"});
    }

    public boolean teraLike() {
        return ReflectionUtil.containsAny(this.formKey, new String[]{"tera", "terastal", "terastall"}) || ReflectionUtil.containsAny(this.aspectsKey, new String[]{"tera", "terastal", "terastall", "stellar"});
    }

    public boolean dynamaxLike() {
        return ReflectionUtil.containsAny(this.formKey, new String[]{"dmax", "gmax", "dynamax", "gigantamax", "gigamax"}) || ReflectionUtil.containsAny(this.aspectsKey, new String[]{"dmax", "gmax", "dynamax", "gigantamax", "gigamax"}) || this.height > (double) 4.5F;
    }

    public GimmickKind activeGimmickKind() {
        if (this.megaLike()) {
            return GimmickKind.MEGA;
        } else if (this.ultraLike()) {
            return GimmickKind.ULTRA_BURST;
        } else if (this.teraLike()) {
            return GimmickKind.TERA;
        } else {
            return this.dynamaxLike() ? GimmickKind.DYNAMAX : null;
        }
    }

    private static Object firstNonNull(Object a, Object b) {
        return a != null ? a : b;
    }
}