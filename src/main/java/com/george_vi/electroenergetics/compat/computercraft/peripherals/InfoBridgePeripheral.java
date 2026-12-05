package com.george_vi.electroenergetics.compat.computercraft.peripherals;

import com.george_vi.electroenergetics.content.info.InfoBridgeBlock;
import com.george_vi.electroenergetics.content.info.InfoBridgeBlockEntity;
import com.zurrtum.create.compat.computercraft.implementation.peripherals.SyncedPeripheral;
import com.zurrtum.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.zurrtum.create.content.contraptions.pulley.PulleyBlockEntity;
import com.zurrtum.create.content.kinetics.base.KineticBlockEntity;
import com.zurrtum.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.zurrtum.create.content.kinetics.speedController.SpeedControllerBlockEntity;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Мост: аналог Digital Adapter (Create Crafts & Additions), но с проверкой аргументов:
 * неизвестная сторона и отсутствующий блок дают понятную ошибку, а не молча «север» и 0.
 * Стороны: up/top, down/bottom, north, south, east, west, а также front/back/left/right относительно мостa.
 */
public class InfoBridgePeripheral extends SyncedPeripheral<InfoBridgeBlockEntity> {
    public static final String TYPE = "ElectroEnergetics_InfoBridge";
    private static final List<String> SIDES = List.of("up", "down", "north", "south", "east", "west", "front", "back", "left", "right");
    private static final int MAX_SPEED = 256;

    public InfoBridgePeripheral(InfoBridgeBlockEntity blockEntity) {
        super(blockEntity);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    private Direction side(String name) throws LuaException {
        Direction facing = blockEntity.getBlockState().getValue(InfoBridgeBlock.FACING);
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "up", "top" -> Direction.UP;
            case "down", "bottom" -> Direction.DOWN;
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            case "front" -> facing;
            case "back" -> facing.getOpposite();
            case "left" -> facing.getCounterClockWise();
            case "right" -> facing.getClockWise();
            default -> throw new LuaException("Unknown side '" + name + "', expected one of " + SIDES);
        };
    }

    private BlockEntity target(String name) throws LuaException {
        var level = blockEntity.getLevel();
        if (level == null)
            throw new LuaException("Bridge is not in a level");
        BlockEntity be = level.getBlockEntity(blockEntity.getBlockPos().relative(side(name)));
        if (be == null)
            throw new LuaException("No block entity on side '" + name + "'");
        return be;
    }

    private <T> T target(String name, Class<T> type, String what) throws LuaException {
        BlockEntity be = target(name);
        if (!type.isInstance(be))
            throw new LuaException("Side '" + name + "' is not " + what);
        return type.cast(be);
    }

    @LuaFunction
    public final List<String> getSides() {
        return SIDES;
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> inspect(String side) throws LuaException {
        Direction dir = side(side);
        var level = blockEntity.getLevel();
        var pos = blockEntity.getBlockPos().relative(dir);
        BlockState state = level.getBlockState(pos);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("block", state.getBlock().builtInRegistryHolder().key().identifier().toString());
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            out.put("entity", be.getClass().getSimpleName());
            if (be instanceof KineticBlockEntity k)
                out.put("speed", (double) k.getSpeed());
        }
        return out;
    }

    // --- Кинетика ---

    @LuaFunction(mainThread = true)
    public final double getKineticSpeed(String side) throws LuaException {
        return target(side, KineticBlockEntity.class, "a kinetic block").getSpeed();
    }

    @LuaFunction(mainThread = true)
    public final double getKineticStress(String side) throws LuaException {
        return target(side, StressGaugeBlockEntity.class, "a stressometer").getNetworkStress();
    }

    @LuaFunction(mainThread = true)
    public final double getKineticCapacity(String side) throws LuaException {
        return target(side, StressGaugeBlockEntity.class, "a stressometer").getNetworkCapacity();
    }

    @LuaFunction(mainThread = true)
    public final int getTargetSpeed(String side) throws LuaException {
        return target(side, SpeedControllerBlockEntity.class, "a rotation speed controller").targetSpeed.getValue();
    }

    @LuaFunction(mainThread = true)
    public final void setTargetSpeed(String side, int speed) throws LuaException {
        if (speed < -MAX_SPEED || speed > MAX_SPEED)
            throw new LuaException("Speed must be in -" + MAX_SPEED + ".." + MAX_SPEED);
        target(side, SpeedControllerBlockEntity.class, "a rotation speed controller").targetSpeed.setValue(speed);
    }

    @LuaFunction(mainThread = true)
    public final double getBearingAngle(String side) throws LuaException {
        return target(side, MechanicalBearingBlockEntity.class, "a mechanical bearing").getInterpolatedAngle(0.5f);
    }

    @LuaFunction(mainThread = true)
    public final double getPulleyDistance(String side) throws LuaException {
        return target(side, PulleyBlockEntity.class, "a rope pulley").getInterpolatedOffset(0.5f);
    }

    // --- Текст для Display Link (сохраняется) ---

    @LuaFunction(mainThread = true)
    public final void print(String text) {
        blockEntity.lines[blockEntity.currentLine - 1] = text.length() > InfoBridgeBlockEntity.MAX_LINE_LENGTH ? text.substring(0, InfoBridgeBlockEntity.MAX_LINE_LENGTH) : text;
        if (blockEntity.currentLine < InfoBridgeBlockEntity.MAX_LINES)
            blockEntity.currentLine++;
        blockEntity.changed();
    }

    @LuaFunction(mainThread = true)
    public final void clear() {
        java.util.Arrays.fill(blockEntity.lines, "");
        blockEntity.currentLine = 1;
        blockEntity.changed();
    }

    @LuaFunction(mainThread = true)
    public final void clearLine() {
        blockEntity.lines[blockEntity.currentLine - 1] = "";
        blockEntity.changed();
    }

    @LuaFunction(mainThread = true)
    public final void setLine(int line) throws LuaException {
        if (line < 1 || line > InfoBridgeBlockEntity.MAX_LINES)
            throw new LuaException("Line must be in 1.." + InfoBridgeBlockEntity.MAX_LINES);
        blockEntity.currentLine = line;
        blockEntity.changed();
    }

    @LuaFunction
    public final int getLine() {
        return blockEntity.currentLine;
    }

    @LuaFunction
    public final int getMaxLines() {
        return InfoBridgeBlockEntity.MAX_LINES;
    }

    @LuaFunction(mainThread = true)
    public final List<String> getLines() {
        return List.of(blockEntity.lines);
    }
}
