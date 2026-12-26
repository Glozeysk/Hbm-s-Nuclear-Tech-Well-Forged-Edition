package com.hbm.blocks.network.conveyor.block;

import api.hbm.block.IConveyorBelt;
import api.hbm.block.IConveyorInput;
import api.hbm.block.IConveyorVectorProvider;
import api.hbm.block.IEnterableBlock;
import com.hbm.blocks.network.conveyor.BeltSegment;
import com.hbm.blocks.network.conveyor.BeltSegmentManager;
import com.hbm.tileentity.network.TileEntityConveyor;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.List;

import javax.annotation.Nullable;

public class BlockConveyorChute extends BlockConveyor {

    public static final PropertyInteger TYPE = PropertyInteger.create("type", 0, 2);

    /** Flat side panels of the chute model are at x = 0.125 (2 px) and 0.8875 (14.2 px). */
    private static final AxisAlignedBB[] SIDE_WALLS_NS = new AxisAlignedBB[] {
            new AxisAlignedBB(0.09375D, 0.0D, 0.0D, 0.15625D, 1.0D, 1.0D),
            new AxisAlignedBB(0.85625D, 0.0D, 0.0D, 0.91875D, 1.0D, 1.0D)
    };
    private static final AxisAlignedBB[] SIDE_WALLS_EW = new AxisAlignedBB[] {
            new AxisAlignedBB(0.0D, 0.0D, 0.09375D, 1.0D, 1.0D, 0.15625D),
            new AxisAlignedBB(0.0D, 0.0D, 0.85625D, 1.0D, 1.0D, 0.91875D)
    };

    public BlockConveyorChute(Material materialIn, String s) {
        this(materialIn, s, new double[]{0.0D});
    }

    protected BlockConveyorChute(Material materialIn, String s, double[] laneOffsets) {
        super(materialIn, s, () -> laneOffsets, IConveyorVectorProvider.linear(), BlockConveyor::selectNearestLane);
    }

    @Override
    public boolean usesLaneQueues() {
        return false;
    }

    private boolean shouldGoVertical(World world, BlockPos pos, Vec3d itemPos) {
        Block belowBlock = world.getBlockState(pos.down()).getBlock();
        if (belowBlock instanceof IConveyorBelt || belowBlock instanceof IEnterableBlock) {
            return true;
        }
        return itemPos.y > pos.getY() + 0.25D;
    }

    @Override
    public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
        if (world.isRemote) return;

        if (entity instanceof EntityItem && entity.ticksExisted > 10 && !entity.isDead) {
            BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos);
            if(segment != null) {
                ItemStack stack = ((EntityItem) entity).getItem().copy();
                int lane = getClosestLaneIndex(world, pos, new Vec3d(entity.posX, entity.posY, entity.posZ));
                if(lane < 0 || lane >= segment.getLaneCount()) lane = 0;
                if(segment.insertStackAtEntry(stack, lane)) {
                    segment.markDirty();
                    entity.setDead();
                }
            }
            return;
        }

        if (shouldGoVertical(world, pos, new Vec3d(entity.posX, entity.posY, entity.posZ))) {
            entity.motionX *= 4.0D;
            entity.motionY *= 4.0D;
            entity.motionZ *= 4.0D;
        } else if (entity.posY > pos.getY() + 0.25D) {
            entity.motionX *= 3.0D;
            entity.motionY *= 3.0D;
            entity.motionZ *= 3.0D;
        }
    }

    /** Point where the closing block hands items to the adjacent horizontal conveyor. */
    public Vec3d getSideTransitionPoint(World world, BlockPos pos, Vec3d itemPos) {
        boolean isLift = this instanceof BlockConveyorLift;
        if(isLift) {
            if(world.getBlockState(pos.up()).getBlock() instanceof BlockConveyorLift) return null;
        } else {
            Block below = world.getBlockState(pos.down()).getBlock();
            if(below instanceof BlockConveyorChute && !(below instanceof BlockConveyorLift)) return null;
        }

        EnumFacing facing = world.getBlockState(pos).getValue(FACING);
        for(EnumFacing side : new EnumFacing[]{facing, facing.getOpposite(), facing.rotateY(), facing.rotateYCCW()}) {
            BlockPos targetPos = pos.offset(side);
            Block targetBlock = world.getBlockState(targetPos).getBlock();

            if(targetBlock instanceof BlockConveyor && !(targetBlock instanceof BlockConveyorChute)) {
                if(BlockConveyorBoard.hasBoard(world, targetPos)) continue;
                BlockConveyor conveyor = (BlockConveyor) targetBlock;
                Vec3d probe = new Vec3d(itemPos.x, targetPos.getY() + 0.25D, itemPos.z);
                return conveyor.getClosestSnappingPosition(world, targetPos, probe);
            }

            if(world.getTileEntity(targetPos) instanceof IConveyorInput) {
                return new Vec3d(targetPos.getX() + 0.5D, targetPos.getY() + 0.25D, targetPos.getZ() + 0.5D);
            }
        }
        return null;
    }

    @Override
    public Vec3d getTravelLocation(World world, int x, int y, int z, Vec3d itemPos, double speed) {
        BlockPos pos = new BlockPos(x, y, z);

        Vec3d side = getSideTransitionPoint(world, pos, itemPos);
        if(side != null) {
            Vec3d motion = side.subtract(itemPos);
            double len = motion.length();
            if(len > 1.0E-4D) {
                return itemPos.add(motion.scale(speed * 5.0D / len));
            }
            return side;
        }

        if (shouldGoVertical(world, pos, itemPos)) {
            double targetY = itemPos.y + speed * 4.0D;
            return new Vec3d(pos.getX() + 0.5D, targetY, pos.getZ() + 0.5D);
        }

        return super.getTravelLocation(world, x, y, z, itemPos, speed);
    }

    @Override
    public Vec3d getClosestSnappingPosition(World world, BlockPos pos, Vec3d itemPos) {
        Vec3d side = getSideTransitionPoint(world, pos, itemPos);
        if(side != null) return side;
        return super.getClosestSnappingPosition(world, pos, itemPos);
    }

    public EnumFacing getTravelDirection(World world, BlockPos pos, Vec3d itemPos) {
        if (shouldGoVertical(world, pos, itemPos)) {
            return EnumFacing.UP;
        }
        return world.getBlockState(pos).getValue(FACING);
    }

    @Override
    public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        EnumFacing facing = placer.getHorizontalFacing().getOpposite();
        worldIn.setBlockState(pos, state.withProperty(FACING, facing).withProperty(TYPE, getUpdatedType(worldIn, pos, facing)));
        if (!worldIn.isRemote) {
            BeltSegmentManager.onBlockPlaced(worldIn, pos);
        }
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
        world.setBlockState(pos, state.withProperty(TYPE, getUpdatedType(world, pos)));
    }

    public int getUpdatedType(World world, BlockPos pos) {
        return getUpdatedType(world, pos, world.getBlockState(pos).getValue(FACING));
    }

    protected boolean isSameVerticalColumnBlock(Block block) {
        return block instanceof BlockConveyorChute
                && ((BlockConveyor) block).getConveyorSpeed() == getConveyorSpeed()
                && ((BlockConveyor) block).getLaneCount() == getLaneCount();
    }

    public int getUpdatedType(World world, BlockPos pos, EnumFacing side) {
        boolean hasChuteBelow = isSameVerticalColumnBlock(world.getBlockState(pos.down()).getBlock());
        boolean hasInputBelt = false;
        Block inputBlock = world.getBlockState(pos.offset(side, 1)).getBlock();
        if (inputBlock instanceof IConveyorBelt || inputBlock instanceof IEnterableBlock) {
            hasInputBelt = true;
        }
        if (hasChuteBelow) {
            return hasInputBelt ? 2 : 1;
        }
        return 0;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityConveyor) {
            ((TileEntityConveyor) te).invalidate();
        }
        super.breakBlock(world, pos, state);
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
    public boolean doesSideBlockRendering(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing face) {
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return FULL_BLOCK_AABB;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox,
            List<AxisAlignedBB> collidingBoxes, @Nullable Entity entityIn, boolean isActualState) {
        if(this instanceof BlockConveyorLift) {
            super.addCollisionBoxToList(state, worldIn, pos, entityBox, collidingBoxes, entityIn, isActualState);
            return;
        }
        AxisAlignedBB[] walls = state.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? SIDE_WALLS_NS : SIDE_WALLS_EW;
        for(AxisAlignedBB wall : walls) {
            addCollisionBoxToList(pos, entityBox, collidingBoxes, wall);
        }
    }

    @Override
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    @Override
    public BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, new IProperty[]{FACING, TYPE});
    }

    /**
     * The legacy chute/lift blockstate only contains facing/type. The inherited
     * BlockConveyor#getActualState tries to set the CURVE property, which caused
     * a crash when breaking old chute/lift blocks (block destroy particles).
     */
    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state;
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return (state.getValue(FACING).getIndex() - 2) + (state.getValue(TYPE) << 2);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        EnumFacing enumfacing = EnumFacing.values()[(meta % 4) + 2];
        return this.getDefaultState().withProperty(FACING, enumfacing).withProperty(TYPE, meta >> 2);
    }
}