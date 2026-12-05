package com.george_vi.electroenergetics.test;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.WireType;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;

import java.util.concurrent.atomic.AtomicReference;

/** Витрина информационных проводов и моста для скриншота. Включается CEE_INFOSHOT=1. */
public class CEEInfoWireShowcaseGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        if (System.getenv("CEE_INFOSHOT") == null) return;
        try (var world = c.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            var srv = world.getServer();
            srv.runCommand("gamemode creative @a");
            srv.runCommand("time set noon");
            srv.runCommand("weather clear");
            AtomicReference<BlockPos> ref = new AtomicReference<>();
            srv.runOnServer(s -> ref.set(s.getPlayerList().getPlayers().get(0).blockPosition()));
            BlockPos b = ref.get().offset(0, 0, 12);
            // фон: стена
            srv.runCommand(String.format("fill %d %d %d %d %d %d minecraft:white_concrete", b.getX() - 6, b.getY(), b.getZ() + 4, b.getX() + 12, b.getY() + 12, b.getZ() + 4));
            // стойки и коннекторы: 4 ряда по высоте
            WireType[] types = {CEEWireTypes.STANDARD.get(), CEEWireTypes.INFO.get(), CEEWireTypes.GOLD_FAST.get(), CEEWireTypes.GOLD_POWER.get()};
            BlockPos[] left = new BlockPos[4], right = new BlockPos[4];
            for (int k = 0; k < 4; k++) {
                int h = 1 + 2 * k;
                left[k] = b.offset(0, h, 0);
                right[k] = b.offset(8, h, 0);
                for (int y = 0; y < h; y++) {
                    srv.runCommand(String.format("setblock %d %d %d minecraft:stone_bricks", b.getX(), b.getY() + y, b.getZ()));
                    srv.runCommand(String.format("setblock %d %d %d minecraft:stone_bricks", b.getX() + 8, b.getY() + y, b.getZ()));
                }
                srv.runCommand(String.format("setblock %d %d %d electroenergetics:connector", left[k].getX(), left[k].getY(), left[k].getZ()));
                srv.runCommand(String.format("setblock %d %d %d electroenergetics:connector", right[k].getX(), right[k].getY(), right[k].getZ()));
            }
            // мост и предметы
            srv.runCommand(String.format("setblock %d %d %d electroenergetics:info_bridge", b.getX() + 4, b.getY(), b.getZ()));
            String[] items = {"info_wire_spool", "gold_fast_wire_spool", "gold_power_wire_spool", "info_wire", "gold_fast_wire", "gold_power_wire"};
            for (int i = 0; i < items.length; i++) {
                srv.runCommand(String.format(java.util.Locale.ROOT,
                        "summon item_display %.2f %.2f %.2f {item:{id:\"electroenergetics:%s\",count:1},item_display:\"fixed\",transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],scale:[1.1f,1.1f,1.1f],right_rotation:[0f,0f,0f,1f]}}",
                        b.getX() + 1.0 + i * 1.2, b.getY() + 1.6, b.getZ() - 4.0, items[i]));
            }
            c.waitTicks(10);
            srv.runOnServer(s -> {
                var sd = InfrastructureSavedData.load(s.overworld());
                for (int k = 0; k < 4; k++) {
                    InWorldNode a = new InWorldNode(0, left[k]), z = new InWorldNode(0, right[k]);
                    System.out.println("CEE-INFOSHOT nodes " + k + " " + sd.getNodes().contains(a) + " " + sd.getNodes().contains(z));
                    sd.connect(a, z, types[k]);
                }
            });
            c.waitTicks(40);
            srv.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", b.getX() + 4.0, b.getY() + 5.0, b.getZ() - 8.0, b.getX() + 4.0, b.getY() + 4.5, b.getZ() + 0.0));
            c.waitTicks(20);
            c.takeScreenshot("cee_info_wires");
            srv.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", b.getX() + 4.0, b.getY() + 2.2, b.getZ() - 5.5, b.getX() + 4.0, b.getY() + 1.1, b.getZ() - 2.0));
            c.waitTicks(20);
            c.takeScreenshot("cee_info_items");
        }
    }
}
