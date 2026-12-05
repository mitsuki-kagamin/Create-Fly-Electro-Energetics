package com.george_vi.electroenergetics.client;

import com.zurrtum.create.client.api.goggles.IHaveGoggleInformation;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.tooltip.TooltipBehaviour;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * В Create Fly подсказки очков берутся из клиентского TooltipBehaviour, а не из самого BlockEntity.
 * Этот поведение-делегат передаёт запрос в {@code addToGoggleTooltip} блока, который реализует IHaveGoggleInformation.
 */
public class GoggleInfoBehaviour extends TooltipBehaviour<SmartBlockEntity> implements IHaveGoggleInformation {
    public GoggleInfoBehaviour(SmartBlockEntity be) {
        super(be);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        return blockEntity instanceof IHaveGoggleInformation info && info.addToGoggleTooltip(tooltip, isPlayerSneaking);
    }
}
