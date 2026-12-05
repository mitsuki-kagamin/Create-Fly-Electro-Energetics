package com.george_vi.electroenergetics.content.info;

import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Arrays;
import java.util.List;

public class InfoBridgeBlockEntity extends SmartBlockEntity {
    public static final int MAX_LINES = 16;
    public static final int MAX_LINE_LENGTH = 128;

    /** Текстовый буфер для Display Link (в отличие от Digital Adapter из Crafts & Additions, сохраняется). */
    public final String[] lines = new String[MAX_LINES];
    public int currentLine = 1;

    public InfoBridgeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        Arrays.fill(lines, "");
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour<?>> behaviours) {
    }

    public void changed() {
        setChanged();
        sendData();
    }

    @Override
    protected void write(ValueOutput tag, boolean clientPacket) {
        super.write(tag, clientPacket);
        tag.putInt("Line", currentLine);
        for (int i = 0; i < MAX_LINES; i++)
            tag.putString("L" + i, lines[i]);
    }

    @Override
    protected void read(ValueInput tag, boolean clientPacket) {
        super.read(tag, clientPacket);
        currentLine = Math.max(1, Math.min(MAX_LINES, tag.getIntOr("Line", 1)));
        for (int i = 0; i < MAX_LINES; i++)
            lines[i] = tag.getStringOr("L" + i, "");
    }
}
