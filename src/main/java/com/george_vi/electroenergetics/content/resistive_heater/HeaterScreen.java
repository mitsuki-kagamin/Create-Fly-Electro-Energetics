package com.george_vi.electroenergetics.content.resistive_heater;

import com.george_vi.electroenergetics.foundation.net.CEENetwork;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.client.catnip.gui.AbstractSimiScreen;
import com.zurrtum.create.client.catnip.gui.UIRenderHelper;
import com.zurrtum.create.client.catnip.gui.widget.AbstractSimiWidget;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.client.foundation.gui.AllIcons;
import com.zurrtum.create.client.foundation.gui.widget.IconButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

/**
 * Окно уставки нагревателя в стиле Create: большое число, горизонтальный ползунок 0..100 с зонами
 * (красная &lt;60, оранжевая 60–89, белая ≥90), круглая кнопка-галочка. Значение применяется сразу
 * (с троттлингом пакетами {@link SetHeaterSetpointPacket}) и сохраняется при закрытии.
 */
public class HeaterScreen extends AbstractSimiScreen {
    static final int WIDTH = 196;
    static final int HEIGHT = 54;
    static final int PANEL_BG = 0xEE121216;

    // Геометрия относительно левого верхнего угла окна
    static final int TRACK_X = 68;
    static final int TRACK_Y = 24;
    static final int TRACK_W = 96;
    static final int TRACK_H = 12;
    static final int STRIP_Y = 42;
    static final int STRIP_H = 4;
    static final int CONFIRM_X = 170;
    static final int CONFIRM_Y = 20;
    static final int CONFIRM_SIZE = 22;

    static final int C_TITLE = 0xFFDDDDDD;
    static final int C_NUMBER = 0xFFFBDC7D;
    static final int C_TICK = 0xFFFFFFFF;
    static final int C_BLACK = 0xFF000000;
    static final int C_TRACK_BG = 0xFF1B1B1F;
    static final int C_WARM = 0xFFB3262A;
    static final int C_HEATED = 0xFFF08A24;
    static final int C_SUPER = 0xFFEAF6FF;
    static final int C_SUPER_PULSE = 0xFF2F6BFF;
    static final int C_NUMBER_GLOW = 0xFF9FD8FF;
    /** Период пульсации superheated-зоны в тиках (20 тиков = 1 Гц). */
    static final float PULSE_PERIOD_TICKS = 20f;

    private final BlockPos pos;
    private int setpoint;
    private boolean dirty;
    private int cooldown;
    /** Счётчик тиков экрана: основа пульсации superheated-зоны. */
    private int ticks;

    private Slider slider;
    private IconButton confirm;

    public HeaterScreen(BlockPos pos) {
        super(Component.translatable("electroenergetics.gui.heater.title"));
        this.pos = pos;
        ResistiveHeaterBlockEntity be = heater();
        this.setpoint = be == null ? ResistiveHeaterBlockEntity.SETPOINT_DEFAULT : be.setpoint();
    }

    /** Текущая уставка на экране (то, что будет отправлено на сервер). */
    public int setpoint() {
        return setpoint;
    }

    /** Кнопка-галочка: клик закрывает окно и сохраняет значение. */
    public IconButton confirmButton() {
        return confirm;
    }

    /** Программное или пользовательское изменение значения; отправка на сервер троттлится. */
    public void setSetpoint(int value) {
        int next = Mth.clamp(value, 0, 100);
        if (next == setpoint) return;
        setpoint = next;
        dirty = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null)
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    AllSoundEvents.SCROLL_VALUE.getMainEvent(), SoundSource.PLAYERS, 0.25f, 1f, false);
    }

    @Override
    protected void init() {
        setWindowSize(WIDTH, HEIGHT);
        setWindowOffset(0, 0);
        super.init();

        // большая зона клика: вся полоса вместе с зонами под ползунком
        int hitTop = TRACK_Y - 4;
        int hitBottom = STRIP_Y + STRIP_H + 4;
        slider = addRenderableWidget(new Slider(guiLeft + TRACK_X, guiTop + hitTop, TRACK_W, hitBottom - hitTop));
        confirm = addRenderableWidget(new IconButton(guiLeft + CONFIRM_X, guiTop + CONFIRM_Y, CONFIRM_SIZE, CONFIRM_SIZE, AllIcons.I_CONFIRM));
        confirm.withCallback(this::onClose);
        confirm.setToolTip(Component.translatable("electroenergetics.gui.heater.done"));
    }

    @Override
    protected void renderWindowBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
        g.fill(0, 0, width, height, BACKGROUND_COLOR.getRGB());
    }

    @Override
    protected void renderWindow(@NotNull GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
        int x = guiLeft;
        int y = guiTop;
        g.fill(x, y, x + WIDTH, y + HEIGHT, PANEL_BG);
        brassFrame(g, x - 3, y - 3, WIDTH + 6, HEIGHT + 6);

        // Заголовок
        g.centeredText(font, title, x + WIDTH / 2, y + 7, C_TITLE);

        // Крупное число уставки (мгновенно отражает текущее значение)
        String number = setpoint + "°";
        boolean superheated = setpoint >= ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED;
        float pulse = pulse(partialTicks);
        g.pose().pushMatrix();
        g.pose().translate(x + 12, y + 20);
        g.pose().scale(2f, 2f);
        if (superheated) {
            // голубое свечение: синяя копия за золотым числом, сдвинутая на 1 единицу во все стороны
            int glow = ((int) (pulse * 0.7f * 255) << 24) | (C_NUMBER_GLOW & 0x00FFFFFF);
            g.text(font, number, -1, 0, glow, false);
            g.text(font, number, 1, 0, glow, false);
            g.text(font, number, 0, -1, glow, false);
            g.text(font, number, 0, 1, glow, false);
        }
        g.text(font, number, 0, 0, C_NUMBER, false);
        g.pose().popMatrix();
        if (mouseX >= x + 8 && mouseX < x + 8 + 56 && mouseY >= y + 18 && mouseY < y + 18 + 22) {
            g.setComponentTooltipForNextFrame(font, java.util.List.of(
                    Component.translatable("electroenergetics.gui.heater.thresholds",
                            ResistiveHeaterBlockEntity.SETPOINT_HEATED, ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED)), mouseX, mouseY);
        }

        // Полоса зон под ползунком
        int sx = x + TRACK_X;
        int sy = y + STRIP_Y;
        int t60 = px(ResistiveHeaterBlockEntity.SETPOINT_HEATED);
        int t90 = px(ResistiveHeaterBlockEntity.SETPOINT_SUPERHEATED);
        g.fill(sx, sy, sx + t60, sy + STRIP_H, C_WARM);
        g.fill(sx + t60, sy, sx + t90, sy + STRIP_H, C_HEATED);
        int superColor = superheated ? lerpColor(C_SUPER, C_SUPER_PULSE, pulse) : C_SUPER;
        g.fill(sx + t90, sy, sx + TRACK_W, sy + STRIP_H, superColor);
        g.fill(sx + t60, sy - 1, sx + t60 + 1, sy + STRIP_H + 1, C_TICK);
        g.fill(sx + t90, sy - 1, sx + t90 + 1, sy + STRIP_H + 1, C_TICK);
    }

    /** Рамка из латуни Create (как у ValueSettingsScreen). */
    static void brassFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        AllGuiTextures.BRASS_FRAME_TL.render(g, x, y);
        AllGuiTextures.BRASS_FRAME_TR.render(g, x + w - 4, y);
        AllGuiTextures.BRASS_FRAME_BL.render(g, x, y + h - 4);
        AllGuiTextures.BRASS_FRAME_BR.render(g, x + w - 4, y + h - 4);
        UIRenderHelper.drawStretched(g, x, y + 4, 3, h - 8, AllGuiTextures.BRASS_FRAME_LEFT);
        UIRenderHelper.drawStretched(g, x + w - 3, y + 4, 3, h - 8, AllGuiTextures.BRASS_FRAME_RIGHT);
        UIRenderHelper.drawCropped(g, x + 4, y, w - 8, 3, AllGuiTextures.BRASS_FRAME_TOP);
        UIRenderHelper.drawCropped(g, x + 4, y + h - 3, w - 8, 3, AllGuiTextures.BRASS_FRAME_BOTTOM);
    }

    /** Плавная пульсация 0..1 с периодом {@link #PULSE_PERIOD_TICKS} тиков (≈1 Гц), по тикам и частичному тику экрана. */
    private float pulse(float partialTicks) {
        double phase = (ticks + partialTicks) * 2 * Math.PI / PULSE_PERIOD_TICKS;
        return (float) (Math.sin(phase) + 1) / 2f;
    }

    private static int lerpColor(int from, int to, float t) {
        float k = Mth.clamp(t, 0f, 1f);
        int a = (int) Mth.lerp(k, from >>> 24, to >>> 24);
        int r = (int) Mth.lerp(k, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int gr = (int) Mth.lerp(k, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = (int) Mth.lerp(k, from & 0xFF, to & 0xFF);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static int px(int value) {
        return (int) Math.round(value * TRACK_W / 100.0);
    }

    private ResistiveHeaterBlockEntity heater() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return mc.level.getBlockEntity(pos) instanceof ResistiveHeaterBlockEntity be ? be : null;
    }

    private void flush() {
        CEENetwork.sendToServer(new SetHeaterSetpointPacket(pos, setpoint));
        dirty = false;
        cooldown = 3;
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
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
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP -> setSetpoint(setpoint + step);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_DOWN -> setSetpoint(setpoint - step);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_E -> onClose();
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** Колесо работает в любом месте окна сразу после открытия, без клика и фокуса. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = Minecraft.getInstance().hasShiftDown() ? 10 : 1;
        setSetpoint(setpoint + (scrollY > 0 ? step : -step));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Ползунок: клик в любую точку полосы ставит значение, перетаскивание плавное. */
    private final class Slider extends AbstractSimiWidget {
        Slider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.translatable("electroenergetics.gui.heater.slider"));
        }

        @Override
        protected void doRender(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
            int tx = getX();
            int ty = getY() + 4;
            // утопленная дорожка и ручка Create
            UIRenderHelper.drawStretched(g, tx - 1, ty - 1, TRACK_W + 2, TRACK_H + 2, AllGuiTextures.VALUE_SETTINGS_BAR_BG);
            g.fill(tx, ty, tx + TRACK_W, ty + TRACK_H, C_TRACK_BG);
            int kx = tx + px(setpoint);
            AllGuiTextures.VALUE_SETTINGS_CURSOR_LEFT.render(g, kx - 4, ty - 1);
            UIRenderHelper.drawCropped(g, kx - 1, ty - 1, 2, TRACK_H + 2, AllGuiTextures.VALUE_SETTINGS_CURSOR);
            AllGuiTextures.VALUE_SETTINGS_CURSOR_RIGHT.render(g, kx + 1, ty - 1);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            setFromMouse(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
            setFromMouse(event.x());
        }

        private void setFromMouse(double mouseX) {
            setSetpoint((int) Math.round((mouseX - getX()) * 100.0 / TRACK_W));
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
