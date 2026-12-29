package dev.ancientrelics;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;

final class RelicSounds {
    static final SoundEvent TIDE = register("tide");
    static final SoundEvent EMBER = register("ember");
    static final SoundEvent STORM = register("storm");
    static final SoundEvent STAFF_HIT = register("staff_hit");
    static final SoundEvent BLADE_HIT = register("blade_hit");
    static final SoundEvent SPEAR_HIT = register("spear_hit");

    static final SoundEvent READY = register("ready");
    static final SoundEvent PARRY = register("parry");

    static final SoundEvent WAKE = register("wake");
    static final SoundEvent CHARGE = register("charge");
    static final SoundEvent ORB = register("orb");
    static final SoundEvent ORB_HIT = register("orb_hit");
    static final SoundEvent RUSH_WARNING = register("rush_warning");
    static final SoundEvent RUSH = register("rush");
    static final SoundEvent GEYSER_WARNING = register("geyser_warning");
    static final SoundEvent GEYSER = register("geyser");
    static final SoundEvent STUN = register("stun");
    static final SoundEvent CORE_HIT = register("core_hit");
    static final SoundEvent FURY = register("fury");
    static final SoundEvent SHATTER = register("shatter");

    private static SoundEvent register(String path) {
        var id = AncientRelics.id(path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    static void register() {
        // Calling this from the mod initializer loads the class and registers each field once.
    }
}
