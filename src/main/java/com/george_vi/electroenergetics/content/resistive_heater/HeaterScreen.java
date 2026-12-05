package com.george_vi.electroenergetics.content.resistive_heater;

import com.george_vi.electroenergetics.foundation.net.CEENetwork;
import com.zurrtum.create.AllSoundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Окно уставки электрического нагревателя: ползунок 0..100 с цветовыми зонами, живая панель нагрева и электрики.
 * Изменения уходят на сервер пакетом {@link SetHeaterSetpointPacket} (с троттлингом и при закрытии).
 */
public class HeaterScreen extends Screen {
    static final int WIDTH = 360;
    static final int HEIGHT = 228;

    // Геометрия относительно левого верхнего угла окна
    static final int TRACK_X = 18;
    static final int TRACK_Y = 64;
    static final int TRACK_W = 324;
    static final int TRACK_H = 12;
    static final int PANEL_Y = 96;
    static final int BUTTONS_Y = 158;
    static final int DONE_Y = 200;

    static final int[] PRESETS = {0, 60, 90};

    static final int C_PANEL_EDGE = 0xFF4A4A58;
    static final int C_PANEL = 0xF0141419;
    static final int C_PANEL_HI = 0xFF2C2C38;
    static final int C_SUBPANEL = 0xFF0B0B0F;
    static final int C_SUBPANEL_EDGE = 0xFF30303C;
    static final int C_BLACK = 0xFF000000;
    static final int C_TEXT = 0xFFFFFFFF;
    static final int C_LABEL = 0xFFA6A6B4;
    static final int C_HINT = 0xFF7A7A8A;
    static final int C_BAR_BG = 0xFF2A2A34;
    static final int C_SUPPLY = 0xFF66F0FF;

    static final int C_WARM_TOP = 0xFF9C2A2A, C_WARM_BOT = 0xFF5A1313;
    static final int C_HEAT_TOP = 0xFFFFB24A, C_HEAT_BOT = 0xFFD96A1C;
    static final int C_SUPER_TOP = 0xFFFFFFFF, C_SUPER_BOT = 0xFFB4DAF2;
    static final int C_WARM_TITLE = 0xFFFF7070, C_HEAT_TITLE = 0xFFFFB24A, C_SUPER_TITLE = 0xFFE6F7FF;

    static final int C_STATE_OFF = 0xFF8A8A96;
    static final int C_STATE_WARMING = 0xFFFF5F5F;
    static final int C_STATE_HEATED = 0xFFFFAA33;
    static final int C_STATE_SUPERHEATED = 0xFF66F0FF;

    private final BlockPos pos;
    private int setpoint;
    private boolean dirty;
    private int cooldown;

    private int left;
    private int top;
    private Slider slider;
    private final Button[] presetButtons = new Button[PRESETS.length];

    public HeaterScreen(BlockPos pos) {
        super(Minecraft.getInstance(), Minecraft.getInstance().font, Component.translatable("electroenergetics.gui.heater.title"));
        this.pos = pos;
        ResistiveHeaterBlockEntity be = heater();
        this.setpoint = be == null ? ResistiveHeaterBlockEntity.SETPOINT_DEFAULT : be.setpoint();
    }

    /** Значение ползунка на экране (то, что будет отправлено на сервер). */
    public int setpoint() {
        return setpoint;
    }

    /** Кнопка пресета с указанным значением (для тестов и отладки). */
    public Button presetButton(int value) {
        for (int i = 0; i < PRESETS.length; i++)
            if (PRESETS[i] == value) return presetButtons[i];
        return null;
    }

    /** Пересчёт значения из координаты X на ползунке. */
    void setFromTrackX(double mouseX) {
        int trackX = left + TRACK_X;
        setSetpoint((int) Math.round((mouseX - trackX) * 100.0 / TRACK_W));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;

        slider = addRenderableWidget(new Slider(left + TRACK_X, top + TRACK_Y - 4, TRACK_W, TRACK_H + 8));

        int[] xs = {left + 12, left + 126, left + 240};
        String[] keys = {"off", "heated", "superheated"};
        for (int i = 0; i < PRESETS.length; i++) {
            int value = PRESETS[i];
            presetButtons[i] = addRenderableWidget(Button.builder(
                    Component.translatable("electroenergetics.gui.heater.preset." + keys[i]),
                    b -> setSetpoint(value)
            ).bounds(xs[i], top + BUTTONS_Y, 108, 20).build());
        }

        addRenderableWidget(Button.builder(Component.translatable("electroenergetics.gui.heater.done"), b -> onClose())
                .bounds(left + WIDTH - 12 - 100, top + DONE_Y, 100, 20).build());
    }

    @Override
    public void extractBackground(@NotNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractTransparentBackground(g);
        drawWindow(g, partialTick);
    }

    private void drawWindow(GuiGraphicsExtractor g, float partialTick) {
        ResistiveHeaterBlockEntity be = heater();
        int x = left;
        int y = top;
        Font font = this.font;

        panel(g, x, y, WIDTH, HEIGHT);

        // Заголовок
        g.text(font, title, x + (WIDTH - font.width(title)) / 2, y + 8, C_TEXT);

        // Крупная подпись уставки и пояснение к зоне
        int zone = zone(setpoint);
        String readout = Component.translatable("electroenergetics.gui.heater.degrees", setpoint).getString();
        g.pose().pushMatrix();
        g.pose().translate(x + TRACK_X, y + 20);
        g.pose().scale(2f, 2f);
        g.text(font, readout, 0, 0, C_TEXT);
        g.pose().popMatrix();
        g.text(font, Component.translatable("electroenergetics.gui.heater.zone." + ZONE_KEYS[zone]), x + 104, y + 22, zoneTitleColor(zone));
        g.text(font, Component.translatable("electroenergetics.gui.heater.zone." + ZONE_KEYS[zone] + "_hint"), x + 104, y + 34, C_LABEL);

        // Подписи шкалы: концы и отметки порогов рецептов
        int trackX = x + TRACK_X;
        int labelY = y + TRACK_Y + TRACK_H + 8;
        g.text(font, "0", trackX, labelY, C_LABEL);
        String end = "100";
        g.text(font, end, trackX + TRACK_W - font.width(end), labelY, C_LABEL);
        for (int t : new int[]{ResistiveHeaterBlockEntity.SETPOINT_HEATED, ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED}) {
            String s = Integer.toString(t);
            int tx = trackX + px(t);
            g.text(font, s, tx - font.width(s) / 2, labelY, C_TEXT);
        }

        // Живая панель
        int px0 = x + 8;
        int py0 = y + PANEL_Y;
        int pw = WIDTH - 16;
        int ph = 54;
        g.fill(px0, py0, px0 + pw, py0 + ph, C_SUBPANEL_EDGE);
        g.fill(px0 + 1, py0 + 1, px0 + pw - 1, py0 + ph - 1, C_SUBPANEL);

        float heat = be == null ? 0f : Mth.clamp(be.heat, 0f, 1f);
        float smoothHeat = be == null ? 0f : Mth.clamp(be.smoothHeat.getValue(partialTick), 0f, 1f);
        String stateKey = be == null ? "off" : ResistiveHeaterBlockEntity.modeKey(be.calculateHeatLevel(be.heat));
        int stateColor = stateColor(stateKey);

        // Нагрев: полоса, значение и отметка уставки
        int rowHeatY = py0 + 7;
        g.text(font, Component.translatable("electroenergetics.gui.heater.heat"), px0 + 8, rowHeatY, C_LABEL);
        int barX = x + 64;
        int barW = 200;
        int barY = rowHeatY - 1;
        int barH = 9;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, C_BLACK);
        g.fill(barX, barY, barX + barW, barY + barH, C_BAR_BG);
        int fill = Math.round(smoothHeat * barW);
        if (fill > 0) {
            g.fill(barX, barY, barX + fill, barY + barH, stateColor);
            g.fill(barX, barY, barX + fill, barY + 1, 0x66FFFFFF);
        }
        int markX = barX + Math.round(setpoint * barW / 100f);
        g.fill(markX, barY - 3, markX + 1, barY + barH + 3, C_TEXT);
        String heatValue = Math.round(heat * 100) + "°";
        g.text(font, heatValue, x + WIDTH - 16 - font.width(heatValue), rowHeatY, stateColor);

        // Состояние
        int rowStateY = py0 + 23;
        g.text(font, Component.translatable("electroenergetics.gui.heater.state"), px0 + 8, rowStateY, C_LABEL);
        Component stateName = Component.translatable("electroenergetics.gui.heater.state." + stateKey);
        g.text(font, stateName, x + WIDTH - 16 - font.width(stateName), rowStateY, stateColor);

        // Электрика
        float voltage = be == null ? 0f : be.syncedVoltage;
        float power = be == null ? 0f : be.syncedPower;
        float amps = voltage > 0.5f ? power / voltage : 0f;
        int rowSupplyY = py0 + 39;
        g.text(font, Component.translatable("electroenergetics.gui.heater.supply"), px0 + 8, rowSupplyY, C_LABEL);
        g.text(font, Component.translatable("electroenergetics.gui.heater.voltage", String.format(Locale.ROOT, "%.1f", voltage)), x + 64, rowSupplyY, C_SUPPLY);
        g.text(font, Component.translatable("electroenergetics.gui.heater.current", String.format(Locale.ROOT, "%.2f", amps)), x + 150, rowSupplyY, C_SUPPLY);
        g.text(font, Component.translatable("electroenergetics.gui.heater.power", String.format(Locale.ROOT, "%.0f", power)), x + 236, rowSupplyY, C_SUPPLY);

        // Подсказка управления
        g.text(font, Component.translatable("electroenergetics.gui.heater.hint"), x + 16, y + DONE_Y + 6, C_HINT);
    }

    /** Ползунок рисуется сам (зоны, отметки, ручка); подписи — в {@link #drawWindow}. */
    private void drawTrack(GuiGraphicsExtractor g, int x0, int y0) {
        g.fill(x0 - 1, y0 - 1, x0 + TRACK_W + 1, y0 + TRACK_H + 1, C_BLACK);
        int t60 = px(ResistiveHeaterBlockEntity.SETPOINT_HEATED);
        int t90 = px(ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED);
        g.fillGradient(x0, y0, x0 + t60, y0 + TRACK_H, C_WARM_TOP, C_WARM_BOT);
        g.fillGradient(x0 + t60, y0, x0 + t90, y0 + TRACK_H, C_HEAT_TOP, C_HEAT_BOT);
        g.fillGradient(x0 + t90, y0, x0 + TRACK_W, y0 + TRACK_H, C_SUPER_TOP, C_SUPER_BOT);
        // границы зон и отметки порогов
        g.fill(x0 + t60, y0, x0 + t60 + 1, y0 + TRACK_H, C_BLACK);
        g.fill(x0 + t90, y0, x0 + t90 + 1, y0 + TRACK_H, C_BLACK);
        g.fill(x0 + t60, y0 - 4, x0 + t60 + 1, y0 + TRACK_H + 4, C_TEXT);
        g.fill(x0 + t90, y0 - 4, x0 + t90 + 1, y0 + TRACK_H + 4, C_TEXT);
        // ручка
        int kx = x0 + px(setpoint);
        g.fill(kx - 4, y0 - 4, kx + 4, y0 + TRACK_H + 4, C_BLACK);
        g.fill(kx - 3, y0 - 3, kx + 3, y0 + TRACK_H + 3, 0xFFF2F2F2);
        g.fill(kx - 3, y0 + TRACK_H / 2, kx + 3, y0 + TRACK_H + 3, 0xFFB8B8C4);
    }

    private static int px(int value) {
        return (int) Math.round(value * TRACK_W / 100.0);
    }

    static final String[] ZONE_KEYS = {"warmup", "heated", "superheated"};

    static int zone(int value) {
        return value < ResistiveHeaterBlockEntity.SETPOINT_HEATED ? 0
                : value < ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED ? 1 : 2;
    }

    private static int zoneTitleColor(int zone) {
        return switch (zone) {
            case 0 -> C_WARM_TITLE;
            case 1 -> C_HEAT_TITLE;
            default -> C_SUPER_TITLE;
        };
    }

    private static int stateColor(String key) {
        return switch (key) {
            case "warming" -> C_STATE_WARMING;
            case "heated" -> C_STATE_HEATED;
            case "superheated" -> C_STATE_SUPERHEATED;
            default -> C_STATE_OFF;
        };
    }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, C_BLACK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, C_PANEL_EDGE);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, C_PANEL);
        g.fill(x + 2, y + 2, x + w - 2, y + 4, C_PANEL_HI);
    }

    private ResistiveHeaterBlockEntity heater() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return mc.level.getBlockEntity(pos) instanceof ResistiveHeaterBlockEntity be ? be : null;
    }

    private void setSetpoint(int value) {
        int next = Mth.clamp(value, 0, 100);
        if (next == setpoint) return;
        setpoint = next;
        dirty = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null)
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    AllSoundEvents.SCROLL_VALUE.getMainEvent(), SoundSource.PLAYERS, 0.25f, 1f, false);
    }

    private void flush() {
        CEENetwork.sendToServer(new SetHeaterSetpointPacket(pos, setpoint));
        dirty = false;
        cooldown = 5;
    }

    @Override
    public void tick() {
        super.tick();
        if (heater() == null && Minecraft.getInstance().level != null) {
            onClose();
            return;
        }
        if (cooldown > 0) cooldown--;
        if (dirty && cooldown == 0) flush();
    }

    @Override
    public void removed() {
        if (dirty) flush();
        super.removed();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int step = event.hasShiftDown() ? 10 : 1;
        switch (event.key()) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP -> {
                setSetpoint(setpoint + step);
                return true;
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_DOWN -> {
                setSetpoint(setpoint - step);
                return true;
            }
            default -> {
                return super.keyPressed(event);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (slider != null && slider.isMouseOver(mouseX, mouseY)) {
            int step = Minecraft.getInstance().hasShiftDown() ? 10 : 1;
            setSetpoint(setpoint + (scrollY > 0 ? step : -step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Ползунок 0..100: перетаскивание мышью, колесо и стрелки обрабатывает экран. */
    private final class Slider extends AbstractWidget {
        Slider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.translatable("electroenergetics.gui.heater.slider"));
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            drawTrack(g, getX(), getY() + 4);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            setFromTrackX(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
            setFromTrackX(event.x());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
