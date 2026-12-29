package dev.ancientrelics;

import java.util.List;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;

final class RelicSounds {
    static final SoundEvent PARRY = SoundEvent.of(AncientRelics.id("parry"));
    static final SoundEvent RUSH = SoundEvent.of(AncientRelics.id("rush"));
    static final SoundEvent GEYSER = SoundEvent.of(AncientRelics.id("geyser"));
    static final SoundEvent SHATTER = SoundEvent.of(AncientRelics.id("shatter"));

    static void register() {
        for (SoundEvent sound : List.of(PARRY, RUSH, GEYSER, SHATTER)) {
            Registry.register(Registries.SOUND_EVENT, sound.getId(), sound);
        }
    }
}
