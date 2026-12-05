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
            for (String it : items) srv.runCommand("give @p electroenergetics:" + it);
            c.waitTicks(10);
            // --- Проверка периферии моста (аналог Digital Adapter) ---
            BlockPos bp = b.offset(14, 0, 0);
            srv.runCommand(String.format("setblock %d %d %d electroenergetics:info_bridge[facing=north]", bp.getX(), bp.getY(), bp.getZ()));
            srv.runCommand(String.format("setblock %d %d %d create:rotation_speed_controller", bp.getX(), bp.getY() + 1, bp.getZ()));
            c.waitTicks(10);
            srv.runOnServer(s -> {
                var be = s.overworld().getBlockEntity(bp);
                var per = new com.george_vi.electroenergetics.compat.computercraft.peripherals.InfoBridgePeripheral((com.george_vi.electroenergetics.content.info.InfoBridgeBlockEntity) be);
                try {
                    per.setTargetSpeed("up", 64);
                    System.out.println("CEE-BRIDGE target=" + per.getTargetSpeed("up") + " inspect=" + per.inspect("up"));
                    per.print("hello"); per.print("world");
                    System.out.println("CEE-BRIDGE lines=" + per.getLines().subList(0, 3) + " line=" + per.getLine());
                } catch (Exception e) { System.out.println("CEE-BRIDGE FAIL " + e); }
                for (String bad : new String[]{"nord", "left"}) {
                    try { per.getKineticSpeed(bad); System.out.println("CEE-BRIDGE no-error for " + bad); }
                    catch (Exception e) { System.out.println("CEE-BRIDGE err[" + bad + "]=" + e.getMessage()); }
                }
                try { per.setTargetSpeed("up", 999); System.out.println("CEE-BRIDGE no range error"); }
                catch (Exception e) { System.out.println("CEE-BRIDGE err[range]=" + e.getMessage()); }
            });
            srv.runOnServer(s -> {
                var sd = InfrastructureSavedData.load(s.overworld());
                for (int k = 0; k < 4; k++) {
                    sd.registerOrUpdateNodes(left[k], java.util.List.of(0));
                    sd.registerOrUpdateNodes(right[k], java.util.List.of(0));
                    InWorldNode a = new InWorldNode(0, left[k]), z = new InWorldNode(0, right[k]);
                    System.out.println("CEE-INFOSHOT nodes " + k + " " + sd.getNodes().contains(a) + " " + sd.getNodes().contains(z));
                    sd.connect(a, z, types[k]);
                }
            });
            c.waitTicks(40);
            srv.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", b.getX() + 4.0, b.getY() + 4.0, b.getZ() - 11.0, b.getX() + 4.0, b.getY() + 4.2, b.getZ() + 0.0));
            c.waitTicks(20);
            c.takeScreenshot("cee_info_wires");
            srv.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", b.getX() + 4.0, b.getY() + 1.4, b.getZ() - 4.5, b.getX() + 4.0, b.getY() + 0.7, b.getZ() - 0.0));
            c.waitTicks(20);
            c.takeScreenshot("cee_info_items");
        }
    }
}
