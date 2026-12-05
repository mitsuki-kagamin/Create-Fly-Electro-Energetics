package com.george_vi.electroenergetics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Partial-модели рисуются из блочного атласа: текстуры из textures/item там не найдутся (пурпурно-чёрный куб). */
class PartialModelTexturesTest {
    @Test
    void partialModelsUseBlockAtlasTextures() throws Exception {
        String src = Files.readString(Path.of("src/main/java/com/george_vi/electroenergetics/CEEPartialModels.java"));
        Matcher m = Pattern.compile("PartialModel\\.of\\(CreateElectroEnergetics\\.rl\\(\"([^\"]+)\"\\)\\)").matcher(src);
        List<String> problems = new ArrayList<>();
        while (m.find()) {
            String name = m.group(1);
            Path model = null;
            for (String root : new String[]{"src/main/resources", "src/generated/resources"}) {
                Path p = Path.of(root, "assets/electroenergetics/models", name + ".json");
                if (Files.exists(p)) model = p;
            }
            if (model == null) { problems.add(name + ": нет модели"); continue; }
            JsonObject textures = JsonParser.parseString(Files.readString(model)).getAsJsonObject().getAsJsonObject("textures");
            if (textures == null) continue;
            for (var e : textures.entrySet()) {
                String t = e.getValue().getAsString();
                if (t.startsWith("electroenergetics:item/")) problems.add(name + ": текстура из атласа предметов " + t);
                else if (t.startsWith("electroenergetics:")) {
                    String rel = t.substring("electroenergetics:".length());
                    boolean ok = Files.exists(Path.of("src/main/resources/assets/electroenergetics/textures", rel + ".png"))
                            || Files.exists(Path.of("src/generated/resources/assets/electroenergetics/textures", rel + ".png"));
                    if (!ok) problems.add(name + ": нет текстуры " + t);
                }
            }
        }
        assertThat(problems).isEmpty();
    }
}
