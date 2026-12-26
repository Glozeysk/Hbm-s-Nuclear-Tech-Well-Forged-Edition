package com.hbm.blocks.network.conveyor.block;

import api.hbm.block.IToolable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.network.TileEntityConveyorScanner;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockConveyorScanner extends Block implements IToolable {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyInteger POSITION = PropertyInteger.create("position", 0, 3);

    /**
     * Model-space bounds: y -0.75..0 corresponds to 4..16 px above the conveyor below,
     * x/z cover the single lane slot the scanner model occupies for the current FACING and POSITION.
     */
    private static final AxisAlignedBB[][] SCANNER_BBS = new AxisAlignedBB[4][4];

    static {
        for(int slot = 0; slot < 4; slot++) {
            double a = slot * 0.25D;
            double b = a + 0.25D;
            SCANNER_BBS[slot][EnumFacing.NORTH.getHorizontalIndex()] = new AxisAlignedBB(0.0D, -0.75D, a, 1.0D, 0.0D, b);
            SCANNER_BBS[slot][EnumFacing.SOUTH.getHorizontalIndex()] = new AxisAlignedBB(0.0D, -0.75D, 1.0D - b, 1.0D, 0.0D, 1.0D - a);
            SCANNER_BBS[slot][EnumFacing.WEST.getHorizontalIndex()] = new AxisAlignedBB(a, -0.75D, 0.0D, b, 0.0D, 1.0D);
            SCANNER_BBS[slot][EnumFacing.EAST.getHorizontalIndex()] = new AxisAlignedBB(1.0D - b, -0.75D, 0.0D, 1.0D - a, 0.0D, 1.0D);
        }
    }

    public static int getSlotForHit(World world, BlockConveyor conveyor, BlockPos conveyorPos, Vec3d hitVec) {
        EnumFacing moveDir = conveyor.getLaneFacing(world, conveyorPos);
        double progress = conveyor.getLaneProgress(conveyorPos, moveDir, hitVec);
        int slot = (int) Math.round(progress * 4.0D - 0.5D);
        return slot < 0 ? 0 : (slot > 3 ? 3 : slot);
    }

    public static double getSlotCenterProgress(int blockIndex, int slot) {
        return blockIndex + (slot + 0.5D) * com.hbm.blocks.network.conveyor.BeltLane.ITEM_LENGTH;
    }

    public BlockConveyorScanner(Material materialIn, String s) {
        super(materialIn);
        this.setTranslationKey(s);
        this.setRegistryName(s);
        this.setHardness(3.0F);
        this.setResistance(2.0F);
        this.setCreativeTab(MainRegistry.logisticsTab);
        ModBlocks.ALL_BLOCKS.add(this);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityConveyorScanner();
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        if(!super.canPlaceBlockAt(world, pos)) return false;
        IBlockState existing = world.getBlockState(pos);
        if(!existing.getBlock().isReplaceable(world, pos)) return false;
        Block below = world.getBlockState(pos.down()).getBlock();
        return below instanceof BlockConveyor && !(below instanceof BlockConveyorChute);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        Block below = world.getBlockState(pos.down()).getBlock();
        if(below instanceof BlockConveyor && !(below instanceof BlockConveyorChute)) {
            EnumFacing facing = world.getBlockState(pos.down()).getValue(BlockConveyor.FACING);
            world.setBlockState(pos, state.withProperty(FACING, facing), 3);
        } else if(!world.isRemote) {
            world.setBlockToAir(pos);
            dropBlockAsItem(world, pos, state, 0);
        }
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if(world.isRemote) return;
        BlockPos belowPos = pos.down();
        Block below = world.getBlockState(belowPos).getBlock();
        if(!(below instanceof BlockConveyor) || below instanceof BlockConveyorChute) {
            world.setBlockToAir(pos);
            dropBlockAsItem(world, pos, state, 0);
            return;
        }
        EnumFacing facing = world.getBlockState(belowPos).getValue(BlockConveyor.FACING);
        if(state.getValue(FACING) != facing) {
            world.setBlockState(pos, state.withProperty(FACING, facing), 2);
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if(world.isRemote) return true;
        cycleScanPosition(world, pos, state, player);
        return true;
    }

    private static void cycleScanPosition(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        int next = (state.getValue(POSITION) + 1) & 3;
        world.setBlockState(pos, state.withProperty(POSITION, next), 3);
        world.notifyBlockUpdate(pos, state, state.withProperty(POSITION, next), 3);
        if(player != null) {
            player.sendStatusMessage(new TextComponentString("Scan position: " + (next + 1) + "/4"), true);
        }
    }

    @Override
    public boolean onScrew(World world, EntityPlayer player, int x, int y, int z, EnumFacing side, float fX, float fY, float fZ, EnumHand hand, IToolable.ToolType tool) {
        if(tool != IToolable.ToolType.SCREWDRIVER) return false;
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        if(!(state.getBlock() instanceof BlockConveyorScanner)) return false;
        if(!world.isRemote) {
            cycleScanPosition(world, pos, state, player);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if(!world.isRemote) {
            BlockPos below = pos.down();
            Block belowBlock = world.getBlockState(below).getBlock();
            if(belowBlock instanceof BlockConveyor) {
                world.notifyNeighborsOfStateChange(below, belowBlock, false);
            }
            world.notifyNeighborsOfStateChange(pos, state.getBlock(), false);
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean canProvidePower(IBlockState state) {
        return true;
    }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        TileEntity te = world.getTileEntity(pos);
        boolean powered = te instanceof TileEntityConveyorScanner && ((TileEntityConveyorScanner) te).isPowered();
        return powered && side.getAxis().isHorizontal() ? 15 : 0;
    }

    @Override
    public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return getWeakPower(state, world, pos, side);
    }

    @Override
    public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return side != null && side.getAxis().isHorizontal();
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityConveyorScanner && ((TileEntityConveyorScanner) te).isPowered() ? 7 : 0;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return SCANNER_BBS[state.getValue(POSITION) & 3][state.getValue(FACING).getHorizontalIndex()];
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, IBlockAccess worldIn, BlockPos pos) {
        return NULL_AABB;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, new IProperty[] {FACING, POSITION});
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        int facing = state.getValue(FACING).getHorizontalIndex() & 3;
        int position = state.getValue(POSITION) & 3;
        return facing | (position << 2);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        EnumFacing facing = EnumFacing.byHorizontalIndex(meta & 3);
        int position = (meta >> 2) & 3;
        return this.getDefaultState()
                .withProperty(FACING, facing)
                .withProperty(POSITION, position);
    }
}
