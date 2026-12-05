package com.george_vi.electroenergetics.test;

import com.george_vi.electroenergetics.content.resistive_heater.HeaterScreen;
import com.george_vi.electroenergetics.content.resistive_heater.ResistiveHeaterBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;

/** Окно уставки нагревателя (включается CEE_SCREEN=1): скриншот и клик по пресету «Heated». */
public class CEEHeaterScreenGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext c) {
        if (System.getenv("CEE_SCREEN") == null) return;
        BlockPos heater = new BlockPos(100, -60, 100);
        try (var world = c.worldBuilder().create()) {
            c.getInput().resizeWindow(1920, 1080);
            world.getConnection().waitForChunksRender();
            var srv = world.getServer();
            srv.runCommand("gamerule send_command_feedback false");
            srv.runCommand("time set 6000");
            srv.runCommand("gamemode creative @a");
            srv.runCommand("forceload add 94 94 106 106");
            srv.runCommand("setblock 100 -60 100 electroenergetics:resistive_heater[facing=south]");
            srv.runCommand("tp @a 100.5 -59 103.5");
            c.waitTicks(20);
            srv.runOnServer(s -> ((ResistiveHeaterBlockEntity) s.overworld().getBlockEntity(heater)).mode.setValue(46));
            c.waitTicks(20);

            c.setScreen(() -> new HeaterScreen(heater));
            c.waitTicks(10);
            c.takeScreenshot("heater_screen_46");

            // клик мышью по пресету «Heated (60)» настоящим событием ввода
            int[] click = c.computeOnClient(mc -> {
                Button b = ((HeaterScreen) mc.gui.screen()).presetButton(60);
                double gs = mc.getWindow().getGuiScale();
                return new int[]{(int) ((b.getX() + b.getWidth() / 2.0) * gs), (int) ((b.getY() + b.getHeight() / 2.0) * gs)};
            });
            c.getInput().setCursorPos(click[0], click[1]);
            c.waitTicks(3);
            c.getInput().holdMouseFor(0, 3);
            c.waitTicks(30);

            int[] server = {-1};
            srv.runOnServer(s -> server[0] = ((ResistiveHeaterBlockEntity) s.overworld().getBlockEntity(heater)).mode.getValue());
            if (server[0] != 60)
                throw new AssertionError("heater setpoint after clicking Heated preset: expected 60, got " + server[0]);
            c.runOnClient(mc -> mc.gui.setScreen(null));
            c.waitTicks(5);
        }
    }
}
