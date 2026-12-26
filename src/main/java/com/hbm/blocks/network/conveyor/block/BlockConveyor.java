package com.hbm.blocks.network.conveyor.block;

import api.hbm.block.IConveyorBelt;
import api.hbm.block.IConveyorItem;
import api.hbm.block.IConveyorLaneProvider;
import api.hbm.block.IConveyorLaneSelector;
import api.hbm.block.IConveyorPackage;
import api.hbm.block.IConveyorVectorProvider;
import api.hbm.block.IEnterableBlock;
import api.hbm.block.IToolable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.conveyor.*;
import com.hbm.blocks.network.conveyor.block.crane.BlockCraneEjectorBase;
import com.hbm.blocks.network.conveyor.block.crane.BlockCraneRouter;
import com.hbm.blocks.network.conveyor.crane.CraneSorter;
import com.hbm.tileentity.network.TileEntityConveyor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;

public class BlockConveyor extends Block implements IConveyorBelt, IEnterableBlock, IToolable {

	public static final PropertyDirection FACING = BlockHorizontal.FACING;
	public static final PropertyEnum<CurveType> CURVE = PropertyEnum.create("curve", CurveType.class);
	public static final AxisAlignedBB CONVEYOR_BB = new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.25D, 1.0D);
	protected static final double EPS = 1.0E-5D;

	public enum CurveType implements IStringSerializable {
		NONE, LEFT, RIGHT;

		@Override
		public String getName() {
			return name().toLowerCase();
		}
	}

	protected final IConveyorLaneProvider laneProvider;
	protected final IConveyorVectorProvider vectorProvider;
	protected final IConveyorLaneSelector laneSelector;
	protected final ConveyorEntryPoints entryPoints;

	public BlockConveyor(Material materialIn, String s) {
		this(materialIn, s, () -> new double[]{0.0D}, IConveyorVectorProvider.linear(), BlockConveyor::selectNearestLane, createSingleEntryPoints());
	}

	public BlockConveyor(Material materialIn, String s, IConveyorLaneProvider laneProvider) {
		this(materialIn, s, laneProvider, IConveyorVectorProvider.linear(), BlockConveyor::selectNearestLane, null);
	}

	public BlockConveyor(Material materialIn, String s, IConveyorLaneProvider laneProvider, IConveyorVectorProvider vectorProvider, IConveyorLaneSelector laneSelector) {
		this(materialIn, s, laneProvider, vectorProvider, laneSelector, null);
	}

	public BlockConveyor(Material materialIn, String s, IConveyorLaneProvider laneProvider, IConveyorVectorProvider vectorProvider, IConveyorLaneSelector laneSelector, ConveyorEntryPoints entryPoints) {
		super(materialIn);
		this.setTranslationKey(s);
		this.setRegistryName(s);
		this.laneProvider = laneProvider;
		this.vectorProvider = vectorProvider;
		this.laneSelector = laneSelector;
		this.entryPoints = entryPoints;
		ModBlocks.ALL_BLOCKS.add(this);
	}

	public ConveyorEntryPoints getEntryPoints() {
		return entryPoints;
	}

	static ConveyorEntryPoints createSingleEntryPoints() {
		double[][][] rightPoints = {
				{{14, 3}, {10, 3}, {8, 6}},
				{{14, 4}, {10, 4}, {8, 6}},
				{{14, 8}, {10, 8}, {8, 10}},
				{{14, 12}, {10, 12}, {8, 14}},
				{{14, 13}, {10, 13}, {8, 14}}
		};
		double[][][] leftPoints = {
				{{2, 3}, {6, 3}, {8, 6}},
				{{2, 4}, {6, 4}, {8, 6}},
				{{2, 8}, {6, 8}, {8, 10}},
				{{2, 12}, {6, 12}, {8, 14}},
				{{2, 13}, {6, 13}, {8, 14}}
		};
		return new ConveyorEntryPoints(leftPoints, rightPoints, 0.625D);
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Nullable
	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return new TileEntityConveyor();
	}

	public double getConveyorSpeed() {
		return 0.0625D;
	}

	public double[] getLaneOffsets() {
		return laneProvider.getLaneOffsets();
	}

	public int getLaneCount() {
		return getLaneOffsets().length;
	}

	public EnumFacing getLaneFacing(IBlockAccess world, BlockPos pos) {
		return world.getBlockState(pos).getValue(FACING).getOpposite();
	}

	public IConveyorVectorProvider getVectorProvider() {
		return vectorProvider;
	}

	public Vec3d getWorldPosition(BlockPos pos, EnumFacing facing, double lateralOffset, double progress) {
		return vectorProvider.getPoint(pos, facing, lateralOffset, progress);
	}

	public Vec3d getLanePoint(BlockPos pos, EnumFacing facing, int laneIndex, double progress) {
		double[] offsets = getLaneOffsets();
		if (laneIndex < 0 || laneIndex >= offsets.length) {
			laneIndex = 0;
		}
		return getWorldPosition(pos, facing, offsets[laneIndex], progress);
	}

	public Vec3d getLanePosition(BlockPos pos, EnumFacing facing, int laneIndex) {
		return getLanePoint(pos, facing, laneIndex, 0.5D);
	}

	public double getLaneProgress(BlockPos pos, EnumFacing facing, Vec3d itemPos) {
		double dx = itemPos.x - (pos.getX() + 0.5D);
		double dz = itemPos.z - (pos.getZ() + 0.5D);
		return 0.5D + dx * facing.getXOffset() + dz * facing.getZOffset();
	}

	public double getLaneLateralOffset(BlockPos pos, EnumFacing facing, Vec3d itemPos) {
		EnumFacing right = facing.rotateY();
		double dx = itemPos.x - (pos.getX() + 0.5D);
		double dz = itemPos.z - (pos.getZ() + 0.5D);
		return dx * right.getXOffset() + dz * right.getZOffset();
	}

	public boolean isVerticalConveyor() {
		return false;
	}

	public boolean usesLaneQueues() {
		return true;
	}

	public int getClosestLaneIndex(World world, BlockPos pos, Vec3d probePoint) {
		return laneSelector.selectLane(world, pos, getLaneFacing(world, pos), probePoint, getLaneOffsets(), vectorProvider);
	}

	@Override
	public boolean canItemStay(World world, int x, int y, int z, Vec3d itemPos) {
		return true;
	}

	@Override
	public Vec3d getTravelLocation(World world, int x, int y, int z, Vec3d itemPos, double speed) {
		BlockPos pos = new BlockPos(x, y, z);
		EnumFacing facing = getLaneFacing(world, pos);
		int lane = getClosestLaneIndex(world, pos, itemPos);
		double moveSpeed = speed;

		double currentProgress = getLaneProgress(pos, facing, itemPos);
		double currentLateral = getLaneLateralOffset(pos, facing, itemPos);
		double targetLateral = getLaneOffsets()[lane];
		double lateralDiff = targetLateral - currentLateral;
		double lateralStep = MathHelper.clamp(lateralDiff, -moveSpeed, moveSpeed);

		return getWorldPosition(pos, facing, currentLateral + lateralStep, currentProgress + moveSpeed);
	}

	@Override
	public Vec3d getClosestSnappingPosition(World world, BlockPos pos, Vec3d itemPos) {
		EnumFacing facing = getLaneFacing(world, pos);
		int lane = getClosestLaneIndex(world, pos, itemPos);
		double progress = MathHelper.clamp(getLaneProgress(pos, facing, itemPos),
				BeltLane.ITEM_LENGTH * 0.5, 1.0 - BeltLane.ITEM_LENGTH * 0.5);
		return getLanePoint(pos, facing, lane, progress);
	}

	@Override
	public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
		if (entity instanceof EntityItem) {
			// Items are picked up by the belt and later ejected at the open end by BeltSegment.
			if (world.isRemote) return;
			if (entity.ticksExisted > 10 && !entity.isDead) {
				BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos);
				if (segment == null) return;

				int blockIndex = segment.getBlockIndex(pos);
				if (blockIndex < 0) return;

				Vec3d entityPos = new Vec3d(entity.posX, entity.posY, entity.posZ);
				int lane = getClosestLaneIndex(world, pos, entityPos);
				if (lane < 0 || lane >= segment.getLaneCount()) return;

				double slotProgress = blockIndex + BeltLane.ITEM_LENGTH * 0.5;
				BeltLane beltLane = segment.getLane(lane);
				if (!beltLane.isSlotFree(slotProgress)) return;

				ItemStack stack = ((EntityItem) entity).getItem().copy();
				if (segment.insertStack(stack, lane, slotProgress)) {
					entity.setDead();
				}
			}
			return;
		}

		if (entity.isDead || entity.noClip) return;
		if (entity.isSneaking()) return;
		// The local player is moved client-side too, otherwise the server's motion
		// would fight the player's own movement. Other entities are server-driven.
		if (world.isRemote && !(entity instanceof EntityPlayer)) return;

		// Only entities standing directly on the 4px-high belt model are carried.
		double feetHeight = entity.posY - pos.getY();
		if (feetHeight < 4.0D / 16.0D - 1.0E-4D || feetHeight > 4.1D / 16.0D) return;
		// Only the block containing the entity's center may move it; never grab from neighbors.
		if (entity.posX < pos.getX() || entity.posX >= pos.getX() + 1.0D) return;
		if (entity.posZ < pos.getZ() || entity.posZ >= pos.getZ() + 1.0D) return;

		EnumFacing moveDir = getLaneFacing(world, pos);

		if(!world.isRemote) {
			checkEntityScannerCrossing(world, pos, entity, moveDir);
		}

		double speed = getConveyorSpeed() * 2.0D;
		double along = entity.motionX * moveDir.getXOffset() + entity.motionZ * moveDir.getZOffset();

		if (along < speed) {
			double add = speed - along;
			entity.motionX += moveDir.getXOffset() * add;
			entity.motionZ += moveDir.getZOffset() * add;
		}

		Vec3d entityPos = new Vec3d(entity.posX, entity.posY, entity.posZ);
		int lane = getClosestLaneIndex(world, pos, entityPos);
		// Players can step off sideways freely instead of being pulled back to the lane center.
		if (lane >= 0 && !(entity instanceof EntityPlayer)) {
			double targetLateral = getLaneOffsets()[lane];
			EnumFacing right = moveDir.rotateY();
			double lateral = (entity.posX - (pos.getX() + 0.5D)) * right.getXOffset()
					+ (entity.posZ - (pos.getZ() + 0.5D)) * right.getZOffset();
			double correction = MathHelper.clamp((targetLateral - lateral) * 0.2D, -0.04D, 0.04D);
			entity.motionX += right.getXOffset() * correction;
			entity.motionZ += right.getZOffset() * correction;
		}

		// Keep the item-style ejection at an open end: if the next block is air,
		// throw the entity forward and slightly upward as it leaves the belt.
		BlockPos nextPos = pos.offset(moveDir);
		Block nextBlock = world.getBlockState(nextPos).getBlock();
		if (!(nextBlock instanceof BlockConveyor) && world.isAirBlock(nextPos)) {
			double progress = getLaneProgress(pos, moveDir, entityPos);
			if (progress > 0.6D) {
				double ejectSpeed = speed * 1.5D;
				double alongEject = entity.motionX * moveDir.getXOffset() + entity.motionZ * moveDir.getZOffset();
				if (alongEject < ejectSpeed) {
					double add = ejectSpeed - alongEject;
					entity.motionX += moveDir.getXOffset() * add;
					entity.motionZ += moveDir.getZOffset() * add;
				}
				entity.motionY = Math.max(entity.motionY, 0.1D);
			}
		}

		entity.velocityChanged = true;
	}

	private void checkEntityScannerCrossing(World world, BlockPos pos, Entity entity, EnumFacing moveDir) {
		BlockPos scannerPos = pos.up();
		if(!world.isBlockLoaded(scannerPos)) return;
		IBlockState scannerState = world.getBlockState(scannerPos);
		if(!(scannerState.getBlock() instanceof BlockConveyorScanner)) return;

		TileEntity scannerTe = world.getTileEntity(scannerPos);
		if(!(scannerTe instanceof com.hbm.tileentity.network.TileEntityConveyorScanner)) return;

		int slot = scannerState.getValue(BlockConveyorScanner.POSITION) & 3;
		double center = (slot + 0.5D) * BeltLane.ITEM_LENGTH;
		double current = getLaneProgress(pos, moveDir, new Vec3d(entity.posX, entity.posY, entity.posZ));
		double previous = getLaneProgress(pos, moveDir, new Vec3d(entity.prevPosX, entity.prevPosY, entity.prevPosZ));

		if(current > previous + EPS && previous <= center + EPS && current >= center - EPS) {
			((com.hbm.tileentity.network.TileEntityConveyorScanner) scannerTe).triggerDetected();
		}
	}

	private static Vec3d getItemProbe(BlockPos pos, IConveyorItem entity) {
		if(entity instanceof Entity) {
			Entity e = (Entity) entity;
			return new Vec3d(e.posX, pos.getY() + 0.25D, e.posZ);
		}
		return new Vec3d(pos.getX() + 0.5D, pos.getY() + 0.25D, pos.getZ() + 0.5D);
	}

	private double getItemEnterProgress(World world, BlockPos pos, BeltSegment segment, Vec3d probe) {
		int blockIndex = segment.getBlockIndex(pos);
		double local = getLaneProgress(pos, getLaneFacing(world, pos), probe);
		local = MathHelper.clamp(local, BeltLane.ITEM_LENGTH * 0.5D, 1.0D - BeltLane.ITEM_LENGTH * 0.5D);
		return blockIndex + local;
	}

	@Override
	public boolean canItemEnter(World world, int x, int y, int z, EnumFacing dir, IConveyorItem entity) {
		BlockPos pos = new BlockPos(x, y, z);
		if(isSideInputBlockedByBoard(world, pos, dir)) return false;
		BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos);
		if(segment == null) return false;

		int blockIndex = segment.getBlockIndex(pos);
		if(blockIndex < 0) return false;

		Vec3d probe = getItemProbe(pos, entity);
		int lane = getClosestLaneIndex(world, pos, probe);
		if(lane < 0 || lane >= segment.getLaneCount()) return false;

		if(segment.isVertical()) {
			return segment.isEntrySlotFree(lane);
		}
		return segment.getLane(lane).isSlotFree(getItemEnterProgress(world, pos, segment, probe));
	}

	@Override
	public void onItemEnter(World world, int x, int y, int z, EnumFacing dir, IConveyorItem entity) {
		ItemStack stack = entity.getItemStack().copy();
		if(stack.isEmpty()) return;

		BlockPos pos = new BlockPos(x, y, z);
		if(isSideInputBlockedByBoard(world, pos, dir)) {
			world.spawnEntity(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack));
			return;
		}
		BeltSegment segment = BeltSegmentManager.getOrCreateSegment(world, pos);
		int blockIndex = segment == null ? -1 : segment.getBlockIndex(pos);
		Vec3d probe = getItemProbe(pos, entity);
		int lane = getClosestLaneIndex(world, pos, probe);

		if(segment != null && blockIndex >= 0 && lane >= 0 && lane < segment.getLaneCount()) {
			boolean inserted;
			if(segment.isVertical()) {
				inserted = segment.insertStackAtEntry(stack, lane);
			} else {
				double slotProgress = getItemEnterProgress(world, pos, segment, probe);
				inserted = segment.insertStack(stack, lane, slotProgress);
			}
			if(inserted) {
				segment.markDirty();
				return;
			}
		}

		world.spawnEntity(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, stack));
	}

	@Override
	public boolean canPackageEnter(World world, int x, int y, int z, EnumFacing dir, IConveyorPackage entity) {
		return false;
	}

	@Override
	public void onPackageEnter(World world, int x, int y, int z, EnumFacing dir, IConveyorPackage entity) {
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote) {
			BlockPos above = pos.up();
			if(world.getBlockState(above).getBlock() instanceof BlockConveyorScanner) {
				world.destroyBlock(above, true);
			}
			BeltSegmentManager.onBlockRemoved(world, pos, state);
		}
		super.breakBlock(world, pos, state);
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		worldIn.setBlockState(pos, state.withProperty(FACING, placer.getHorizontalFacing().getOpposite()));
		if (!worldIn.isRemote) {
			BeltSegmentManager.onBlockPlaced(worldIn, pos);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if(!world.isRemote) {
			world.notifyBlockUpdate(pos, state, state, 3);
		}
	}

	@Override
	public boolean canProvidePower(IBlockState state) {
		return true;
	}

	@Override
	public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		if(side != null && side.getAxis().isHorizontal()) {
			IBlockState above = world.getBlockState(pos.up());
			if(above.getBlock() instanceof BlockConveyorScanner) {
				TileEntity te = world.getTileEntity(pos.up());
				if(te instanceof com.hbm.tileentity.network.TileEntityConveyorScanner
						&& ((com.hbm.tileentity.network.TileEntityConveyorScanner) te).isPowered()) {
					return 15;
				}
			}
		}
		return 0;
	}

	@Override
	public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return getWeakPower(state, world, pos, side);
	}

	@Override
	public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return side != null && side.getAxis().isHorizontal();
	}

	private boolean isSideInputBlockedByBoard(World world, BlockPos pos, EnumFacing dir) {
		if(dir == null || !BlockConveyorBoard.hasBoard(world, pos)) return false;
		EnumFacing moveDir = getLaneFacing(world, pos);
		return dir.getAxis() != moveDir.getAxis();
	}

	@Override
	public boolean onScrew(World world, EntityPlayer player, int x, int y, int z, EnumFacing side, float fX, float fY, float fZ, EnumHand hand, IToolable.ToolType tool) {
		if (tool != IToolable.ToolType.SCREWDRIVER) return false;
		BlockPos pos = new BlockPos(x, y, z);
		IBlockState state = world.getBlockState(pos);
		EnumFacing currentFacing = state.getValue(FACING);

		if (!world.isRemote) {
			BeltSegmentManager.onBlockRotated(world, pos);
		}

		world.setBlockState(pos, state.withProperty(FACING, currentFacing.rotateY()));

		if (!world.isRemote) {
			BeltSegmentManager.onBlockPlaced(world, pos);
		}

		return true;
	}

	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.MODEL;
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isBlockNormalCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isNormalCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isNormalCube(IBlockState state, IBlockAccess world, BlockPos pos) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public BlockFaceShape getBlockFaceShape(IBlockAccess worldIn, IBlockState state, BlockPos pos, EnumFacing face) {
		return BlockFaceShape.CENTER;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return CONVEYOR_BB;
	}

	@Override
	@Nullable
	public RayTraceResult collisionRayTrace(IBlockState blockState, World worldIn, BlockPos pos, Vec3d start, Vec3d end) {
		// Scanner/board models are mounted on top of the conveyor and their bounding boxes hang
		// down into this block's cell. The ray marcher only tests the block of the cell the ray is in,
		// so forward hit tests to the block above or side targeting will miss it.
		BlockPos abovePos = pos.up();
		IBlockState above = worldIn.getBlockState(abovePos);
		Block aboveBlock = above.getBlock();
		if(aboveBlock instanceof BlockConveyorScanner || aboveBlock instanceof BlockConveyorBoard) {
			RayTraceResult hit = above.collisionRayTrace(worldIn, abovePos, start, end);
			if(hit != null) return hit;
		}
		return super.collisionRayTrace(blockState, worldIn, pos, start, end);
	}

	@Override
	public BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[]{FACING, CURVE});
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getIndex();
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		EnumFacing enumFacing = EnumFacing.byIndex(meta);
		if (enumFacing.getAxis() == EnumFacing.Axis.Y) enumFacing = EnumFacing.NORTH;
		return this.getDefaultState().withProperty(FACING, enumFacing).withProperty(CURVE, CurveType.NONE);
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		EnumFacing facing = state.getValue(FACING);
		CurveType curve = detectCurve(world, pos, facing);
		return state.withProperty(CURVE, curve);
	}

	private CurveType detectCurve(IBlockAccess world, BlockPos pos, EnumFacing facing) {
		EnumFacing moveDir = facing.getOpposite();

		BlockPos backPos = pos.offset(moveDir.getOpposite());
		IBlockState backState = world.getBlockState(backPos);
		if (backState.getBlock().getClass() == this.getClass()) {
			EnumFacing backMoveDir = backState.getValue(FACING).getOpposite();
			if (backMoveDir == moveDir) {
				return CurveType.NONE;
			}
		}

		EnumFacing leftSide = moveDir.rotateYCCW();
		BlockPos leftPos = pos.offset(leftSide);
		IBlockState leftState = world.getBlockState(leftPos);
		boolean leftFeeds = isSideFeeding(world, leftState, moveDir, leftSide.getOpposite(), leftPos);

		EnumFacing rightSide = moveDir.rotateY();
		BlockPos rightPos = pos.offset(rightSide);
		IBlockState rightState = world.getBlockState(rightPos);
		boolean rightFeeds = isSideFeeding(world, rightState, moveDir, rightSide.getOpposite(), rightPos);

		if (leftFeeds && !rightFeeds) return CurveType.LEFT;
		if (rightFeeds && !leftFeeds) return CurveType.RIGHT;

		return CurveType.NONE;
	}

	private boolean isSideFeeding(IBlockAccess world, IBlockState sideState, EnumFacing moveDir, EnumFacing sideToConveyor, BlockPos sidePos) {
		Block sideBlock = sideState.getBlock();

		if (sideBlock.getClass() == this.getClass()) {
			EnumFacing sideMoveDir = sideState.getValue(FACING).getOpposite();
			return sideMoveDir == sideToConveyor;
		}

		if (sideBlock instanceof BlockCraneEjectorBase) {
			EnumFacing ejectorFacing = sideState.getValue(net.minecraft.block.BlockHorizontal.FACING);
			return ejectorFacing == sideToConveyor.getOpposite();
		}

		if (sideBlock instanceof CraneSorter) {
			net.minecraft.tileentity.TileEntity te = world.getTileEntity(sidePos);
			if (te instanceof com.hbm.tileentity.network.TileEntityCraneSorter) {
				com.hbm.tileentity.network.TileEntityCraneSorter sorter = (com.hbm.tileentity.network.TileEntityCraneSorter) te;
				if (sorter.modes == null) return false;
				int sideIndex = getIndexFromDirection(sideToConveyor);
				return sideIndex >= 0 && sorter.modes[sideIndex] != com.hbm.tileentity.network.TileEntityCraneSorter.MODE_NONE;
			}
		}

		if (sideBlock instanceof BlockCraneRouter) {
			net.minecraft.tileentity.TileEntity te = world.getTileEntity(sidePos);
			if (te instanceof com.hbm.tileentity.network.TileEntityCraneRouter) {
				com.hbm.tileentity.network.TileEntityCraneRouter router = (com.hbm.tileentity.network.TileEntityCraneRouter) te;
				if (router.modes == null) return false;
				int sideIndex = getIndexFromDirection(sideToConveyor);
				return sideIndex >= 0 && router.modes[sideIndex] == com.hbm.tileentity.network.TileEntityCraneRouter.MODE_OUTPUT;
			}
		}

		return false;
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
	public IBlockState withRotation(IBlockState state, Rotation rot) {
		return state.withProperty(FACING, rot.rotate(state.getValue(FACING)));
	}

	@Override
	public IBlockState withMirror(IBlockState state, Mirror mirrorIn) {
		return state.withRotation(mirrorIn.toRotation(state.getValue(FACING)));
	}

	protected static int clampLane(int lane, int laneCount) {
		if (laneCount <= 0) return 0;
		if (lane < 0) return 0;
		if (lane >= laneCount) return laneCount - 1;
		return lane;
	}

	public static int selectNearestLane(World world, BlockPos pos, EnumFacing facing, Vec3d probePoint, double[] laneOffsets, IConveyorVectorProvider vectorProvider) {
		int bestLane = 0;
		double bestDist = Double.MAX_VALUE;

		for (int i = 0; i < laneOffsets.length; i++) {
			Vec3d a = vectorProvider.getPoint(pos, facing, laneOffsets[i], 0.0D);
			Vec3d b = vectorProvider.getPoint(pos, facing, laneOffsets[i], 1.0D);
			double dist = distanceSqToSegmentXZ(probePoint, a, b);

			if (dist < bestDist) {
				bestDist = dist;
				bestLane = i;
			}
		}

		return bestLane;
	}

	public static double distanceSqToSegmentXZ(Vec3d p, Vec3d a, Vec3d b) {
		double abx = b.x - a.x;
		double abz = b.z - a.z;
		double apx = p.x - a.x;
		double apz = p.z - a.z;

		double abLenSq = abx * abx + abz * abz;
		if (abLenSq <= 1.0E-8D) {
			return (p.x - a.x) * (p.x - a.x) + (p.z - a.z) * (p.z - a.z);
		}

		double t = MathHelper.clamp((apx * abx + apz * abz) / abLenSq, 0.0D, 1.0D);
		double cx = a.x + abx * t;
		double cz = a.z + abz * t;
		return (p.x - cx) * (p.x - cx) + (p.z - cz) * (p.z - cz);
	}

	public static class IncomingRoute {
		public final int lane;
		public final double progress;

		public IncomingRoute(int lane, double progress) {
			this.lane = lane;
			this.progress = progress;
		}

		public static final IncomingRoute NONE = new IncomingRoute(-1, 0.0D);
	}

	public IncomingRoute resolveIncomingRoute(World world, BlockPos fromPos, BlockConveyor fromConveyor, int fromLane, BlockPos toPos) {
		EnumFacing fromFacing = fromConveyor.getLaneFacing(world, fromPos);

		EnumFacing enterDir = EnumFacing.getFacingFromVector(
				(float)(toPos.getX() - fromPos.getX()),
				0,
				(float)(toPos.getZ() - fromPos.getZ())
		);

		if (enterDir != fromFacing) return IncomingRoute.NONE;

		int targetLane = fromLane < getLaneCount() ? fromLane : getLaneCount() - 1;
		double entryProgress = BeltLane.ITEM_LENGTH * 0.5;

		return new IncomingRoute(targetLane, entryProgress);
	}
}