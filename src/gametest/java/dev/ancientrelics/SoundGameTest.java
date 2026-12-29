package dev.ancientrelics;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.registry.Registries;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.JsonHelper;

public final class SoundGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void registeredSoundsHaveAudioAndSubtitles(TestContext context) throws IOException {
        var manifest = json("sounds.json");
        var english = json("lang/en_us.json");
        var spanish = json("lang/es_es.json");
        var events = Registries.SOUND_EVENT.getIds().stream()
            .filter(id -> id.getNamespace().equals("ancient_relics")).toList();
        context.assertTrue(events.size() == 20 && manifest.size() == events.size(),
            "Expected 20 sound events; registered " + events.size() + ", declared " + manifest.size());

        for (var id : events) {
            var entry = JsonHelper.getObject(manifest, id.getPath());
            var sounds = JsonHelper.getArray(entry, "sounds");
            context.assertTrue(sounds.size() == 1 && id.toString().equals(sounds.get(0).getAsString()),
                "Expected a matching sound file for " + id);
            try (var stream = asset("sounds/" + id.getPath() + ".ogg")) {
                context.assertTrue(new String(stream.readNBytes(4), StandardCharsets.US_ASCII).equals("OggS"),
                    "Not an Ogg file: " + id);
            }

            var key = JsonHelper.getString(entry, "subtitle");
            context.assertTrue(key.equals("subtitles.ancient_relics." + id.getPath()), "Wrong subtitle for " + id);
            context.assertTrue(!JsonHelper.getString(english, key, "").isBlank(), "Missing en_us: " + key);
            context.assertTrue(!JsonHelper.getString(spanish, key, "").isBlank(), "Missing es_es: " + key);
        }
        context.complete();
    }

    private static JsonObject json(String path) throws IOException {
        try (var reader = new InputStreamReader(asset(path), StandardCharsets.UTF_8)) {
            return JsonHelper.deserialize(reader);
        }
    }

    // Server resource packs expose data/, not the client assets packaged with the mod.
    private static InputStream asset(String path) throws IOException {
        var stream = SoundGameTest.class.getResourceAsStream("/assets/ancient_relics/" + path);
        if (stream == null) throw new IOException("Missing sound asset: " + path);
        return stream;
    }
}
