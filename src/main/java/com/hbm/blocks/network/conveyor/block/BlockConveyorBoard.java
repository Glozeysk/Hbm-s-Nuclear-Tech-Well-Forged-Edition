package com.hbm.blocks.network.conveyor.block;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.MainRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

import javax.annotation.Nullable;

public class BlockConveyorBoard extends Block {

    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    /** Model bounds: y -0.75..0 is 4..16 px above the conveyor below; corner posts span the full 16x16 footprint. */
    private static final AxisAlignedBB BOARD_BB = new AxisAlignedBB(0.0D, -0.75D, 0.0D, 1.0D, 0.0D, 1.0D);

    /** Solid side walls: 4 px thick rails along the two sides parallel to the belt, 4..16 px above the conveyor. */
    private static final AxisAlignedBB[] BOARD_WALLS_NS = new AxisAlignedBB[] {
            new AxisAlignedBB(0.0D, -0.75D, 0.0D, 0.25D, 0.0D, 1.0D),
            new AxisAlignedBB(0.75D, -0.75D, 0.0D, 1.0D, 0.0D, 1.0D)
    };
    private static final AxisAlignedBB[] BOARD_WALLS_EW = new AxisAlignedBB[] {
            new AxisAlignedBB(0.0D, -0.75D, 0.0D, 1.0D, 0.0D, 0.25D),
            new AxisAlignedBB(0.0D, -0.75D, 0.75D, 1.0D, 0.0D, 1.0D)
    };

    public BlockConveyorBoard(Material materialIn, String s) {
        super(materialIn);
        this.setTranslationKey(s);
        this.setRegistryName(s);
        this.setHardness(3.0F);
        this.setResistance(2.0F);
        this.setCreativeTab(MainRegistry.logisticsTab);
        ModBlocks.ALL_BLOCKS.add(this);
    }

    public static boolean hasBoard(World world, BlockPos conveyorPos) {
        if(world == null || conveyorPos == null) return false;
        return world.getBlockState(conveyorPos.up()).getBlock() instanceof BlockConveyorBoard;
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
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return BOARD_BB;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, IBlockAccess worldIn, BlockPos pos) {
        return NULL_AABB;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox,
            List<AxisAlignedBB> collidingBoxes, @Nullable Entity entityIn, boolean isActualState) {
        AxisAlignedBB[] walls = state.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? BOARD_WALLS_NS : BOARD_WALLS_EW;
        for(AxisAlignedBB wall : walls) {
            addCollisionBoxToList(pos, entityBox, collidingBoxes, wall);
        }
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
        return new BlockStateContainer(this, new IProperty[] {FACING});
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() & 3;
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
    }
}
