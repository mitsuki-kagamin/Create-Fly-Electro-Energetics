package com.george_vi.electroenergetics.client.scroll_value;

import com.george_vi.electroenergetics.content.resistive_heater.HeaterScreen;
import com.zurrtum.create.client.catnip.gui.ScreenOpener;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import com.zurrtum.create.foundation.blockEntity.behaviour.scrollValue.ServerScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Клиентская часть уставки нагревателя: вместо доски Create короткий клик по метке открывает окно {@link HeaterScreen}.
 * Серверное поведение ({@code mode}) не меняется, значения по-прежнему хранятся и синхронизируются через него.
 */
public class HeaterSetpointScrollValueBehaviour extends ScrollValueBehaviour<SmartBlockEntity, ServerScrollValueBehaviour> {
    private final BlockPos heaterPos;

    public HeaterSetpointScrollValueBehaviour(Component label, SmartBlockEntity be, ValueBoxTransform slot) {
        super(label, be, slot);
        this.heaterPos = be.getBlockPos();
    }

    /** Доска Create не открывается: удержание кнопки использования больше не вызывает ValueSettingsScreen. */
    @Override
    public boolean acceptsValueSettings() {
        return false;
    }

    @Override
    public void onShortInteract(Player player, InteractionHand hand, Direction side, BlockHitResult hitResult) {
        if (player.level().isClientSide())
            ScreenOpener.open(new HeaterScreen(heaterPos));
    }
}
