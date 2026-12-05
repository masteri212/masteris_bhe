package com.masteri.bhe.block.entity;

import com.masteri.bhe.block.ReactorRedstonePortBlock;
import com.masteri.bhe.config.ReactorConfig;
import com.masteri.bhe.reactor.ReactorLocator;
import com.masteri.bhe.reactor.RedstoneChannel;
import com.masteri.bhe.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The Reactor Redstone Port: links to the nearest Reactor Core (within the console link radius, like a console) and
 * either reads one of its numbers out as a redstone signal or, on a control channel, presses a console button when a
 * redstone signal comes on. See {@link RedstoneChannel}.
 */
public class ReactorRedstonePortBlockEntity extends BlockEntity {
    private static final int UPDATE_INTERVAL = 4, RELINK_INTERVAL = 40;

    @Nullable private BlockPos corePos;
    private RedstoneChannel channel = RedstoneChannel.STABILITY;
    private int signal, ticks;
    /** Whether redstone was coming in last time we looked (control channels act on it coming on). */
    private boolean powered;

    public ReactorRedstonePortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR_REDSTONE_PORT.get(), pos, state);
    }

    public RedstoneChannel getChannel() { return channel; }

    /** The signal it puts out (0 on a control channel). */
    public int getSignal() { return channel.isInput() ? 0 : signal; }

    /** The linked core, looking for the nearest one if there's none yet (or it's gone). */
    @Nullable
    public ReactorCoreBlockEntity core(boolean search) {
        ReactorCoreBlockEntity core = ReactorLocator.coreAt(level, corePos);
        if (core == null && search && level != null) {
            core = ReactorLocator.findCore(level, worldPosition, ReactorConfig.CONSOLE_LINK_RADIUS.get());
            BlockPos found = core == null ? null : core.getBlockPos();
            if (!java.util.Objects.equals(found, corePos)) {
                corePos = found;
                setChanged();
            }
        }
        return core;
    }

    /** For computers: the linked core, searching if needed. */
    @Nullable
    public ReactorCoreBlockEntity linkedCore() {
        return core(true);
    }

    public void serverTick() {
        if (level == null || ++ticks % UPDATE_INTERVAL != 0) return;
        refresh(core(ticks % RELINK_INTERVAL == 0));
    }

    /** Works out the signal again and tells the neighbours if it changed. */
    private void refresh(@Nullable ReactorCoreBlockEntity core) {
        int next = channel.signal(core);
        if (next != signal) {
            signal = next;
            setChanged();
            if (level != null) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        updateLit();
    }

    private void updateLit() {
        if (level == null) return;
        BlockState state = getBlockState();
        boolean lit = channel.isInput() ? powered : signal > 0;
        if (state.hasProperty(ReactorRedstonePortBlock.LIT) && state.getValue(ReactorRedstonePortBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(ReactorRedstonePortBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    /** Redstone around it changed. On a control channel, a signal coming on presses the button. */
    public void neighborChanged(boolean hasSignal) {
        if (hasSignal == powered) return;
        powered = hasSignal;
        setChanged();
        if (channel.isInput()) {
            if (hasSignal) {
                ReactorCoreBlockEntity core = core(true);
                if (core != null) core.remoteButton(channel.button());
                if (level != null) level.playSound(null, worldPosition, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.5F, 0.6F);
            }
            updateLit();
        }
    }

    /** Using the port picks the next channel (sneaking: the one before). */
    public void cycle(Player player, int step) {
        channel = channel.cycle(step);
        // Switching onto a control channel with the redstone already on doesn't press anything.
        powered = level != null && level.hasNeighborSignal(worldPosition);
        setChanged();
        ReactorCoreBlockEntity core = core(true);
        refresh(core);
        if (level != null) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        Component name = Component.translatable(channel.translationKey()).withStyle(ChatFormatting.AQUA);
        Component text;
        if (core == null) {
            text = Component.translatable("message.masteris_bhe.redstone_port.no_core", name, ReactorConfig.CONSOLE_LINK_RADIUS.get());
        } else if (channel.isInput()) {
            text = Component.translatable("message.masteris_bhe.redstone_port.control", name);
        } else {
            text = Component.translatable("message.masteris_bhe.redstone_port.reading", name, signal);
        }
        player.displayClientMessage(text, true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (corePos != null) tag.put("Core", NbtUtils.writeBlockPos(corePos));
        tag.putString("Channel", channel.name());
        tag.putInt("Signal", signal);
        tag.putBoolean("Powered", powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        corePos = NbtUtils.readBlockPos(tag, "Core").orElse(null);
        channel = RedstoneChannel.byName(tag.getString("Channel"));
        signal = tag.getInt("Signal");
        powered = tag.getBoolean("Powered");
    }
}
