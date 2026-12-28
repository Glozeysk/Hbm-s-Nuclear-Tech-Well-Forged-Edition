package com.hbm.blocks.generic;

import java.util.List;
import java.util.Random;

import org.apache.logging.log4j.Level;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockPedestal.TileEntityPedestal;
import com.hbm.blocks.generic.BlockRedBrick.EnumFaceMode;
import com.hbm.config.GeneralConfig;
import com.hbm.handler.WeightedRandomChestContentFrom1710;
import com.hbm.itempool.ItemPoolsRedRoom;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemModDoor;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.main.AdvancementManager;
import com.hbm.main.MainRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;

public class BlockRedBrickKeyhole extends Block {

	public static final PropertyDirection FACING = PropertyDirection.create("facing");

	public BlockRedBrickKeyhole(Material material, String s) {
		super(material);
		this.setTranslationKey(s);
		this.setRegistryName(s);
		this.setSoundType(SoundType.STONE);
		this.setResistance(10000.0F);
		this.setCreativeTab(null);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));

		ModBlocks.ALL_BLOCKS.add(this);
	}

	@Override
	public Item getItemDropped(IBlockState state, Random rand, int fortune) {
		return Items.AIR;
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
		return new ItemStack(ModBlocks.brick_red);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(pos, placer));
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (!held.isEmpty()) {
			boolean cracked = held.getItem() == ModItems.key_red_cracked;
			if ((held.getItem() == ModItems.key_red || cracked) && facing != EnumFacing.DOWN && facing != EnumFacing.UP) {
				if (world.isRemote) {
					return true;
				}
				if (cracked) {
					held.shrink(1);
				}

				int x = pos.getX();
				int y = pos.getY();
				int z = pos.getZ();
				generateRoom(world, x - facing.getXOffset() * 4, y - 2, z - facing.getZOffset() * 4, facing);
				ItemModDoor.placeDoor(world, pos.down(), facing.getOpposite(), ModBlocks.door_red, false);
				world.playSound(null, player.posX, player.posY, player.posZ, HBMSoundHandler.lockOpen, SoundCategory.BLOCKS, 1.0F, 1.0F);
				AdvancementManager.grantAchievement(player, AdvancementManager.achRedRoom);

				if (GeneralConfig.enableExtendedLogging) {
					MainRegistry.logger.log(Level.INFO, "[BLACK ROOM] Opened black room at " + x + " / " + y + " / " + z + " by " + player.getDisplayNameString() + "!");
				}

				return true;
			}
		}

		return false;
	}

	protected static void generateRoom(World world, int x, int y, int z, EnumFacing dir) {
		int size = 9;
		int height = 5;
		int width = size / 2;

		IBlockState brickNone = ModBlocks.brick_red.getDefaultState().withProperty(BlockRedBrick.FACE, EnumFaceMode.NONE).withProperty(BlockRedBrick.SECRET, false);

		// Outer Edges, top and bottom
		for (int i = -width; i <= width; i++) {
			world.setBlockState(new BlockPos(x + i, y, z + width), brickNone, 3);
			world.setBlockState(new BlockPos(x + i, y, z - width), brickNone, 3);
			world.setBlockState(new BlockPos(x + width, y, z + i), brickNone, 3);
			world.setBlockState(new BlockPos(x - width, y, z + i), brickNone, 3);
			world.setBlockState(new BlockPos(x + i, y + height - 1, z + width), brickNone, 3);
			world.setBlockState(new BlockPos(x + i, y + height - 1, z - width), brickNone, 3);
			world.setBlockState(new BlockPos(x + width, y + height - 1, z + i), brickNone, 3);
			world.setBlockState(new BlockPos(x - width, y + height - 1, z + i), brickNone, 3);
		}

		for (int i = 1; i <= height - 2; i++) {
			// Outer edges, sides
			world.setBlockState(new BlockPos(x + width, y + i, z + width), brickNone, 3);
			world.setBlockState(new BlockPos(x + width, y + i, z - width), brickNone, 3);
			world.setBlockState(new BlockPos(x - width, y + i, z + width), brickNone, 3);
			world.setBlockState(new BlockPos(x - width, y + i, z - width), brickNone, 3);

			// Walls
			for (int j = -width + 1; j <= width - 1; j++) {
				if (dir != EnumFacing.EAST) world.setBlockState(new BlockPos(x + width, y + i, z + j), brickNone, 3);
				if (dir != EnumFacing.WEST) world.setBlockState(new BlockPos(x - width, y + i, z + j), brickNone, 3);
				if (dir != EnumFacing.SOUTH) world.setBlockState(new BlockPos(x + j, y + i, z + width), brickNone, 3);
				if (dir != EnumFacing.NORTH) world.setBlockState(new BlockPos(x + j, y + i, z - width), brickNone, 3);
			}
		}

		for (int i = -width + 1; i <= width - 1; i++) {
			for (int j = -width + 1; j <= width - 1; j++) {
				// Floor and ceiling
				world.setBlockState(new BlockPos(x + i, y, z + j), brickNone, 3);
				world.setBlockState(new BlockPos(x + i, y + height - 1, z + j), brickNone, 3);

				for (int k = 1; k <= height - 2; k++) {
					world.setBlockToAir(new BlockPos(x + i, y + k, z + j));
				}
			}
		}

		spawnPedestalItem(world, new BlockPos(x, y + 1, z), ItemPoolsRedRoom.POOL_BLACK_SLAB);
		if (world.rand.nextBoolean()) spawnPedestalItem(world, new BlockPos(x + 2, y + 1, z), ItemPoolsRedRoom.POOL_BLACK_PART);
		if (world.rand.nextBoolean()) spawnPedestalItem(world, new BlockPos(x - 2, y + 1, z), ItemPoolsRedRoom.POOL_BLACK_PART);
		if (world.rand.nextBoolean()) spawnPedestalItem(world, new BlockPos(x, y + 1, z + 2), ItemPoolsRedRoom.POOL_BLACK_PART);
		if (world.rand.nextBoolean()) spawnPedestalItem(world, new BlockPos(x, y + 1, z - 2), ItemPoolsRedRoom.POOL_BLACK_PART);

		// Clear dropped items
		List<EntityItem> items = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(x + 0.5, y, z + 0.5, x + 0.5, y + height, z + 0.5).grow(size / 2D, 0, size / 2D));
		for (EntityItem item : items) {
			item.setDead();
		}

		if (y >= 15) {
			IBlockState secretBrick = ModBlocks.brick_red.getDefaultState().withProperty(BlockRedBrick.FACE, EnumFaceMode.NONE).withProperty(BlockRedBrick.SECRET, true);
			world.setBlockState(new BlockPos(x - width * dir.getXOffset(), y + 2, z - width * dir.getZOffset()), secretBrick, 3);
		}
	}

	public static void spawnPedestalItem(World world, BlockPos pos, WeightedRandomChestContentFrom1710[] pool) {
		if (pool == null || pool.length == 0) {
			return;
		}
		world.setBlockState(pos, ModBlocks.pedestal.getDefaultState(), 3);
		TileEntity te = world.getTileEntity(pos);
		if (te instanceof TileEntityPedestal) {
			TileEntityPedestal pedestal = (TileEntityPedestal) te;
			pedestal.item = ItemPoolsRedRoom.getStack(pool, world.rand);
			pedestal.markDirty();
			IBlockState state = world.getBlockState(pos);
			world.notifyBlockUpdate(pos, state, state, 3);
		}
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		EnumFacing facing = meta >= 0 && meta < EnumFacing.values().length ? EnumFacing.byIndex(meta) : null;
		return this.getDefaultState().withProperty(FACING, facing != null ? facing : EnumFacing.NORTH);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getIndex();
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { FACING });
	}
}
