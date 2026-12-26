package com.hbm.blocks.network.conveyor;

import api.hbm.block.IConveyorInput;
import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorBoard;
import com.hbm.blocks.network.conveyor.block.BlockConveyorChute;
import com.hbm.blocks.network.conveyor.block.BlockConveyorScanner;
import com.hbm.tileentity.network.TileEntityConveyorScanner;
import com.hbm.entity.item.EntityMovingItem;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

public class BeltSegment {

    private static final double EPS = 1.0E-5D;
    private static final int MAX_ITEMS_PER_BLOCK = 4;

    private final List<BlockPos> blocks = new ArrayList<>();
    private EnumFacing direction;
    private double speed;
    private int laneCount;
    private BeltLane[] lanes;
    private boolean dirty = false;
    private long segmentId;
    private final boolean vertical;
    private final boolean upward;

    private boolean[] exitBlocked;

    private static long nextSegmentId = Long.MIN_VALUE;

    public BeltSegment(List<BlockPos> blocks, EnumFacing direction, double speed, int laneCount) {
        this(blocks, direction, speed, laneCount, false, false);
    }

    public BeltSegment(List<BlockPos> blocks, EnumFacing direction, double speed, int laneCount, boolean vertical, boolean upward) {
        this.blocks.addAll(blocks);
        this.direction = direction;
        this.speed = speed;
        this.laneCount = laneCount;
        this.vertical = vertical;
        this.upward = upward;
        this.lanes = new BeltLane[laneCount];
        for (int i = 0; i < laneCount; i++) {
            lanes[i] = new BeltLane(blocks.size(), MAX_ITEMS_PER_BLOCK);
        }
        this.exitBlocked = new boolean[laneCount];
        this.segmentId = nextSegmentId++;
    }

    public long getSegmentId() { return segmentId; }
    public List<BlockPos> getBlocks() { return blocks; }
    public EnumFacing getDirection() { return direction; }
    public double getSpeed() { return speed; }
    public int getLaneCount() { return laneCount; }
    public int getLength() { return blocks.size(); }
    public double getMaxProgress() { return blocks.size(); }
    public boolean isDirty() { return dirty; }
    public boolean isVertical() { return vertical; }
    public boolean isUpward() { return upward; }
    public void clearDirty() { dirty = false; }
    public void markDirty() { dirty = true; }

    public BlockPos getHeadPos() {
        return blocks.get(0);
    }

    public BlockPos getTailPos() {
        return blocks.get(blocks.size() - 1);
    }

    public boolean containsPos(BlockPos pos) {
        return blocks.contains(pos);
    }

    public int getBlockIndex(BlockPos pos) {
        return blocks.indexOf(pos);
    }

    public BeltLane getLane(int lane) {
        if (lane < 0 || lane >= laneCount) return lanes[0];
        return lanes[lane];
    }

    public double getEntryProgress() {
        return BeltLane.ITEM_LENGTH * 0.5D;
    }

    public float getSegmentYaw() {
        if (vertical) return 0.0F;
        switch(direction) {
        case SOUTH: return 0.0F;
        case WEST: return 90.0F;
        case NORTH: return 180.0F;
        case EAST: return -90.0F;
        default: return 0.0F;
        }
    }

    /** Vertical entry blocks hold one item; regular blocks hold four. */
    public boolean isEntrySlotFree(int lane) {
        if (!vertical) {
            return getLane(lane).isSlotFree(getEntryProgress());
        }

        for (BeltItemData item : getLane(lane).getItems()) {
            if (item.getProgress() < 1.0D - EPS) {
                return false;
            }
        }
        return true;
    }

    public boolean insertStackAtEntry(ItemStack stack, int lane) {
        if (stack.isEmpty()) return false;
        if (lane < 0 || lane >= laneCount) lane = 0;
        if (!isEntrySlotFree(lane)) return false;
        return insertStack(stack, lane, getEntryProgress());
    }

    /** Transfers an existing item while keeping its UID, so the client can keep its yaw. */
    public boolean insertItemAtEntry(BeltItemData item) {
        if (item == null || item.getStack().isEmpty()) return false;
        int lane = item.getLane();
        if (lane < 0 || lane >= laneCount) {
            lane = 0;
            item.setLane(0);
        }
        if (!isEntrySlotFree(lane)) return false;
        item.setProgress(getEntryProgress());
        return insertItem(item);
    }

    public boolean insertItemAt(BeltItemData item, double progress) {
        if (item == null || item.getStack().isEmpty()) return false;
        int lane = item.getLane();
        if (lane < 0 || lane >= laneCount) {
            lane = 0;
            item.setLane(0);
        }
        item.setProgress(progress);
        return insertItem(item);
    }

    public Vec3d getItemWorldPosition(World world, int blockIndex, double localProgress, int lane) {
        if (blocks.isEmpty()) return Vec3d.ZERO;
        if (blockIndex < 0) blockIndex = 0;
        if (blockIndex >= blocks.size()) blockIndex = blocks.size() - 1;
        BlockPos pos = blocks.get(blockIndex);

        if (vertical) {
            double y;
            if (blockIndex >= blocks.size() - 1) {
                // Closing block: keep the item at the side-output level.
                y = pos.getY() + 0.25D;
            } else {
                // Regular blocks use the same 2-4-4-2 slot points as a belt:
                // 0.125, 0.375, 0.625, 0.875, interpolated continuously.
                y = upward ? pos.getY() + localProgress : pos.getY() + 1.0D - localProgress;
            }
            Block block = world.getBlockState(pos).getBlock();
            if(block instanceof BlockConveyor) {
                BlockConveyor conveyor = (BlockConveyor) block;
                Vec3d base = conveyor.getLanePoint(pos, conveyor.getLaneFacing(world, pos), lane, 0.5D);
                return new Vec3d(base.x, y, base.z);
            }
            return new Vec3d(pos.getX() + 0.5D, y, pos.getZ() + 0.5D);
        }

        Block block = world.getBlockState(pos).getBlock();
        if (block instanceof BlockConveyor) {
            return ((BlockConveyor) block).getLanePoint(pos, direction, lane, localProgress);
        }
        return new Vec3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
    }

    public void tick(World world) {
        double maxProg = getMaxProgress();

        checkExitState(world);

        for (int l = 0; l < laneCount; l++) {
            BeltLane lane = lanes[l];
            List<BeltItemData> items = lane.getItems();

            for (int i = 0; i < items.size(); i++) {
                BeltItemData item = items.get(i);
                double currentProgress = item.getProgress();

                double limit;
                if (i == 0) {
                    if (exitBlocked[l]) {
                        limit = maxProg - BeltLane.ITEM_LENGTH * 0.5;
                    } else {
                        limit = maxProg + BeltLane.ITEM_LENGTH;
                    }
                } else {
                    BeltItemData ahead = items.get(i - 1);
                    limit = ahead.getProgress() - BeltLane.ITEM_LENGTH;
                }

                double newProgress = currentProgress + speed;

                if (newProgress > limit + EPS) {
                    newProgress = Math.max(limit, currentProgress);
                }

                boolean nowStopped = Math.abs(newProgress - currentProgress) < EPS;
                item.setProgress(newProgress);
                item.setStopped(nowStopped);

                if(!vertical) {
                    checkScannerCrossings(world, currentProgress, newProgress);
                }

                if (item.getRouteType() != BeltItemData.ROUTE_FORWARD) {
                    ConveyorRoute route = ConveyorRoute.getByType(item.getRouteType());
                    if (route != null) {
                        double localProgress = newProgress - Math.floor(newProgress);
                        if (localProgress >= route.getMergeProgress() - EPS) {
                            item.setRouteType(BeltItemData.ROUTE_FORWARD);
                            dirty = true;
                        }
                    }
                }

                if (!nowStopped) {
                    dirty = true;
                }
            }

            if (!items.isEmpty()) {
                BeltItemData leader = items.get(0);
                if (leader.getProgress() >= maxProg - BeltLane.ITEM_LENGTH * 0.5 - EPS) {
                    if (!exitBlocked[l]) {
                        if (tryTransfer(world, leader, l)) {
                            items.remove(0);
                            dirty = true;
                        }
                    }
                }
            }
        }
    }

    private void checkScannerCrossings(World world, double oldProgress, double newProgress) {
        if(blocks.isEmpty()) return;
        if(newProgress < oldProgress - EPS) return;

        int minBlock = (int) Math.floor(oldProgress + EPS);
        int maxBlock = (int) Math.floor(newProgress - EPS);
        if(minBlock < 0) minBlock = 0;
        if(maxBlock >= blocks.size()) maxBlock = blocks.size() - 1;

        for(int idx = minBlock; idx <= maxBlock; idx++) {
            BlockPos scannerPos = blocks.get(idx).up();
            if(!world.isBlockLoaded(scannerPos)) continue;
            IBlockState scannerState = world.getBlockState(scannerPos);
            if(!(scannerState.getBlock() instanceof BlockConveyorScanner)) continue;

            TileEntity scannerTe = world.getTileEntity(scannerPos);
            if(!(scannerTe instanceof TileEntityConveyorScanner)) continue;

            int slot = scannerState.getValue(BlockConveyorScanner.POSITION) & 3;
            double center = idx + (slot + 0.5D) * BeltLane.ITEM_LENGTH;
            boolean crossed = oldProgress <= center + EPS && newProgress >= center - EPS;
            if(crossed) {
                ((TileEntityConveyorScanner) scannerTe).triggerDetected();
            }
        }
    }

    private void checkExitState(World world) {
        BlockPos lastBlock = blocks.get(blocks.size() - 1);
        BlockPos nextPos = lastBlock.offset(direction);
        Block nextBlock = world.getBlockState(nextPos).getBlock();
        TileEntity nextTe = world.getTileEntity(nextPos);

        if (vertical) {
            checkExitStateVertical(world, nextPos, nextBlock, nextTe);
            return;
        }

        if (nextBlock instanceof BlockConveyorChute) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            for (int l = 0; l < laneCount; l++) {
                int targetLane = next == null ? 0 : Math.min(l, next.getLaneCount() - 1);
                exitBlocked[l] = next == null || !next.isEntrySlotFree(targetLane);
            }
            return;
        }

        if (nextBlock instanceof BlockConveyor) {
            BlockConveyor nextConveyor = (BlockConveyor) nextBlock;
            EnumFacing nextFacing = nextConveyor.getLaneFacing(world, nextPos);
            if (direction != nextFacing && BlockConveyorBoard.hasBoard(world, nextPos)) {
                for (int l = 0; l < laneCount; l++) {
                    exitBlocked[l] = true;
                }
                return;
            }
            BeltSegment nextSegment = BeltSegmentManager.getSegmentAt(world, nextPos);
            if (nextSegment != null) {
                for (int l = 0; l < laneCount; l++) {
                    int targetLane = l < nextSegment.laneCount ? l : 0;
                    int targetBlockIndex = nextSegment.getBlockIndex(nextPos);
                    if (targetBlockIndex < 0) {
                        exitBlocked[l] = true;
                        continue;
                    }
                    double entryProgress = targetBlockIndex + BeltLane.ITEM_LENGTH * 0.5;
                    BeltLane nextLane = nextSegment.getLane(targetLane);
                    exitBlocked[l] = !nextLane.isSlotFree(entryProgress);
                }
                return;
            }
        }

        if (nextTe instanceof IConveyorInput) {
            boolean canAccept = ((IConveyorInput) nextTe).canAcceptAny();
            for (int l = 0; l < laneCount; l++) {
                exitBlocked[l] = !canAccept;
            }
            return;
        }

        boolean isSolidBlock = !nextBlock.isAir(world.getBlockState(nextPos), world, nextPos)
                && !(nextBlock instanceof BlockConveyor);

        for (int l = 0; l < laneCount; l++) {
            exitBlocked[l] = isSolidBlock;
        }
    }

    private boolean tryTransfer(World world, BeltItemData item, int lane) {
        BlockPos lastBlock = blocks.get(blocks.size() - 1);
        BlockPos nextPos = lastBlock.offset(direction);
        Block nextBlock = world.getBlockState(nextPos).getBlock();
        TileEntity nextTe = world.getTileEntity(nextPos);

        if (vertical) {
            return tryTransferVertical(world, item, lane, nextPos, nextBlock, nextTe);
        }

        if (nextBlock instanceof BlockConveyorChute) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            if (next != null) {
                int targetLane = Math.min(lane, next.getLaneCount() - 1);
                BeltItemData transferred = new BeltItemData(item.getStack(), targetLane, next.getEntryProgress());
                transferred.setUniqueId(item.getUniqueId());
                transferred.setRouteType(BeltItemData.ROUTE_FORWARD);
                transferred.setYaw(item.getYaw());
                if (next.insertItemAtEntry(transferred)) {
                    next.markDirty();
                    return true;
                }
            }
            return false;
        }

        if (nextBlock instanceof BlockConveyor) {
            BlockConveyor nextConveyor = (BlockConveyor) nextBlock;
            BeltSegment nextSegment = BeltSegmentManager.getOrCreateSegment(world, nextPos);

            if (nextSegment != null) {
                int targetBlockIndex = nextSegment.getBlockIndex(nextPos);
                if (targetBlockIndex < 0) {
                    return false;
                }

                EnumFacing nextFacing = nextConveyor.getLaneFacing(world, nextPos);
                boolean isSideEntry = direction != nextFacing;
                if (isSideEntry && BlockConveyorBoard.hasBoard(world, nextPos)) {
                    return false;
                }

                int targetLane;
                int routeType = BeltItemData.ROUTE_FORWARD;

                if (!isSideEntry) {
                    targetLane = lane < nextSegment.getLaneCount() ? lane : 0;
                } else {
                    EnumFacing left = nextFacing.rotateYCCW();
                    EnumFacing right = nextFacing.rotateY();
                    EnumFacing sourceSide = direction.getOpposite();

                    if (sourceSide == right) {
                        routeType = BeltItemData.ROUTE_RIGHT_ENTRY;
                    } else if (sourceSide == left) {
                        routeType = BeltItemData.ROUTE_LEFT_ENTRY;
                    }

                    targetLane = findBestLaneForEntry(nextConveyor, world, nextPos, lastBlock, routeType, lane);
                }

                double entryProgress = targetBlockIndex + BeltLane.ITEM_LENGTH * 0.5;
                BeltLane nextLaneBelt = nextSegment.getLane(targetLane);

                boolean slotFree = nextLaneBelt.isSlotFree(entryProgress);

                if (slotFree) {
                    BeltItemData transferred = new BeltItemData(item.getStack(), targetLane, entryProgress);
                    transferred.setUniqueId(item.getUniqueId());
                    transferred.setRouteType(routeType);
                    transferred.setYaw(item.getYaw());
                    boolean inserted = nextLaneBelt.addSorted(transferred);

                    if (!inserted) {
                        return false;
                    }

                    nextSegment.dirty = true;
                    return true;
                }

                return false;
            }
            return false;
        }

        if (nextTe instanceof IConveyorInput) {
            IConveyorInput input = (IConveyorInput) nextTe;
            ItemStack stack = item.getStack();
            int accepted = input.tryInsertDirect(stack.copy(), lane);
            if (accepted > 0) {
                item.getStack().shrink(accepted);
                if (item.getStack().isEmpty()) {
                    return true;
                }
                dirty = true;
                return false;
            }
            return false;
        }

        ejectItem(world, item, lane);
        return true;
    }



    /** -1 = no side target, 0 = target exists but full, 1 = target can accept. */
    private int getSideTargetState(World world, BlockPos terminalPos, int sourceLane) {
        IBlockState state = world.getBlockState(terminalPos);
        if(!(state.getBlock() instanceof BlockConveyorChute)) return -1;

        EnumFacing facing = state.getValue(BlockConveyor.FACING);
        for(EnumFacing side : new EnumFacing[]{facing, facing.getOpposite(), facing.rotateY(), facing.rotateYCCW()}) {
            BlockPos pos = terminalPos.offset(side);
            Block block = world.getBlockState(pos).getBlock();
            TileEntity te = world.getTileEntity(pos);

            if(block instanceof BlockConveyor && !(block instanceof BlockConveyorChute)) {
                if(BlockConveyorBoard.hasBoard(world, pos)) continue;
                BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, pos);
                if(next != null) {
                    int index = next.getBlockIndex(pos);
                    if(index >= 0) {
                        double entry = index + BeltLane.ITEM_LENGTH * 0.5D;
                        int targetLane = Math.min(Math.max(0, sourceLane), next.getLaneCount() - 1);
                        return next.getLane(targetLane).isSlotFree(entry) ? 1 : 0;
                    }
                }
                return 0;
            }

            if(te instanceof IConveyorInput) {
                return ((IConveyorInput) te).canAcceptAny() ? 1 : 0;
            }

            IItemHandler handler = getHandler(te, side.getOpposite());
            if(handler != null) {
                for(int i = 0; i < handler.getSlots(); i++) {
                    ItemStack slot = handler.getStackInSlot(i);
                    if(slot.isEmpty() || slot.getCount() < slot.getMaxStackSize()) return 1;
                }
                return 0;
            }
        }
        return -1;
    }

    /** null = no side target, true = transferred/consumed, false = side target exists but could not take it. */
    private Boolean tryTransferToSide(World world, BeltItemData item, int lane, BlockPos terminalPos) {
        int sideState = getSideTargetState(world, terminalPos, lane);
        if(sideState < 0) return null;
        if(sideState == 0) return false;

        IBlockState state = world.getBlockState(terminalPos);
        EnumFacing facing = state.getValue(BlockConveyor.FACING);
        for(EnumFacing side : new EnumFacing[]{facing, facing.getOpposite(), facing.rotateY(), facing.rotateYCCW()}) {
            BlockPos pos = terminalPos.offset(side);
            Block block = world.getBlockState(pos).getBlock();
            TileEntity te = world.getTileEntity(pos);

            if(block instanceof BlockConveyor && !(block instanceof BlockConveyorChute)) {
                if(BlockConveyorBoard.hasBoard(world, pos)) continue;
                if(spawnSideTransition(world, item, lane)) return true;
                // No valid side trajectory (e.g. the adjacent block is not a
                // closing block anymore): insert directly instead of spawning a
                // stray moving entity that could float away.
                return insertIntoHorizontalBeltDirect(world, pos, item, lane);
            }

            if(te instanceof IConveyorInput) {
                // Let the old moving-item trajectory carry the item out of the
                // closing block instead of teleporting it straight into the target.
                if(spawnSideTransition(world, item, lane)) return true;
                IConveyorInput input = (IConveyorInput) te;
                ItemStack stack = item.getStack();
                int accepted = input.tryInsertDirect(stack.copy(), lane);
                if(accepted > 0) {
                    item.getStack().shrink(accepted);
                    if(item.getStack().isEmpty()) return true;
                    dirty = true;
                }
                return false;
            }

            IItemHandler handler = getHandler(te, side.getOpposite());
            if(handler != null) {
                ItemStack remaining = item.getStack().copy();
                for(int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
                    remaining = handler.insertItem(i, remaining, false);
                }
                int accepted = item.getStack().getCount() - remaining.getCount();
                if(accepted > 0) {
                    item.getStack().shrink(accepted);
                    if(item.getStack().isEmpty()) return true;
                    dirty = true;
                }
                return false;
            }
        }
        return null;
    }

    private boolean spawnSideTransition(World world, BeltItemData item, int lane) {
        BlockPos terminalPos = blocks.get(blocks.size() - 1);
        Block terminalBlock = world.getBlockState(terminalPos).getBlock();
        if(!(terminalBlock instanceof BlockConveyorChute)) return false;

        Vec3d start = getItemWorldPosition(world, blocks.size() - 1, 1.0D, lane);
        Vec3d sidePoint = ((BlockConveyorChute) terminalBlock).getSideTransitionPoint(world, terminalPos, start);
        if(sidePoint == null) return false;

        EntityMovingItem moving = new EntityMovingItem(world);
        moving.setItemStack(item.getStack().copy());
        moving.ignoreLiftQueue = true;
        moving.transitionSource = terminalPos;
        moving.updateYawSmooth(item.getYaw());
        moving.prevRotationYaw = moving.rotationYaw;
        moving.setPosition(start.x, start.y, start.z);
        world.spawnEntity(moving);
        return true;
    }

    private boolean insertIntoHorizontalBeltDirect(World world, BlockPos targetPos, BeltItemData item, int sourceLane) {
        Block targetBlock = world.getBlockState(targetPos).getBlock();
        if(!(targetBlock instanceof BlockConveyor) || targetBlock instanceof BlockConveyorChute) return false;
        if(BlockConveyorBoard.hasBoard(world, targetPos)) return false;

        BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, targetPos);
        if(next == null) return false;

        int blockIndex = next.getBlockIndex(targetPos);
        if(blockIndex < 0) return false;

        double entryProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5D;
        int preferredLane = Math.min(sourceLane, next.getLaneCount() - 1);
        int targetLane = -1;
        if(next.getLane(preferredLane).isSlotFree(entryProgress)) {
            targetLane = preferredLane;
        } else {
            for(int l = 0; l < next.getLaneCount(); l++) {
                if(next.getLane(l).isSlotFree(entryProgress)) {
                    targetLane = l;
                    break;
                }
            }
        }
        if(targetLane < 0) return false;

        BeltItemData transferred = new BeltItemData(item.getStack(), targetLane, entryProgress);
        transferred.setUniqueId(item.getUniqueId());
        transferred.setYaw(item.getYaw());
        if(next.insertItemAt(transferred, entryProgress)) {
            next.markDirty();
            return true;
        }
        return false;
    }

    private static IItemHandler getHandler(TileEntity te, EnumFacing access) {
        if(te == null) return null;
        if(te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, access)) {
            return te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, access);
        }
        return te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null) : null;
    }

    private void checkExitStateVertical(World world, BlockPos nextPos, Block nextBlock, TileEntity nextTe) {
        BlockPos terminalPos = blocks.get(blocks.size() - 1);
        int sideState = getSideTargetState(world, terminalPos, 0);
        if(sideState >= 0) {
            for(int l = 0; l < laneCount; l++) {
                exitBlocked[l] = getSideTargetState(world, terminalPos, l) == 0;
            }
            return;
        }

        if(nextBlock instanceof BlockConveyorChute) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            for(int l = 0; l < laneCount; l++) {
                int targetLane = next == null ? 0 : Math.min(l, next.getLaneCount() - 1);
                exitBlocked[l] = next == null || !next.isEntrySlotFree(targetLane);
            }
            return;
        }

        if(nextBlock instanceof BlockConveyor) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            if(next != null) {
                int blockIndex = next.getBlockIndex(nextPos);
                if(blockIndex >= 0) {
                    double entryProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5D;
                    for(int l = 0; l < laneCount; l++) {
                        int targetLane = Math.min(l, next.getLaneCount() - 1);
                        exitBlocked[l] = !next.getLane(targetLane).isSlotFree(entryProgress);
                    }
                    return;
                }
            }
            for(int l = 0; l < laneCount; l++) exitBlocked[l] = true;
            return;
        }

        if(nextTe instanceof IConveyorInput) {
            boolean canAccept = ((IConveyorInput) nextTe).canAcceptAny();
            for(int l = 0; l < laneCount; l++) exitBlocked[l] = !canAccept;
            return;
        }

        IItemHandler handler = getTargetHandler(world, nextPos, nextTe);
        if(handler != null) {
            boolean hasSpace = false;
            for(int i = 0; i < handler.getSlots(); i++) {
                ItemStack slot = handler.getStackInSlot(i);
                if(slot.isEmpty() || slot.getCount() < slot.getMaxStackSize()) {
                    hasSpace = true;
                    break;
                }
            }
            for(int l = 0; l < laneCount; l++) exitBlocked[l] = !hasSpace;
            return;
        }

        boolean isSolidBlock = !nextBlock.isAir(world.getBlockState(nextPos), world, nextPos);
        for(int l = 0; l < laneCount; l++) exitBlocked[l] = isSolidBlock;
    }

    private static IItemHandler getTargetHandler(World world, BlockPos pos, TileEntity te) {
        if(te == null) return null;
        EnumFacing access = EnumFacing.DOWN;
        if(te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, access)) {
            return te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, access);
        }
        return te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null) : null;
    }

    private boolean tryTransferVertical(World world, BeltItemData item, int lane, BlockPos nextPos, Block nextBlock, TileEntity nextTe) {
        Boolean sideResult = tryTransferToSide(world, item, lane, blocks.get(blocks.size() - 1));
        if(sideResult != null) return sideResult;

        if(nextBlock instanceof BlockConveyorChute) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            if(next != null) {
                int targetLane = Math.min(lane, next.getLaneCount() - 1);
                BeltItemData transferred = new BeltItemData(item.getStack(), targetLane, next.getEntryProgress());
                transferred.setUniqueId(item.getUniqueId());
                transferred.setRouteType(BeltItemData.ROUTE_FORWARD);
                transferred.setYaw(item.getYaw());
                if(next.insertItemAtEntry(transferred)) {
                    next.markDirty();
                    return true;
                }
            }
            return false;
        }

        if(nextBlock instanceof BlockConveyor) {
            BeltSegment next = BeltSegmentManager.getOrCreateSegment(world, nextPos);
            if(next != null) {
                int blockIndex = next.getBlockIndex(nextPos);
                if(blockIndex >= 0) {
                    int targetLane = Math.min(lane, next.getLaneCount() - 1);
                    double entryProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5D;
                    BeltItemData transferred = new BeltItemData(item.getStack(), targetLane, entryProgress);
                    transferred.setUniqueId(item.getUniqueId());
                    transferred.setYaw(item.getYaw());
                    if(next.insertItemAt(transferred, entryProgress)) {
                        next.markDirty();
                        return true;
                    }
                }
            }
            return false;
        }

        if(nextTe instanceof IConveyorInput) {
            IConveyorInput input = (IConveyorInput) nextTe;
            ItemStack stack = item.getStack();
            int accepted = input.tryInsertDirect(stack.copy(), lane);
            if(accepted > 0) {
                item.getStack().shrink(accepted);
                if(item.getStack().isEmpty()) {
                    return true;
                }
                dirty = true;
                return false;
            }
            return false;
        }

        IItemHandler handler = getTargetHandler(world, nextPos, nextTe);
        if(handler != null) {
            ItemStack remaining = item.getStack().copy();
            for(int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
                remaining = handler.insertItem(i, remaining, false);
            }
            int accepted = item.getStack().getCount() - remaining.getCount();
            if(accepted > 0) {
                item.getStack().shrink(accepted);
                if(item.getStack().isEmpty()) return true;
                dirty = true;
                return false;
            }
            return false;
        }

        ejectItem(world, item, lane);
        return true;
    }

    private int findBestLaneForEntry(BlockConveyor conveyor, World world, BlockPos pos, BlockPos fromPos, int routeType, int sourceLane) {
        IBlockState state = world.getBlockState(pos);
        IBlockState actualState = conveyor.getActualState(state, world, pos);
        BlockConveyor.CurveType curve = actualState.getValue(BlockConveyor.CURVE);

        if (curve != BlockConveyor.CurveType.NONE) {
            return sourceLane < conveyor.getLaneCount() ? sourceLane : 0;
        }

        EnumFacing nextFacing = conveyor.getLaneFacing(world, pos);
        EnumFacing lateralPositiveDir = nextFacing.rotateY();

        double dx = fromPos.getX() - pos.getX();
        double dz = fromPos.getZ() - pos.getZ();
        double entryLateral = dx * lateralPositiveDir.getXOffset() + dz * lateralPositiveDir.getZOffset();

        double[] offsets = conveyor.getLaneOffsets();
        int bestLane = 0;
        double minDiff = Double.MAX_VALUE;

        for (int i = 0; i < offsets.length; i++) {
            double diff = Math.abs(offsets[i] - entryLateral);
            if (diff < minDiff) {
                minDiff = diff;
                bestLane = i;
            }
        }

        return bestLane;
    }

    private Vec3d toWorldPoint(BlockPos pos, EnumFacing facing, double gridX, double gridZ) {
        double lx = gridX / 16.0D - 0.5D;
        double lz = gridZ / 16.0D - 0.5D;

        double wx, wz;

        switch (facing) {
            case SOUTH:
                wx = pos.getX() + 0.5D - lx;
                wz = pos.getZ() + 0.5D + lz;
                break;
            case NORTH:
                wx = pos.getX() + 0.5D + lx;
                wz = pos.getZ() + 0.5D - lz;
                break;
            case EAST:
                wx = pos.getX() + 0.5D + lz;
                wz = pos.getZ() + 0.5D + lx;
                break;
            case WEST:
                wx = pos.getX() + 0.5D - lz;
                wz = pos.getZ() + 0.5D - lx;
                break;
            default:
                wx = pos.getX() + 0.5D - lx;
                wz = pos.getZ() + 0.5D + lz;
                break;
        }

        return new Vec3d(wx, pos.getY() + 0.25D, wz);
    }

    private int findClosestLane(BlockConveyor conveyor, World world, BlockPos conveyorPos, BlockPos fromPos) {
        EnumFacing facing = conveyor.getLaneFacing(world, conveyorPos);
        double[] offsets = conveyor.getLaneOffsets();
        if (offsets.length <= 1) return 0;

        Vec3d fromCenter = new Vec3d(fromPos.getX() + 0.5D, fromPos.getY() + 0.5D, fromPos.getZ() + 0.5D);

        int bestLane = 0;
        double bestDist = Double.MAX_VALUE;

        for (int i = 0; i < offsets.length; i++) {
            Vec3d lanePos = conveyor.getLanePoint(conveyorPos, facing, i, 0.5D);
            double dist = fromCenter.squareDistanceTo(lanePos);
            if (dist < bestDist) {
                bestDist = dist;
                bestLane = i;
            }
        }

        return bestLane;
    }

    private boolean isTurningConveyor(World world, BlockPos pos, EnumFacing facing, BeltSegment segment) {
        if (segment.getBlockIndex(pos) != 0) return false;

        BlockPos behindPos = pos.offset(facing.getOpposite());
        Block behindBlock = world.getBlockState(behindPos).getBlock();
        if (!(behindBlock instanceof BlockConveyor)) return true;

        BlockConveyor behindConveyor = (BlockConveyor) behindBlock;
        EnumFacing behindFacing = behindConveyor.getLaneFacing(world, behindPos);

        return behindFacing != facing;
    }

    private void ejectItem(World world, BeltItemData item, int lane) {
        Vec3d ejectPos = getItemWorldPosition(world, blocks.size() - 1, 1.0D, lane);

        EntityItem entityItem = new EntityItem(world,
                ejectPos.x + direction.getXOffset() * 0.25D,
                ejectPos.y,
                ejectPos.z + direction.getZOffset() * 0.25D,
                item.getStack().copy());
        double ejectSpeed = speed * 2.0D;
        entityItem.motionX = direction.getXOffset() * ejectSpeed;
        entityItem.motionY = vertical ? direction.getYOffset() * ejectSpeed + 0.05D : 0.1D;
        entityItem.motionZ = direction.getZOffset() * ejectSpeed;
        entityItem.velocityChanged = true;
        world.spawnEntity(entityItem);
    }

    public void dropItemsAtBlock(World world, BlockPos pos) {
        int blockIndex = getBlockIndex(pos);
        if (blockIndex < 0) return;

        double minProgress = blockIndex;
        double maxProgress = blockIndex + 1.0D;

        for (int l = 0; l < laneCount; l++) {
            BeltLane lane = lanes[l];
            List<BeltItemData> items = lane.getItems();
            List<BeltItemData> toDrop = new ArrayList<>();

            for (BeltItemData item : items) {
                if (item.getProgress() >= minProgress - EPS && item.getProgress() < maxProgress + EPS) {
                    toDrop.add(item);
                }
            }

            for (BeltItemData item : toDrop) {
                double localProgress = item.getProgress() - blockIndex;
                Vec3d dropPos = getItemWorldPosition(world, blockIndex, localProgress, l);

                EntityItem entityItem = new EntityItem(world, dropPos.x, dropPos.y, dropPos.z, item.getStack().copy());
                world.spawnEntity(entityItem);
                items.remove(item);
            }
        }
        dirty = true;
    }

    public List<BeltItemData> extractItemsInRange(double minProgress, double maxProgress) {
        List<BeltItemData> extracted = new ArrayList<>();
        for (int l = 0; l < laneCount; l++) {
            BeltLane lane = lanes[l];
            List<BeltItemData> items = lane.getItems();
            List<BeltItemData> toRemove = new ArrayList<>();

            for (BeltItemData item : items) {
                if (item.getProgress() >= minProgress - EPS && item.getProgress() < maxProgress + EPS) {
                    toRemove.add(item);
                }
            }

            for (BeltItemData item : toRemove) {
                items.remove(item);
                extracted.add(item);
            }
        }
        if (!extracted.isEmpty()) dirty = true;
        return extracted;
    }

    public boolean insertItem(BeltItemData item) {
        int lane = item.getLane();
        if (lane < 0 || lane >= laneCount) {
            lane = 0;
            item.setLane(0);
        }
        boolean inserted = lanes[lane].addSorted(item);
        if (inserted) dirty = true;
        return inserted;
    }

    public boolean insertStack(ItemStack stack, int lane, double progress) {
        if (lane < 0 || lane >= laneCount) return false;
        if (!lanes[lane].isSlotFree(progress)) return false;

        BeltItemData item = new BeltItemData(stack, lane, progress);
        item.setYaw(getSegmentYaw());
        boolean inserted = lanes[lane].addSorted(item);
        if (inserted) dirty = true;
        return inserted;
    }

    public BeltItemData removeItem(long uid) {
        for (BeltLane lane : lanes) {
            BeltItemData item = lane.findByUid(uid);
            if (item != null) {
                lane.remove(item);
                dirty = true;
                return item;
            }
        }
        return null;
    }

    public void dropAllItems(World world) {
        for (int l = 0; l < laneCount; l++) {
            BeltLane lane = lanes[l];
            for (BeltItemData item : lane.getItems()) {
                int blockIndex = Math.min((int) item.getProgress(), blocks.size() - 1);
                if (blockIndex < 0) blockIndex = 0;
                BlockPos blockPos = blocks.get(blockIndex);

                double localProgress = item.getProgress() - blockIndex;
                Vec3d dropPos = getItemWorldPosition(world, blockIndex, localProgress, l);

                EntityItem entityItem = new EntityItem(world, dropPos.x, dropPos.y, dropPos.z, item.getStack().copy());
                world.spawnEntity(entityItem);
            }
            lane.clear();
        }
    }

    public List<BeltItemData> getAllItems() {
        List<BeltItemData> all = new ArrayList<>();
        for (BeltLane lane : lanes) {
            lane.copyTo(all);
        }
        return all;
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList itemList = new NBTTagList();
        for (BeltItemData item : getAllItems()) {
            itemList.appendTag(item.writeToNBT());
        }
        nbt.setTag("Items", itemList);
        return nbt;
    }

    public void readItemsFromNBT(NBTTagCompound nbt) {
        for (BeltLane lane : lanes) {
            lane.clear();
        }
        NBTTagList itemList = nbt.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < itemList.tagCount(); i++) {
            BeltItemData item = BeltItemData.readFromNBT(itemList.getCompoundTagAt(i));
            if (!item.getStack().isEmpty()) {
                insertItem(item);
            }
        }
    }

    public boolean insertItemDirect(BeltItemData item) {
        int lane = item.getLane();
        if (lane < 0 || lane >= laneCount) {
            lane = 0;
            item.setLane(0);
        }
        boolean inserted = lanes[lane].addSortedDirect(item);
        if (inserted) dirty = true;
        return inserted;
    }
}