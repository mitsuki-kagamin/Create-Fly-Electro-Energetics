package com.george_vi.electroenergetics.test;

import com.george_vi.electroenergetics.content.resistive_heater.HeaterScreen;
import com.george_vi.electroenergetics.content.resistive_heater.ResistiveHeaterBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import com.zurrtum.create.client.foundation.gui.widget.IconButton;
import net.minecraft.core.BlockPos;

/**
 * Окно уставки нагревателя (включается CEE_SCREEN=1): открытие с текущей уставкой, скриншот,
 * программное изменение значения (отправка на сервер) и закрытие кликом по кнопке-галочке.
 */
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
            int[] opened = {-1};
            c.runOnClient(mc -> opened[0] = ((HeaterScreen) mc.gui.screen()).setpoint());
            if (opened[0] != 46)
                throw new AssertionError("screen opened with setpoint " + opened[0] + ", expected 46");
            c.takeScreenshot("heater_screen_46");

            // superheated: синяя пульсация последней зоны в двух фазах (сдвиг на полпериода = 10 тиков)
            c.runOnClient(mc -> ((HeaterScreen) mc.gui.screen()).setSetpoint(95));
            c.waitTicks(5);
            c.takeScreenshot("heater_screen_95_a");
            c.waitTicks(10);
            c.takeScreenshot("heater_screen_95_b");

            // программное изменение значения: сервер должен получить 60
            c.runOnClient(mc -> ((HeaterScreen) mc.gui.screen()).setSetpoint(60));
            c.waitTicks(30);
            int[] server = {-1};
            srv.runOnServer(s -> server[0] = ((ResistiveHeaterBlockEntity) s.overworld().getBlockEntity(heater)).mode.getValue());
            if (server[0] != 60)
                throw new AssertionError("heater setpoint after programmatic change: expected 60, got " + server[0]);

            // клик мышью по кнопке-галочке закрывает окно
            int[] click = c.computeOnClient(mc -> {
                IconButton b = ((HeaterScreen) mc.gui.screen()).confirmButton();
                double gs = mc.getWindow().getGuiScale();
                return new int[]{(int) ((b.getX() + b.getWidth() / 2.0) * gs), (int) ((b.getY() + b.getHeight() / 2.0) * gs)};
            });
            c.getInput().setCursorPos(click[0], click[1]);
            c.waitTicks(3);
            c.getInput().holdMouseFor(0, 3);
            c.waitTicks(10);
            boolean[] closed = {false};
            c.runOnClient(mc -> closed[0] = !(mc.gui.screen() instanceof HeaterScreen));
            if (!closed[0])
                throw new AssertionError("confirm button did not close the heater screen");
        }
    }
}
