package com.hbm.blocks.network.conveyor.block;

import com.hbm.blocks.ModBlocks;
import com.hbm.tileentity.network.TileEntityConveyorVertical;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.Locale;

public class BlockConveyorVertical extends BlockContainer {

    public static final PropertyEnum<Mode> MODE = PropertyEnum.create("mode", Mode.class);
    private static final AxisAlignedBB PIPE_BB = new AxisAlignedBB(2.0D / 16.0D, 0.0D, 2.0D / 16.0D, 14.0D / 16.0D, 1.0D, 14.0D / 16.0D);

    private final double speed;
    private final int laneCount;

    public enum Mode implements IStringSerializable {
        UP,
        DOWN,
        NONE;

        @Override
        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public BlockConveyorVertical(Material material, String name, double speed, int laneCount) {
        super(material);
        this.speed = speed;
        this.laneCount = Math.max(1, laneCount);
        this.setTranslationKey(name);
        this.setRegistryName(name);
        this.setHardness(3.0F);
        this.setResistance(2.0F);
        ModBlocks.ALL_BLOCKS.add(this);
    }

    public double getSpeed() {
        return speed;
    }

    public int getLaneCount() {
        return laneCount;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityConveyorVertical(speed, laneCount);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, MODE);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        Mode[] values = Mode.values();
        int index = Math.max(0, Math.min(values.length - 1, meta));
        return this.getDefaultState().withProperty(MODE, values[index]);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(MODE).ordinal();
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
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
    public boolean isNormalCube(IBlockState state, IBlockAccess world, BlockPos pos) {
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return PIPE_BB;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return PIPE_BB;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityConveyorVertical) {
                ((TileEntityConveyorVertical) te).dropItems(world, pos);
            }
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, net.minecraft.block.Block blockIn, BlockPos fromPos) {
        super.neighborChanged(state, world, pos, blockIn, fromPos);

        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityConveyorVertical) {
                ((TileEntityConveyorVertical) te).refreshChainMode();
            }
        }
    }

    @Override
    public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
        if (world.isRemote) return;
        if (!(entity instanceof EntityItem)) return;

        EntityItem item = (EntityItem) entity;
        if (item.isDead || item.ticksExisted <= 10 || item.getItem().isEmpty()) return;

        // Only pick items up when they are actually on top of the pipe.
        if (entity.posY < pos.getY() + 0.75D) return;
        if (entity.posX < pos.getX() + 0.125D || entity.posX > pos.getX() + 0.875D) return;
        if (entity.posZ < pos.getZ() + 0.125D || entity.posZ > pos.getZ() + 0.875D) return;

        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityConveyorVertical) {
            if (((TileEntityConveyorVertical) te).tryPickupFromTop(item.getItem())) {
                item.setDead();
            }
        }
    }
}
