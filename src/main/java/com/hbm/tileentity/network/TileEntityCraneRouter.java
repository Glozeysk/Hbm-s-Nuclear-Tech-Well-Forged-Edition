package com.hbm.tileentity.network;

import api.hbm.block.IConveyorInput;
import api.hbm.block.IConveyorOutput;
import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.BeltItemData;
import com.hbm.blocks.network.conveyor.BeltLane;
import com.hbm.blocks.network.conveyor.BeltSegment;
import com.hbm.blocks.network.conveyor.BeltSegmentManager;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerCraneRouter;
import com.hbm.inventory.gui.GUICraneRouter;
import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TileEntityCraneRouter extends TileEntityMachineBase implements IGUIProvider, IControlReceiver, ITickable, IBufPacketReceiver, IConveyorInput, IConveyorOutput {
    public static final int MODE_NONE = 0;
    public static final int MODE_INPUT = 1;
    public static final int MODE_OUTPUT = 2;
    private static final int MAX_LANES = 2;

    private static final ThreadLocal<Set<BlockPos>> INSERTING_VISITED = ThreadLocal.withInitial(HashSet::new);
    private static final ThreadLocal<Set<BlockPos>> CAN_ACCEPT_VISITED = ThreadLocal.withInitial(HashSet::new);

    public int[] modes = new int[6];
    public int[] outputWeights = new int[6];
    private boolean[] manualOverride = new boolean[6];
    private double[][] outputCredits = new double[MAX_LANES][6];

    public TileEntityCraneRouter() {
        super(0);
        java.util.Arrays.fill(outputWeights, 1);
    }

    @Override
    public String getName() {
        return "container.craneRouter";
    }

    @Override
    public int tryInsertDirect(ItemStack stack) {
        return tryInsertDirect(stack, 0);
    }

    @Override
    public int tryInsertDirect(ItemStack stack, int sourceLane) {
        if (stack.isEmpty()) return 0;
        if (sourceLane < 0 || sourceLane >= MAX_LANES) sourceLane = 0;
        final int lane = sourceLane;

        Set<BlockPos> visited = INSERTING_VISITED.get();
        if (visited.contains(pos)) {
            return 0;
        }
        visited.add(pos);

        try {
            List<Integer> outputIndices = getOutputIndices();
            if (outputIndices.isEmpty()) return 0;

            int totalWeight = 0;
            for(int index : outputIndices) totalWeight += outputWeights[index];

            outputIndices.sort((a, b) -> {
                double va = outputCredits[lane][a] + outputWeights[a];
                double vb = outputCredits[lane][b] + outputWeights[b];
                int cmp = Double.compare(vb, va);
                return cmp != 0 ? cmp : Integer.compare(a, b);
            });

            for(int index : outputIndices) {
                EnumFacing dir = getDirectionFromIndex(index);
                if(dir == null) continue;

                int accepted = tryInsertToDirection(dir, stack, sourceLane);
                if(accepted > 0) {
                    // Smooth weighted round-robin: every candidate accumulates its weight;
                    // the chosen output pays the total weight.
                    for(int candidate : outputIndices) {
                        outputCredits[sourceLane][candidate] += outputWeights[candidate];
                    }
                    outputCredits[sourceLane][index] -= totalWeight;
                    return accepted;
                }
            }

            return 0;
        } finally {
            visited.remove(pos);
        }
    }

    private int tryInsertToDirection(EnumFacing dir, ItemStack stack, int sourceLane) {
        if (isInputDirection(dir)) {
            return 0;
        }

        TileEntity targetTe = world.getTileEntity(pos.offset(dir));
        Block targetBlock = world.getBlockState(pos.offset(dir)).getBlock();

        if (targetTe instanceof IConveyorInput) {
            return ((IConveyorInput) targetTe).tryInsertDirect(stack.copy(), sourceLane);
        } else if (targetBlock instanceof BlockConveyor) {
            BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos.offset(dir));
            if (segment != null) {
                int blockIndex = segment.getBlockIndex(pos.offset(dir));
                if (blockIndex >= 0) {
                    BlockConveyor conveyor = (BlockConveyor) targetBlock;
                    EnumFacing conveyorFacing = conveyor.getLaneFacing(world, pos.offset(dir));
                    EnumFacing fromConveyorToRouter = dir.getOpposite();

                    int targetLane;
                    int routeType = BeltItemData.ROUTE_FORWARD;

                    EnumFacing left = conveyorFacing.rotateYCCW();
                    EnumFacing right = conveyorFacing.rotateY();

                    if (fromConveyorToRouter == right) {
                        routeType = BeltItemData.ROUTE_RIGHT_ENTRY;
                        targetLane = segment.getLaneCount() - 1;
                    } else if (fromConveyorToRouter == left) {
                        routeType = BeltItemData.ROUTE_LEFT_ENTRY;
                        targetLane = 0;
                    } else {
                        targetLane = sourceLane < segment.getLaneCount() ? sourceLane : 0;
                    }

                    BeltLane beltLane = segment.getLane(targetLane);
                    double slotProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5D;
                    if (beltLane.isSlotFree(slotProgress)) {
                        BeltItemData item = new BeltItemData(stack.copy(), targetLane, slotProgress);
                        item.setRouteType(routeType);
                        if (segment.insertItem(item)) {
                            segment.markDirty();
                            return stack.getCount();
                        }
                    }
                }
            }
            return 0;
        } else if (targetTe != null && targetTe.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite())) {
            IItemHandler handler = targetTe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite());
            if (handler != null) {
                ItemStack toInsert = stack.copy();
                ItemStack rest = insertIntoHandler(handler, toInsert);
                return stack.getCount() - rest.getCount();
            }
        }

        return 0;
    }

    private boolean isInputDirection(EnumFacing dir) {
        int index = getIndexFromDirection(dir);
        if (index >= 0) {
            if (modes[index] == MODE_INPUT) return true;
            if (modes[index] == MODE_OUTPUT) return false;
        }
        return isConveyorInputDirection(dir);
    }

    /** True only when the neighbour is a conveyor that feeds into the router from this side. */
    private boolean isConveyorInputDirection(EnumFacing dir) {
        BlockPos neighbor = pos.offset(dir);
        Block block = world.getBlockState(neighbor).getBlock();

        if (block instanceof BlockConveyor) {
            BlockConveyor conv = (BlockConveyor) block;
            EnumFacing convFacing = conv.getLaneFacing(world, neighbor);
            return convFacing == dir.getOpposite();
        }

        return false;
    }

    private boolean canAcceptFromDirection(EnumFacing dir) {
        if (isInputDirection(dir)) {
            return false;
        }

        TileEntity targetTe = world.getTileEntity(pos.offset(dir));
        Block targetBlock = world.getBlockState(pos.offset(dir)).getBlock();

        if (targetTe instanceof IConveyorInput) {
            return ((IConveyorInput) targetTe).canAcceptAny();
        } else if (targetBlock instanceof BlockConveyor) {
            BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos.offset(dir));
            if (segment != null) {
                int blockIndex = segment.getBlockIndex(pos.offset(dir));
                if (blockIndex >= 0) {
                    for (int lane = 0; lane < segment.getLaneCount(); lane++) {
                        BeltLane beltLane = segment.getLane(lane);
                        double slotProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5D;
                        if (beltLane.isSlotFree(slotProgress)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        } else if (targetTe != null && targetTe.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite())) {
            IItemHandler handler = targetTe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, dir.getOpposite());
            if (handler != null) {
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack slotStack = handler.getStackInSlot(i);
                    if (slotStack.isEmpty() || slotStack.getCount() < slotStack.getMaxStackSize()) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private ItemStack insertIntoHandler(IItemHandler handler, ItemStack stack) {
        ItemStack remaining = stack.copy();
        for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
            remaining = handler.insertItem(i, remaining, false);
        }
        return remaining;
    }

    private int determineTargetLane(BeltSegment segment, EnumFacing fromDirection, EnumFacing conveyorFacing, int sourceLane) {
        if (segment.getLaneCount() <= 1) return 0;

        EnumFacing left = conveyorFacing.rotateYCCW();
        EnumFacing right = conveyorFacing.rotateY();

        if (fromDirection == left) {
            return 0;
        } else if (fromDirection == right) {
            return segment.getLaneCount() - 1;
        }

        return sourceLane < segment.getLaneCount() ? sourceLane : 0;
    }

    @Override
    public boolean canAcceptAny() {
        Set<BlockPos> visited = CAN_ACCEPT_VISITED.get();
        if (visited.contains(pos)) {
            return false;
        }
        visited.add(pos);

        try {
            List<EnumFacing> outputDirs = getOutputDirections();
            if (outputDirs.isEmpty()) return false;

            for (EnumFacing dir : outputDirs) {
                if (canAcceptFromDirection(dir)) {
                    return true;
                }
            }
            return false;
        } finally {
            visited.remove(pos);
        }
    }

    @Override
    public boolean canExtractFrom(EnumFacing side) {
        int index = getIndexFromDirection(side);
        return index >= 0 && modes[index] == MODE_INPUT;
    }

    @Override
    public ItemStack extractItem(EnumFacing side, int maxAmount) {
        int index = getIndexFromDirection(side);
        if (index < 0 || modes[index] != MODE_INPUT) return ItemStack.EMPTY;

        TileEntity sourceTe = world.getTileEntity(pos.offset(side));
        if (sourceTe instanceof IConveyorOutput) {
            return ((IConveyorOutput) sourceTe).extractItem(side.getOpposite(), maxAmount);
        }
        return ItemStack.EMPTY;
    }

    public boolean isManualOverride(int index) {
        return index >= 0 && index < 6 && manualOverride[index];
    }

    public int getMode(EnumFacing side) {
        int index = getIndexFromDirection(side);
        return index >= 0 ? modes[index] : MODE_NONE;
    }

    /** Lets a non-conveyor source (for example a vertical conveyor) push through an input side. */
    public int tryInsertFromSide(ItemStack stack, EnumFacing side) {
        int index = getIndexFromDirection(side);
        if(index < 0 || modes[index] != MODE_INPUT) return 0;
        return tryInsertDirect(stack);
    }

    private List<Integer> getOutputIndices() {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            if (modes[i] == MODE_OUTPUT && outputWeights[i] > 0) {
                indices.add(i);
            }
        }
        return indices;
    }

    private List<EnumFacing> getOutputDirections() {
        List<EnumFacing> dirs = new ArrayList<>();
        for (int index : getOutputIndices()) {
            EnumFacing dir = getDirectionFromIndex(index);
            if (dir != null) {
                dirs.add(dir);
            }
        }
        return dirs;
    }

    private EnumFacing getDirectionFromIndex(int index) {
        EnumFacing[] customEnumOrder = new EnumFacing[]{
                EnumFacing.NORTH, EnumFacing.UP, EnumFacing.EAST,
                EnumFacing.SOUTH, EnumFacing.DOWN, EnumFacing.WEST
        };
        return index < customEnumOrder.length ? customEnumOrder[index] : null;
    }

    private int getIndexFromDirection(EnumFacing dir) {
        EnumFacing[] customEnumOrder = new EnumFacing[]{
                EnumFacing.NORTH, EnumFacing.UP, EnumFacing.EAST,
                EnumFacing.SOUTH, EnumFacing.DOWN, EnumFacing.WEST
        };
        for (int i = 0; i < customEnumOrder.length; i++) {
            if (customEnumOrder[i] == dir) return i;
        }
        return -1;
    }

    @Override
    public void update() {
        if (!world.isRemote) {
            boolean changed = false;
            for (int i = 0; i < 6; i++) {
                if (modes[i] == MODE_NONE && !manualOverride[i]) {
                    EnumFacing dir = getDirectionFromIndex(i);
                    BlockPos neighbor = pos.offset(dir);

                    if (dir == EnumFacing.DOWN) {
                        // A router above a vertical conveyor should feed it down.
                        // Other blocks below stay opt-in via the GUI.
                        if (!(world.getTileEntity(neighbor) instanceof TileEntityConveyorVertical)) {
                            continue;
                        }
                        modes[i] = MODE_OUTPUT;
                        changed = true;
                        continue;
                    }

                    Block block = world.getBlockState(neighbor).getBlock();

                    if (block instanceof BlockConveyor) {
                        BlockConveyor conv = (BlockConveyor) block;
                        EnumFacing convFacing = conv.getLaneFacing(world, neighbor);
                        if (convFacing == dir.getOpposite()) {
                            modes[i] = MODE_INPUT;
                            changed = true;
                        } else {
                            modes[i] = MODE_OUTPUT;
                            changed = true;
                        }
                    } else if (world.getTileEntity(neighbor) != null) {
                        modes[i] = MODE_OUTPUT;
                        changed = true;
                    }
                }
            }

            if (changed) {
                markDirty();
            }
            networkPackNT(15);
        }
    }

    /**
     * Called by the block when an adjacent block changes. If the neighbour of an
     * active output is removed (for example a broken conveyor) the side is
     * switched off instead of pointing at nothing.
     */
    public void onNeighborBlockChanged(BlockPos fromPos) {
        EnumFacing dir = getDirectionToNeighbor(fromPos);
        if (dir == null) return;

        int index = getIndexFromDirection(dir);
        if (index < 0) return;

        boolean changed = false;

        if (modes[index] == MODE_OUTPUT) {
            if (!isValidOutputTarget(dir)) {
                modes[index] = MODE_NONE;
                manualOverride[index] = false;
                changed = true;
            }
        } else if (modes[index] == MODE_INPUT) {
            // Manual inputs are intentionally allowed to point at non-conveyor blocks.
            if (!manualOverride[index] && !isConveyorInputDirection(dir)) {
                modes[index] = MODE_NONE;
                manualOverride[index] = false;
                changed = true;
            }
        }

        if (changed) {
            markDirty();
            networkPackNT(15);
        }
    }

    private EnumFacing getDirectionToNeighbor(BlockPos fromPos) {
        int dx = fromPos.getX() - pos.getX();
        int dy = fromPos.getY() - pos.getY();
        int dz = fromPos.getZ() - pos.getZ();

        for (EnumFacing facing : EnumFacing.values()) {
            if (facing.getXOffset() == dx && facing.getYOffset() == dy && facing.getZOffset() == dz) {
                return facing;
            }
        }

        return null;
    }

    /** A side can stay an output only while its neighbour is a conveyor (not feeding the router) or a tile entity. */
    private boolean isValidOutputTarget(EnumFacing dir) {
        BlockPos neighbor = pos.offset(dir);
        Block block = world.getBlockState(neighbor).getBlock();

        if (block instanceof BlockConveyor) {
            BlockConveyor conv = (BlockConveyor) block;
            return conv.getLaneFacing(world, neighbor) != dir.getOpposite();
        }

        return world.getTileEntity(neighbor) != null;
    }

    @Override
    public void serialize(ByteBuf buf) {
        for (int i = 0; i < 6; i++) {
            buf.writeInt(i < modes.length ? modes[i] : 0);
        }
        for (int i = 0; i < 6; i++) {
            buf.writeBoolean(manualOverride[i]);
        }
        for (int i = 0; i < 6; i++) {
            buf.writeInt(i < outputWeights.length ? outputWeights[i] : 1);
        }
    }

    @Override
    public void deserialize(ByteBuf buf) {
        this.modes = new int[6];
        for (int i = 0; i < 6; i++) {
            this.modes[i] = buf.readInt();
        }
        this.manualOverride = new boolean[6];
        for (int i = 0; i < 6; i++) {
            this.manualOverride[i] = buf.readBoolean();
        }
        this.outputWeights = new int[6];
        for (int i = 0; i < 6; i++) {
            this.outputWeights[i] = Math.max(0, Math.min(64, buf.readInt()));
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        if (nbt.hasKey("modes")) {
            int[] loaded = nbt.getIntArray("modes");
            if (loaded != null && loaded.length == 6) {
                this.modes = loaded;
            } else {
                this.modes = new int[6];
            }
        } else {
            this.modes = new int[6];
        }

        this.manualOverride = new boolean[6];
        for (int i = 0; i < 6; i++) {
            this.manualOverride[i] = nbt.getBoolean("manualOverride_" + i);
        }

        this.outputWeights = new int[6];
        if(nbt.hasKey("outputWeights")) {
            int[] loadedWeights = nbt.getIntArray("outputWeights");
            for(int i = 0; i < 6; i++) {
                this.outputWeights[i] = loadedWeights != null && i < loadedWeights.length ? Math.max(0, Math.min(64, loadedWeights[i])) : 1;
            }
        } else {
            java.util.Arrays.fill(this.outputWeights, 1);
        }
        this.outputCredits = new double[MAX_LANES][6];
    }

    @Override
    public @NotNull NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setIntArray("modes", this.modes);
        nbt.setIntArray("outputWeights", this.outputWeights);
        for (int i = 0; i < 6; i++) {
            nbt.setBoolean("manualOverride_" + i, this.manualOverride[i]);
        }
        return nbt;
    }

    @Override
    public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
        return new ContainerCraneRouter(player.inventory, this);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public GuiScreen provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
        return new GUICraneRouter(player.inventory, this);
    }

    @Override
    public boolean hasPermission(EntityPlayer player) {
        int xCoord = pos.getX();
        int yCoord = pos.getY();
        int zCoord = pos.getZ();
        return new Vec3d(xCoord - player.posX, yCoord - player.posY, zCoord - player.posZ).length() < 20;
    }

    @Override
    public void receiveControl(NBTTagCompound data) {
        if(data.hasKey("weightIndex")) {
            int weightIndex = data.getInteger("weightIndex");
            int weightDelta = data.getInteger("weightDelta");
            if(weightIndex < 0 || weightIndex >= 6 || modes[weightIndex] != MODE_OUTPUT) return;

            outputWeights[weightIndex] = Math.max(0, Math.min(64, outputWeights[weightIndex] + weightDelta));
            markDirty();
            return;
        }

        int i = data.getInteger("toggle");
        if (i < 0 || i >= 6) return;

        if (modes[i] == MODE_NONE) {
            modes[i] = MODE_OUTPUT;
            manualOverride[i] = true;
        } else if (modes[i] == MODE_OUTPUT) {
            modes[i] = MODE_INPUT;
            manualOverride[i] = true;
        } else if (!manualOverride[i]) {
            // Lock an auto-detected input as a manual one.
            manualOverride[i] = true;
        } else {
            modes[i] = MODE_NONE;
            manualOverride[i] = true;
        }

        markDirty();
    }

    @Override
    public boolean isItemValidForSlot(int i, ItemStack itemStack) {
        return false;
    }
}