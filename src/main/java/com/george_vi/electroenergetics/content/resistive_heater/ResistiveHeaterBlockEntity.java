package com.george_vi.electroenergetics.content.resistive_heater;

import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import com.zurrtum.create.catnip.math.VecHelper;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.george_vi.electroenergetics.foundation.scroll_value.IntServerScrollValueBehaviour;
import com.zurrtum.create.client.foundation.item.TooltipHelper;
import com.george_vi.electroenergetics.CreateElectroEnergetics;
import com.zurrtum.create.client.foundation.utility.CreateLang;
import com.zurrtum.create.client.catnip.lang.Lang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.ValueOutput;

import net.minecraft.world.level.storage.ValueInput;

import com.george_vi.electroenergetics.config.CEEConfigs;
import com.zurrtum.create.client.api.goggles.IHaveGoggleInformation;
import com.zurrtum.create.content.processing.burner.BlazeBurnerBlock;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.catnip.animation.LerpedFloat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class ResistiveHeaterBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public float heat;
    public float voltage;
    /** Для очков: напряжение и мощность, синхронизируются клиенту с троттлингом. */
    public float syncedVoltage;
    public float syncedPower;
    private float lastSentPower = -1;
    /** Есть ли напряжение на клеммах (синхронизируется клиенту для индикатора). */
    public boolean powered;
    public LerpedFloat smoothPowered = LerpedFloat.linear();
    public float prevSentHeat;
    public LerpedFloat smoothHeat = LerpedFloat.linear();

    public ResistiveHeaterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Уставка температуры, выбираемая игроком на блоке: 0..100. Нагрев идёт до уставки и там держится. */
    public IntServerScrollValueBehaviour mode;

    public static final int SETPOINT_DEFAULT = 60;
    public static final int SETPOINT_HEATED = 60;
    public static final int SETPOINT_SUPERHEATED = 90;

    @Override
    public void addBehaviours(List<BlockEntityBehaviour<?>> behaviours) {
        mode = new IntServerScrollValueBehaviour(this, 0, 100, SETPOINT_DEFAULT);
        behaviours.add(mode);
    }

    public boolean isSuperheatedMode() {
        return mode != null && mode.getValue() >= SETPOINT_SUPERHEATED;
    }

    /** Подпись значения шкалы и ярлыка на блоке: коротко, только градусы (зоны heated/superheated указаны в заголовке). */
    public static String modeName(int value) {
        return value + "°";
    }

    public int setpoint() {
        return mode == null ? SETPOINT_DEFAULT : mode.getValue();
    }

    public static class ValueBox extends ValueBoxTransform.Sided {
        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(8, 9, 16);
        }

        /** Настройки на лицевой стороне, клеммы с обратной: доска не перехватывает клики катушкой по клеммам. */
        @Override
        protected boolean isSideActive(BlockState state, Direction direction) {
            return direction == state.getValue(ResistiveHeaterBlock.FACING).getOpposite();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide()) {
            smoothHeat.tickChaser();
            smoothPowered.tickChaser();
            return;
        }

        BlazeBurnerBlock.HeatLevel heatLevel = calculateHeatLevel(heat);
        if (getBlockState().getValue(ResistiveHeaterBlock.HEAT_LEVEL) != heatLevel) {
            level.setBlockAndUpdate(worldPosition, getBlockState()
                    .setValue(ResistiveHeaterBlock.HEAT_LEVEL, heatLevel)
                    .setValue(ResistiveHeaterBlock.LIT, heatLevel != BlazeBurnerBlock.HeatLevel.NONE));
            notifyUpdate();
        }
    }

    @Override
    protected void write(ValueOutput tag, boolean clientPacket) {
        super.write(tag, clientPacket);
        tag.putFloat("Heat", heat);
        tag.putBoolean("Powered", powered);
        if (!clientPacket)
            tag.putBoolean("SetpointV2", true);
        tag.putFloat("SyncVoltage", syncedVoltage);
        tag.putFloat("SyncPower", syncedPower);
        if (!clientPacket)
            tag.putFloat("Voltage", voltage);
    }

    @Override
    protected void read(ValueInput tag, boolean clientPacket) {
        super.read(tag, clientPacket);
        heat = tag.getFloatOr("Heat", 0f);
        powered = tag.getBooleanOr("Powered", false);
        syncedVoltage = tag.getFloatOr("SyncVoltage", 0f);
        syncedPower = tag.getFloatOr("SyncPower", 0f);
        if (!clientPacket)
            voltage = tag.getFloatOr("Voltage", 0f);
        // миграция: раньше здесь хранился режим 0 = Heated, 1 = Superheated; теперь уставка 0..100
        if (!clientPacket && !tag.getBooleanOr("SetpointV2", false) && mode != null)
            mode.setValue(mode.getValue() >= 1 ? SETPOINT_SUPERHEATED : SETPOINT_HEATED);
        else
            smoothHeat.chase(heat, 0.02, LerpedFloat.Chaser.LINEAR);
        if (clientPacket)
            smoothPowered.chase(powered ? 1 : 0, 0.07, LerpedFloat.Chaser.LINEAR);

    }

    public void setVoltage(float voltage) {
        this.voltage = voltage;
        boolean nowPowered = voltage > 1f;
        if (nowPowered != powered) {
            powered = nowPowered;
            sendData();
        }
        float power = (float) (voltage * voltage / CEEConfigs.server().resistanceValues.resistiveHeaterResistance.get());


        syncedVoltage = voltage;
        syncedPower = power;
        if (lastSentPower < 0 || Math.abs(power - lastSentPower) > Math.max(2f, lastSentPower * 0.05f)) {
            lastSentPower = power;
            sendData();
        }
        // термостат: греем только пока нагрев ниже уставки (небольшой запас, чтобы порог рецепта не дребезжал)
        if (heat < setpoint() / 100f + 0.03f)
            heat += Mth.clamp(power / 16000, 0, 1) * 0.05f;
        heat *= 0.977f;
        heat = Mth.clamp(heat, 0, 1);
        if ((prevSentHeat < 0.05) != (heat < 0.05) ||
                Math.abs(prevSentHeat - heat) > 0.05) {
            sendData();
            prevSentHeat = heat;
        }
    }

    /** Пороги нагрева: режим Heated не поднимается выше KINDLED, а для SEETHING (superheated) нужен нагрев повыше. */
    public static final float HEATED_AT = 0.6f;
    public static final float SUPERHEATED_AT = 0.9f;

    public BlazeBurnerBlock.HeatLevel calculateHeatLevel(float heat) {
        if (isSuperheatedMode() && heat >= SUPERHEATED_AT)
            return BlazeBurnerBlock.HeatLevel.SEETHING;
        if (heat >= HEATED_AT)
            return BlazeBurnerBlock.HeatLevel.KINDLED;
        if (heat >= 0.2)
            return BlazeBurnerBlock.HeatLevel.FADING;
        if (heat >= 0.1)
            return BlazeBurnerBlock.HeatLevel.SMOULDERING;
        return BlazeBurnerBlock.HeatLevel.NONE;
    }

    /** Название режима для игрока: при каком уровне нагрева что получает рецепт Create. */
    public static String modeKey(BlazeBurnerBlock.HeatLevel level) {
        return switch (level) {
            case NONE -> "off";
            case SMOULDERING, FADING -> "warming";
            case KINDLED -> "heated";
            case SEETHING -> "superheated";
        };
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        BlazeBurnerBlock.HeatLevel level = getBlockState().getValue(ResistiveHeaterBlock.HEAT_LEVEL);
        CreateLang.translate("gui.gauge.info_header").forGoggles(tooltip);
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.mode").style(ChatFormatting.GRAY).forGoggles(tooltip);
        ChatFormatting color = switch (level) {
            case NONE -> ChatFormatting.DARK_GRAY;
            case SMOULDERING, FADING -> ChatFormatting.RED;
            case KINDLED -> ChatFormatting.GOLD;
            case SEETHING -> ChatFormatting.AQUA;
        };
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.mode." + modeKey(level)).style(color).forGoggles(tooltip, 1);
        // 2. Нагрев: шкала, градусы и уставка
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.heat").style(ChatFormatting.GRAY).forGoggles(tooltip);
        Lang.builder(CreateElectroEnergetics.ID).text(TooltipHelper.makeProgressBar(10, Math.round(Mth.clamp(heat, 0, 1) * 10)))
                .space().add(CreateLang.number(Math.round(heat * 100))).text("°").style(color)
                .add(Component.literal(" / " + setpoint() + "°").withStyle(ChatFormatting.DARK_GRAY)).forGoggles(tooltip, 1);
        // 3. Пороги для рецептов
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.thresholds", SETPOINT_HEATED, SETPOINT_SUPERHEATED).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        // 4. Электрика
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.electric").style(ChatFormatting.GRAY).forGoggles(tooltip);
        float amps = syncedVoltage > 0.5f ? syncedPower / syncedVoltage : 0f;
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.voltage", String.format(java.util.Locale.ROOT, "%.1f", syncedVoltage)).style(ChatFormatting.AQUA).forGoggles(tooltip, 1);
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.current", String.format(java.util.Locale.ROOT, "%.2f", amps)).style(ChatFormatting.AQUA).forGoggles(tooltip, 1);
        Lang.builder(CreateElectroEnergetics.ID).translate("resistive_heater.power", String.format(java.util.Locale.ROOT, "%.0f", syncedPower)).style(ChatFormatting.AQUA).forGoggles(tooltip, 1);
        return true;
    }
}
