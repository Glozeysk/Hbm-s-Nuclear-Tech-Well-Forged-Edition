package com.hbm.blocks.generic;

import java.util.List;
import java.util.Random;

import org.apache.logging.log4j.Level;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockPedestal.TileEntityPedestal;
import com.hbm.blocks.generic.BlockRedBrick.EnumFaceMode;
import com.hbm.config.GeneralConfig;
import com.hbm.itempool.ItemPoolsRedRoom;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemModDoor;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.main.AdvancementManager;
import com.hbm.main.MainRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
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

public class BlockKeyhole extends Block {

	public BlockKeyhole(String s) {
		super(Material.ROCK);
		this.setTranslationKey(s);
		this.setRegistryName(s);
		this.setSoundType(SoundType.STONE);
		// Matches the stone hardness and resistance inherited from BlockStone in the donor.
		this.setHardness(1.5F);
		this.setResistance(10.0F);
		this.setCreativeTab(null);

		ModBlocks.ALL_BLOCKS.add(this);
	}

	@Override
	public Item getItemDropped(IBlockState state, Random rand, int fortune) {
		return Item.getItemFromBlock(Blocks.COBBLESTONE);
	}

	@Override
	protected boolean canSilkHarvest() {
		return false;
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
		return new ItemStack(Blocks.STONE);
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
					MainRegistry.logger.log(Level.INFO, "[RED ROOM] Opened red room at " + x + " / " + y + " / " + z + " by " + player.getDisplayNameString() + "!");
				}

				return true;
			}
		}

		return false;
	}

	protected static void generateRoom(World world, int x, int y, int z, EnumFacing entrance) {
		int size = 9;
		int height = 5;
		int width = size / 2;

		IBlockState brickNone = brickState(EnumFaceMode.NONE);
		IBlockState brickWest = brickState(EnumFaceMode.WEST);
		IBlockState brickEast = brickState(EnumFaceMode.EAST);
		IBlockState brickNorth = brickState(EnumFaceMode.NORTH);
		IBlockState brickSouth = brickState(EnumFaceMode.SOUTH);
		IBlockState brickUp = brickState(EnumFaceMode.UP);
		IBlockState brickDown = brickState(EnumFaceMode.DOWN);
		IBlockState concreteRed = ModBlocks.concrete_red.getDefaultState();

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
				world.setBlockState(new BlockPos(x + width, y + i, z + j), brickWest, 3);
				world.setBlockState(new BlockPos(x - width, y + i, z + j), brickEast, 3);
				world.setBlockState(new BlockPos(x + j, y + i, z + width), brickNorth, 3);
				world.setBlockState(new BlockPos(x + j, y + i, z - width), brickSouth, 3);
			}
		}

		int entranceIndex;
		switch (entrance) {
			case EAST: entranceIndex = 0; break;
			case WEST: entranceIndex = 1; break;
			case SOUTH: entranceIndex = 2; break;
			case NORTH: entranceIndex = 3; break;
			default: entranceIndex = -1; break;
		}

		int r = world.rand.nextInt(entranceIndex >= 0 ? 3 : 4);
		if (entranceIndex >= 0 && r >= entranceIndex) r++;
		if (r == 0) world.setBlockState(new BlockPos(x + width, y + 2, z), ModBlocks.stone_keyhole_meta.getDefaultState().withProperty(BlockRedBrickKeyhole.FACING, EnumFacing.WEST), 3);
		if (r == 1) world.setBlockState(new BlockPos(x - width, y + 2, z), ModBlocks.stone_keyhole_meta.getDefaultState().withProperty(BlockRedBrickKeyhole.FACING, EnumFacing.EAST), 3);
		if (r == 2) world.setBlockState(new BlockPos(x, y + 2, z + width), ModBlocks.stone_keyhole_meta.getDefaultState().withProperty(BlockRedBrickKeyhole.FACING, EnumFacing.NORTH), 3);
		if (r == 3) world.setBlockState(new BlockPos(x, y + 2, z - width), ModBlocks.stone_keyhole_meta.getDefaultState().withProperty(BlockRedBrickKeyhole.FACING, EnumFacing.SOUTH), 3);

		for (int i = -width + 1; i <= width - 1; i++) {
			for (int j = -width + 1; j <= width - 1; j++) {
				// Floor and ceiling
				world.setBlockState(new BlockPos(x + i, y, z + j), brickUp, 3);
				world.setBlockState(new BlockPos(x + i, y + height - 1, z + j), brickDown, 3);

				for (int k = 1; k <= height - 2; k++) {
					world.setBlockToAir(new BlockPos(x + i, y + k, z + j));
				}
			}
		}

		// Torches
		int torchDist = width - 1;
		int torchOff = torchDist - 1;
		IBlockState torchWest = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.WEST);
		IBlockState torchEast = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.EAST);
		IBlockState torchNorth = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.NORTH);
		IBlockState torchSouth = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.SOUTH);
		world.setBlockState(new BlockPos(x + torchDist, y + 2, z + torchOff), torchWest, 3);
		world.setBlockState(new BlockPos(x + torchDist, y + 2, z - torchOff), torchWest, 3);
		world.setBlockState(new BlockPos(x - torchDist, y + 2, z + torchOff), torchEast, 3);
		world.setBlockState(new BlockPos(x - torchDist, y + 2, z - torchOff), torchEast, 3);
		world.setBlockState(new BlockPos(x + torchOff, y + 2, z + torchDist), torchNorth, 3);
		world.setBlockState(new BlockPos(x - torchOff, y + 2, z + torchDist), torchNorth, 3);
		world.setBlockState(new BlockPos(x + torchOff, y + 2, z - torchDist), torchSouth, 3);
		world.setBlockState(new BlockPos(x - torchOff, y + 2, z - torchDist), torchSouth, 3);

		// Cobwebs
		if (world.rand.nextInt(4) == 0) {
			for (int i = -width + 1; i <= width - 1; i++) {
				for (int j = -width + 1; j <= width - 1; j++) {
					if (world.rand.nextBoolean()) {
						world.setBlockState(new BlockPos(x + i, y + height - 2, z + j), Blocks.WEB.getDefaultState(), 3);
					}
				}
			}
		}

		// Pillars
		if (world.rand.nextInt(4) == 0) {
			for (int i = 1; i <= height - 2; i++) {
				world.setBlockState(new BlockPos(x + width - 2, y + i, z + width - 2), concreteRed, 3);
				world.setBlockState(new BlockPos(x + width - 2, y + i, z - width + 2), concreteRed, 3);
				world.setBlockState(new BlockPos(x - width + 2, y + i, z + width - 2), concreteRed, 3);
				world.setBlockState(new BlockPos(x - width + 2, y + i, z - width + 2), concreteRed, 3);
			}
		}

		// Fire
		if (world.rand.nextInt(4) == 0) {
			world.setBlockState(new BlockPos(x + width - 1, y, z + width - 1), Blocks.NETHERRACK.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y, z - width + 1), Blocks.NETHERRACK.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z + width - 1), Blocks.NETHERRACK.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z - width + 1), Blocks.NETHERRACK.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y + 1, z + width - 1), Blocks.FIRE.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y + 1, z - width + 1), Blocks.FIRE.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y + 1, z + width - 1), Blocks.FIRE.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y + 1, z - width + 1), Blocks.FIRE.getDefaultState(), 3);
		}

		// Circle
		if (world.rand.nextInt(4) == 0) {
			for (int i = -1; i <= 1; i++) {
				for (int j = -1; j <= 1; j++) {
					if (i != 0 || j != 0) {
						world.setBlockState(new BlockPos(x + i, y, z + j), concreteRed, 3);
					}
				}
			}
		}

		// Lava
		if (world.rand.nextInt(4) == 0) {
			world.setBlockState(new BlockPos(x + width - 2, y, z + width - 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 3, y, z + width - 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 2, y, z + width - 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 3, y, z + width - 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 2, y, z - width + 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 3, y, z - width + 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 2, y, z - width + 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 3, y, z - width + 1), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y, z + width - 2), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y, z + width - 3), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y, z - width + 2), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x + width - 1, y, z - width + 3), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z + width - 2), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z + width - 3), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z - width + 2), Blocks.FLOWING_LAVA.getDefaultState(), 3);
			world.setBlockState(new BlockPos(x - width + 1, y, z - width + 3), Blocks.FLOWING_LAVA.getDefaultState(), 3);
		}

		int rand = world.rand.nextInt(20);
		if (rand == 0) {
			// Donor spawned deco_loot with ncrpa (1/5) or trenchmaster (4/5) armor here.
			// Excluded because deco_loot and both armor sets do not exist in Well-Forged Edition 1.12.2.
		} else {
			spawnPedestalItem(world, new BlockPos(x, y + 1, z));
		}

		// Clear dropped items
		List<EntityItem> items = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(x + 0.5, y, z + 0.5, x + 0.5, y + height, z + 0.5).grow(size / 2D, 0, size / 2D));
		for (EntityItem item : items) {
			item.setDead();
		}
	}

	private static IBlockState brickState(EnumFaceMode mode) {
		return ModBlocks.brick_red.getDefaultState().withProperty(BlockRedBrick.FACE, mode).withProperty(BlockRedBrick.SECRET, false);
	}

	public static void spawnPedestalItem(World world, BlockPos pos) {
		if (ItemPoolsRedRoom.POOL_RED_PEDESTAL == null || ItemPoolsRedRoom.POOL_RED_PEDESTAL.length == 0) {
			return;
		}
		world.setBlockState(pos, ModBlocks.pedestal.getDefaultState(), 3);
		TileEntity te = world.getTileEntity(pos);
		if (te instanceof TileEntityPedestal) {
			TileEntityPedestal pedestal = (TileEntityPedestal) te;
			pedestal.item = ItemPoolsRedRoom.getStack(ItemPoolsRedRoom.POOL_RED_PEDESTAL, world.rand);
			pedestal.markDirty();
			IBlockState state = world.getBlockState(pos);
			world.notifyBlockUpdate(pos, state, state, 3);
		}
	}
}
