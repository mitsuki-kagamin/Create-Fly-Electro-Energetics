package com.george_vi.electroenergetics.foundation;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Миграция данных из миров старых версий мода (NeoForge 1.21.1): там файлы лежали как
 * {@code data/<имя>.dat}, а в 26.2 SavedData лежит по пути {@code data/<namespace>/<path>.dat}.
 * Без чтения старых файлов провода и устройства в таких мирах пропадают.
 */
public final class LegacySavedData {
    private static final Logger LOGGER = LogUtils.getLogger();

    private LegacySavedData() {
    }

    /** Старый файл данных для измерения уровня или null, если его нет. Возвращает содержимое тега "data". */
    public static @Nullable CompoundTag read(ServerLevel level, String legacyName) {
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        var dim = level.dimension();
        Path[] candidates;
        if (dim == Level.OVERWORLD)
            candidates = new Path[]{root.resolve("data")};
        else if (dim == Level.NETHER)
            candidates = new Path[]{root.resolve("DIM-1").resolve("data"),
                    root.resolve("dimensions").resolve("minecraft").resolve("the_nether").resolve("data")};
        else if (dim == Level.END)
            candidates = new Path[]{root.resolve("DIM1").resolve("data"),
                    root.resolve("dimensions").resolve("minecraft").resolve("the_end").resolve("data")};
        else
            candidates = new Path[]{root.resolve("dimensions").resolve(dim.identifier().getNamespace())
                    .resolve(dim.identifier().getPath()).resolve("data")};
        for (Path dir : candidates) {
            CompoundTag tag = readFile(dir.resolve(legacyName + ".dat"));
            if (tag != null) {
                LOGGER.info("Migrating legacy saved data {} for {}", legacyName, dim.identifier());
                return tag;
            }
        }
        return null;
    }

    /** Читает файл старого формата (сжатый NBT с тегом "data"); null, если файла нет или он повреждён. */
    public static @Nullable CompoundTag readFile(Path file) {
        if (!Files.isRegularFile(file))
            return null;
        try {
            CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            return root.getCompoundOrEmpty("data");
        } catch (Exception e) {
            LOGGER.warn("Could not read legacy saved data {}", file, e);
            return null;
        }
    }
}
