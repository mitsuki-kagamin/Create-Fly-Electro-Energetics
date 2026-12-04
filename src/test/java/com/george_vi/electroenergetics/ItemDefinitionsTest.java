package com.george_vi.electroenergetics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** У каждого предмета мода (по ключам item.electroenergetics.* в en_us) должно быть определение модели в assets/.../items — иначе в игре «пурпурно-чёрный куб». */
class ItemDefinitionsTest {
    private static final String NS = "electroenergetics";

    @Test
    void everyItemHasModelDefinitionAndExistingModel() throws Exception {
        Path lang = Files.exists(Path.of("src/main/resources/assets/" + NS + "/lang/en_us.json"))
                ? Path.of("src/main/resources/assets/" + NS + "/lang/en_us.json")
                : Path.of("src/generated/resources/assets/" + NS + "/lang/en_us.json");
        JsonObject keys = JsonParser.parseString(Files.readString(lang)).getAsJsonObject();
        List<String> problems = new ArrayList<>();
        for (String k : keys.keySet()) {
            String prefix = "item." + NS + ".";
            if (!k.startsWith(prefix) || k.indexOf('.', prefix.length()) != -1) continue;
            String id = k.substring(prefix.length());
            Path def = null;
            for (String root : new String[]{"src/main/resources", "src/generated/resources"}) {
                Path p = Path.of(root, "assets", NS, "items", id + ".json");
                if (Files.exists(p)) def = p;
            }
            if (def == null) { problems.add(id + ": нет items/" + id + ".json"); continue; }
            String text = Files.readString(def);
            for (String model : modelRefs(JsonParser.parseString(text))) {
                String name = model.substring(model.indexOf(':') + 1);
                boolean found = Files.exists(Path.of("src/main/resources/assets", NS, "models", name + ".json"))
                        || Files.exists(Path.of("src/generated/resources/assets", NS, "models", name + ".json"));
                if (!found && model.startsWith(NS + ":")) problems.add(id + ": нет модели " + model);
            }
        }
        assertThat(problems).isEmpty();
    }

    private static List<String> modelRefs(com.google.gson.JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e.isJsonObject()) {
            for (var en : e.getAsJsonObject().entrySet()) {
                if (en.getKey().equals("model") && en.getValue().isJsonPrimitive()) out.add(en.getValue().getAsString());
                else out.addAll(modelRefs(en.getValue()));
            }
        } else if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> out.addAll(modelRefs(x)));
        return out;
    }
}
