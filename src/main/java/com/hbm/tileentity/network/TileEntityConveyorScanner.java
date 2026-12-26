package com.hbm.tileentity.network;

import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorChute;
import com.hbm.blocks.network.conveyor.block.BlockConveyorScanner;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;

public class TileEntityConveyorScanner extends TileEntity implements ITickable {

    private static final int BLINK_TICKS = 4;
    private int holdTicks = 0;
    private boolean powered = false;

    public boolean isPowered() {
        return powered;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setBoolean("Powered", powered);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        powered = nbt.getBoolean("Powered");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
    }

    /** Called by BeltSegment when an item crosses the selected scan point. */
    public void triggerDetected() {
        holdTicks = Math.max(holdTicks, BLINK_TICKS);
        if(world != null && !world.isRemote && !powered) {
            applyPowered(true);
        }
    }

    private void applyPowered(boolean active) {
        if(powered == active) return;
        powered = active;
        markDirty();
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
        world.notifyNeighborsOfStateChange(pos, state.getBlock(), false);
        // Conveyor block sits one block lower; its sides are where the scanner rails/lamps are visually mounted.
        BlockPos conveyorPos = pos.down();
        Block conveyorBlock = world.getBlockState(conveyorPos).getBlock();
        if(conveyorBlock instanceof BlockConveyor) {
            world.notifyNeighborsOfStateChange(conveyorPos, conveyorBlock, false);
        }
    }

    @Override
    public void update() {
        if(world == null || world.isRemote) return;

        IBlockState scannerState = world.getBlockState(pos);
        if(!(scannerState.getBlock() instanceof BlockConveyorScanner)) return;

        BlockPos conveyorPos = pos.down();
        Block conveyorBlock = world.getBlockState(conveyorPos).getBlock();
        if(!(conveyorBlock instanceof BlockConveyor) || conveyorBlock instanceof BlockConveyorChute) return;

        if(holdTicks > 0) holdTicks--;
        boolean active = holdTicks > 0;

        if(powered != active) {
            applyPowered(active);
        }
    }
}
