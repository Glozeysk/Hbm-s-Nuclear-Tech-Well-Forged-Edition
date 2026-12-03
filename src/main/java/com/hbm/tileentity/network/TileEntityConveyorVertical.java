package com.hbm.tileentity.network;

import api.hbm.block.IConveyorInput;
import com.hbm.blocks.network.conveyor.block.BlockConveyorVertical;
import com.hbm.blocks.network.conveyor.block.BlockConveyorVertical.Mode;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TileEntityConveyorVertical extends TileEntity implements ITickable {

    private static final double ITEM_LENGTH = 0.25D;
    private static final double ENTRY_PROGRESS = 0.125D;
    private static final double EXIT_PROGRESS = 1.0D;
    private static final double EPS = 1.0E-5D;
    private static final int MAX_COLUMN_SCAN = 256;

    private final double speed;
    private final int laneCount;
    private final List<VerticalItem>[] lanes;
    private final IItemHandler topHandler;
    private final IItemHandler bottomHandler;

    private Mode mode = Mode.NONE;
    private boolean modeInitialized = false;
    private boolean needsModeSync = false;
    private int chainCheckCounter = 0;

    public TileEntityConveyorVertical() {
        this(0.0625D, 1);
    }

    @SuppressWarnings("unchecked")
    public TileEntityConveyorVertical(double speed, int laneCount) {
        this.speed = speed;
        this.laneCount = Math.max(1, laneCount);
        this.lanes = new List[this.laneCount];
        for (int i = 0; i < this.laneCount; i++) {
            this.lanes[i] = new ArrayList<>();
        }
        this.topHandler = new VerticalItemHandler(EnumFacing.UP);
        this.bottomHandler = new VerticalItemHandler(EnumFacing.DOWN);
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;

        if (!modeInitialized) {
            Block block = world.getBlockState(pos).getBlock();
            if (block instanceof BlockConveyorVertical) {
                mode = world.getBlockState(pos).getValue(BlockConveyorVertical.MODE);
            }
            modeInitialized = true;
            refreshChainMode();
        } else if (needsModeSync) {
            syncModeBlockState();
            needsModeSync = false;
            refreshChainMode();
        }

        tickLanes();

        if (++chainCheckCounter >= 20) {
            chainCheckCounter = 0;
            refreshChainMode();
        }
    }

    /** Re-evaluates the inserter -> column -> ejector chain and applies the mode to the whole column. */
    public void refreshChainMode() {
        if (world == null || world.isRemote) return;
        applyModeToColumn(detectChainMode());
    }

    private Mode detectChainMode() {
        BlockPos top = pos;
        BlockPos bottom = pos;

        while (isVerticalAt(top.up())) top = top.up();
        while (isVerticalAt(bottom.down())) bottom = bottom.down();

        TileEntity above = world.getTileEntity(top.up());
        TileEntity below = world.getTileEntity(bottom.down());

        if (above instanceof TileEntityCraneInserterBase && below instanceof TileEntityCraneEjectorBase) {
            if (((TileEntityCraneInserterBase) above).getOutputSide() == EnumFacing.DOWN
                    && ((TileEntityCraneEjectorBase) below).getInputSide() == EnumFacing.UP) {
                return Mode.DOWN;
            }
        }

        if (below instanceof TileEntityCraneInserterBase && above instanceof TileEntityCraneEjectorBase) {
            if (((TileEntityCraneInserterBase) below).getOutputSide() == EnumFacing.UP
                    && ((TileEntityCraneEjectorBase) above).getInputSide() == EnumFacing.DOWN) {
                return Mode.UP;
            }
        }

        // A router can feed the column or receive from it, depending on its port mode.
        if (below instanceof TileEntityCraneRouter) {
            int routerMode = ((TileEntityCraneRouter) below).getMode(EnumFacing.UP);
            if (routerMode == TileEntityCraneRouter.MODE_OUTPUT) return Mode.UP;
            if (routerMode == TileEntityCraneRouter.MODE_INPUT) return Mode.DOWN;
        }
        if (above instanceof TileEntityCraneRouter) {
            int routerMode = ((TileEntityCraneRouter) above).getMode(EnumFacing.DOWN);
            if (routerMode == TileEntityCraneRouter.MODE_OUTPUT) return Mode.DOWN;
            if (routerMode == TileEntityCraneRouter.MODE_INPUT) return Mode.UP;
        }

        // Sorter below: if its UP side has a pattern it feeds the column up,
        // otherwise the column feeds the sorter down.
        if (below instanceof TileEntityCraneSorter) {
            int sorterMode = ((TileEntityCraneSorter) below).getMode(EnumFacing.UP);
            return sorterMode == TileEntityCraneSorter.MODE_NONE ? Mode.DOWN : Mode.UP;
        }
        // Sorter above: same logic, mirrored.
        if (above instanceof TileEntityCraneSorter) {
            int sorterMode = ((TileEntityCraneSorter) above).getMode(EnumFacing.DOWN);
            return sorterMode == TileEntityCraneSorter.MODE_NONE ? Mode.UP : Mode.DOWN;
        }

        return Mode.NONE;
    }

    private void applyModeToColumn(Mode newMode) {
        setMode(newMode);

        for (EnumFacing dir : new EnumFacing[]{EnumFacing.UP, EnumFacing.DOWN}) {
            BlockPos check = pos.offset(dir);
            for (int i = 0; i < MAX_COLUMN_SCAN; i++) {
                if (!isVerticalAt(check)) break;
                TileEntity te = world.getTileEntity(check);
                if (te instanceof TileEntityConveyorVertical) {
                    ((TileEntityConveyorVertical) te).setMode(newMode);
                }
                check = check.offset(dir);
            }
        }
    }

    private boolean isVerticalAt(BlockPos check) {
        return world != null && world.isBlockLoaded(check)
                && world.getBlockState(check).getBlock() instanceof BlockConveyorVertical;
    }

    private void tickLanes() {
        if (mode == Mode.NONE) return;

        boolean dirty = false;

        for (int lane = 0; lane < laneCount; lane++) {
            List<VerticalItem> items = lanes[lane];
            if (items.isEmpty()) continue;

            items.sort(Comparator.comparingDouble(item -> item.progress));

            for (int i = items.size() - 1; i >= 0; i--) {
                VerticalItem item = items.get(i);
                double limit = i == items.size() - 1 ? EXIT_PROGRESS : items.get(i + 1).progress - ITEM_LENGTH;

                if (item.progress < limit - EPS) {
                    item.progress = Math.min(limit, item.progress + speed);
                    dirty = true;
                }
            }

            if (!items.isEmpty()) {
                VerticalItem exit = items.get(items.size() - 1);
                if (exit.progress >= EXIT_PROGRESS - EPS) {
                    if (tryHandoff(lane, exit)) {
                        items.remove(items.size() - 1);
                        dirty = true;
                    }
                }
            }
        }

        if (dirty) markDirty();
    }

    private boolean tryHandoff(int lane, VerticalItem exit) {
        EnumFacing dir = mode == Mode.DOWN ? EnumFacing.DOWN : EnumFacing.UP;
        BlockPos targetPos = pos.offset(dir);
        Block targetBlock = world.getBlockState(targetPos).getBlock();
        TileEntity targetTe = world.getTileEntity(targetPos);

        if (targetTe instanceof TileEntityConveyorVertical) {
            return ((TileEntityConveyorVertical) targetTe).acceptFromNeighbor(exit.stack, lane, mode);
        }

        if (targetTe instanceof TileEntityCraneRouter) {
            ItemStack toInsert = exit.stack.copy();
            int accepted = ((TileEntityCraneRouter) targetTe).tryInsertFromSide(toInsert, dir.getOpposite());
            if (accepted > 0) {
                exit.stack.shrink(accepted);
                return exit.stack.isEmpty();
            }
            return false;
        }

        if (targetTe instanceof IConveyorInput) {
            ItemStack toInsert = exit.stack.copy();
            int accepted = ((IConveyorInput) targetTe).tryInsertDirect(toInsert);
            if (accepted > 0) {
                exit.stack.shrink(accepted);
                return exit.stack.isEmpty();
            }
            return false;
        }

        if (targetTe != null && targetTe.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite())) {
            IItemHandler handler = targetTe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite());
            if (handler != null) {
                ItemStack remaining = exit.stack.copy();
                for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
                    remaining = handler.insertItem(i, remaining, false);
                }
                int accepted = exit.stack.getCount() - remaining.getCount();
                if (accepted > 0) {
                    exit.stack.shrink(accepted);
                    return exit.stack.isEmpty();
                }
            }
            return false;
        }

        // Open end: drop the item out so it can be picked up / fall onto a belt.
        if (targetBlock.isAir(world.getBlockState(targetPos), world, targetPos)) {
            dropItem(exit.stack, dir);
            return true;
        }

        // Solid/logistics block on the exit side: hold the item for extraction.
        return false;
    }

    private void dropItem(ItemStack stack, EnumFacing dir) {
        double x = pos.getX() + 0.5D;
        double y = dir == EnumFacing.UP ? pos.getY() + 1.05D : pos.getY() - 0.05D;
        double z = pos.getZ() + 0.5D;

        EntityItem item = new EntityItem(world, x, y, z, stack.copy());
        item.motionX = 0.0D;
        item.motionY = dir == EnumFacing.UP ? 0.05D : -0.05D;
        item.motionZ = 0.0D;
        world.spawnEntity(item);
    }

    public Mode getMode() {
        return mode;
    }

    public boolean acceptFromNeighbor(ItemStack stack, int lane, Mode sourceMode) {
        if (world == null || world.isRemote) return false;

        if (mode == Mode.NONE) {
            setMode(sourceMode);
        } else if (mode != sourceMode) {
            return false;
        }

        if (lane < 0 || lane >= laneCount) lane = 0;
        List<VerticalItem> items = lanes[lane];
        if (!isEntryFree(items)) return false;

        items.add(new VerticalItem(stack.copy(), ENTRY_PROGRESS));
        markDirty();
        return true;
    }

    public boolean tryPickupFromTop(ItemStack stack) {
        if (world == null || world.isRemote) return false;
        if (mode != Mode.DOWN) return false;

        for (int lane = 0; lane < laneCount; lane++) {
            List<VerticalItem> items = lanes[lane];
            if (isEntryFree(items)) {
                items.add(new VerticalItem(stack.copy(), ENTRY_PROGRESS));
                markDirty();
                return true;
            }
        }
        return false;
    }

    private boolean isEntryFree(List<VerticalItem> items) {
        for (VerticalItem item : items) {
            if (item.progress < ITEM_LENGTH * 2.0D - EPS) return false;
        }
        return true;
    }

    private void setMode(Mode newMode) {
        if (this.mode == newMode) return;
        this.mode = newMode;

        if (world != null && !world.isRemote) {
            syncModeBlockState();
            markDirty();
        }
    }

    private void syncModeBlockState() {
        if (world == null || world.isRemote) return;

        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof BlockConveyorVertical && state.getValue(BlockConveyorVertical.MODE) != mode) {
            world.setBlockState(pos, state.withProperty(BlockConveyorVertical.MODE, mode), 2);
        }
    }

    private int clampSlot(int slot) {
        if (slot < 0 || slot >= laneCount) return -1;
        return slot;
    }

    private boolean canInsert(EnumFacing side, int slot) {
        if (world == null || world.isRemote) return false;
        if (side != EnumFacing.UP && side != EnumFacing.DOWN) return false;

        if (mode == Mode.NONE) {
            // Both ends are valid entries until the first item sets the direction.
        } else if (mode == Mode.DOWN) {
            if (side != EnumFacing.UP) return false;
        } else if (mode == Mode.UP) {
            if (side != EnumFacing.DOWN) return false;
        }

        return slot >= 0 && slot < laneCount && isEntryFree(lanes[slot]);
    }

    private ItemStack getEntryStack(int lane) {
        if (lane < 0 || lane >= laneCount) return ItemStack.EMPTY;
        List<VerticalItem> items = lanes[lane];
        if (items.isEmpty()) return ItemStack.EMPTY;

        VerticalItem first = items.get(0);
        return first.progress < ITEM_LENGTH * 2.0D - EPS ? first.stack : ItemStack.EMPTY;
    }

    private ItemStack getExitStack(int lane) {
        if (lane < 0 || lane >= laneCount) return ItemStack.EMPTY;
        List<VerticalItem> items = lanes[lane];
        if (items.isEmpty()) return ItemStack.EMPTY;

        VerticalItem last = items.get(items.size() - 1);
        return last.progress >= 0.75D - EPS ? last.stack : ItemStack.EMPTY;
    }

    private ItemStack getStackInSlot(EnumFacing side, int slot) {
        if (world == null || world.isRemote) return ItemStack.EMPTY;
        if (slot < 0 || slot >= laneCount) return ItemStack.EMPTY;

        if (mode == Mode.NONE) {
            return getEntryStack(slot);
        }

        if (mode == Mode.DOWN) {
            return side == EnumFacing.UP ? getEntryStack(slot) : side == EnumFacing.DOWN ? getExitStack(slot) : ItemStack.EMPTY;
        }

        if (mode == Mode.UP) {
            return side == EnumFacing.DOWN ? getEntryStack(slot) : side == EnumFacing.UP ? getExitStack(slot) : ItemStack.EMPTY;
        }

        return ItemStack.EMPTY;
    }

    private ItemStack insertItem(EnumFacing side, int slot, ItemStack stack, boolean simulate) {
        if (world == null || world.isRemote || stack.isEmpty()) return stack;
        if (slot < 0 || slot >= laneCount) return stack;
        if (!canInsert(side, slot)) return stack;

        int insertCount = Math.min(stack.getCount(), 64);
        ItemStack remainder = stack.copy();
        remainder.shrink(insertCount);

        if (simulate) {
            return remainder;
        }

        ItemStack inserted = stack.copy();
        inserted.setCount(insertCount);
        lanes[slot].add(new VerticalItem(inserted, ENTRY_PROGRESS));
        markDirty();
        return remainder;
    }

    private ItemStack extractItem(EnumFacing side, int slot, int amount, boolean simulate) {
        if (world == null || world.isRemote || amount <= 0) return ItemStack.EMPTY;
        if (slot < 0 || slot >= laneCount) return ItemStack.EMPTY;

        boolean exitSide = (mode == Mode.DOWN && side == EnumFacing.DOWN)
                || (mode == Mode.UP && side == EnumFacing.UP);
        if (!exitSide) return ItemStack.EMPTY;

        List<VerticalItem> items = lanes[slot];
        if (items.isEmpty()) return ItemStack.EMPTY;

        VerticalItem last = items.get(items.size() - 1);
        if (last.progress < 0.75D - EPS) return ItemStack.EMPTY;

        int extractedCount = Math.min(amount, last.stack.getCount());
        ItemStack extracted = last.stack.copy();
        extracted.setCount(extractedCount);

        if (simulate) {
            return extracted;
        }

        ItemStack remaining = last.stack.copy();
        remaining.shrink(extractedCount);

        if (remaining.isEmpty()) {
            items.remove(items.size() - 1);
        } else {
            last.stack = remaining;
        }

        markDirty();
        return extracted;
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return facing == EnumFacing.UP || facing == EnumFacing.DOWN;
        }
        return super.hasCapability(capability, facing);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            if (facing == EnumFacing.UP) return (T) topHandler;
            if (facing == EnumFacing.DOWN) return (T) bottomHandler;
            return null;
        }
        return super.getCapability(capability, facing);
    }

    public void dropItems(World world, BlockPos pos) {
        for (List<VerticalItem> lane : lanes) {
            for (VerticalItem item : lane) {
                EntityItem entity = new EntityItem(world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, item.stack.copy());
                world.spawnEntity(entity);
            }
            lane.clear();
        }
        markDirty();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setByte("mode", (byte) mode.ordinal());

        NBTTagList list = new NBTTagList();
        for (int lane = 0; lane < laneCount; lane++) {
            for (VerticalItem item : lanes[lane]) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setInteger("lane", lane);
                tag.setDouble("progress", item.progress);
                tag.setTag("stack", item.stack.writeToNBT(new NBTTagCompound()));
                list.appendTag(tag);
            }
        }
        nbt.setTag("items", list);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        Mode[] values = Mode.values();
        int modeIndex = nbt.getByte("mode") & 0xFF;
        this.mode = values[Math.max(0, Math.min(values.length - 1, modeIndex))];
        this.modeInitialized = true;
        this.needsModeSync = true;

        for (List<VerticalItem> lane : lanes) {
            lane.clear();
        }

        NBTTagList list = nbt.getTagList("items", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            int lane = tag.getInteger("lane");
            if (lane < 0 || lane >= laneCount) lane = 0;
            ItemStack stack = new ItemStack(tag.getCompoundTag("stack"));
            if (stack.isEmpty()) continue;
            lanes[lane].add(new VerticalItem(stack, tag.getDouble("progress")));
        }

        for (List<VerticalItem> lane : lanes) {
            lane.sort(Comparator.comparingDouble(item -> item.progress));
        }
    }

    private static class VerticalItem {
        private ItemStack stack;
        private double progress;

        private VerticalItem(ItemStack stack, double progress) {
            this.stack = stack.copy();
            this.progress = Math.max(0.0D, Math.min(1.0D, progress));
        }
    }

    private class VerticalItemHandler implements IItemHandler {
        private final EnumFacing side;

        private VerticalItemHandler(EnumFacing side) {
            this.side = side;
        }

        @Override
        public int getSlots() {
            return laneCount;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return TileEntityConveyorVertical.this.getStackInSlot(side, slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return TileEntityConveyorVertical.this.insertItem(side, slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return TileEntityConveyorVertical.this.extractItem(side, slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return canInsert(side, slot);
        }
    }
}
