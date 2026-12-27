package com.hbm.blocks.generic;

import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockPedestal.TileEntityPedestal;
import com.hbm.itempool.ItemPoolsRedRoom;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlockRedBrick extends Block {

	public static final PropertyEnum<EnumFaceMode> FACE = PropertyEnum.create("face", EnumFaceMode.class);
	public static final PropertyBool SECRET = PropertyBool.create("secret");

	public BlockRedBrick(Material material, String s) {
		super(material);
		this.setTranslationKey(s);
		this.setRegistryName(s);
		this.setSoundType(SoundType.STONE);
		this.setResistance(10000.0F);
		this.setCreativeTab(null);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, EnumFaceMode.NONE).withProperty(SECRET, false));

		ModBlocks.ALL_BLOCKS.add(this);
	}

	@Override
	public Item getItemDropped(IBlockState state, Random rand, int fortune) {
		return Items.AIR;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return this.getDefaultState()
				.withProperty(FACE, EnumFaceMode.fromFacing(EnumFacing.getDirectionFromEntityLiving(pos, placer)))
				.withProperty(SECRET, false);
	}

	public static void buildShaft(World world, BlockPos origin, EnumFacing dir) {
		int vOff = 12;
		int x = origin.getX() + dir.getXOffset() * 4;
		int y = origin.getY() - vOff;
		int z = origin.getZ() + dir.getZOffset() * 4;

		int size = 9;
		int height = 15;
		int width = size / 2;

		IBlockState brickNone = ModBlocks.brick_red.getDefaultState().withProperty(FACE, EnumFaceMode.NONE).withProperty(SECRET, false);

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
				if (dir != EnumFacing.WEST || i < height - 5) world.setBlockState(new BlockPos(x + width, y + i, z + j), brickNone, 3);
				if (dir != EnumFacing.EAST || i < height - 5) world.setBlockState(new BlockPos(x - width, y + i, z + j), brickNone, 3);
				if (dir != EnumFacing.NORTH || i < height - 5) world.setBlockState(new BlockPos(x + j, y + i, z + width), brickNone, 3);
				if (dir != EnumFacing.SOUTH || i < height - 5) world.setBlockState(new BlockPos(x + j, y + i, z - width), brickNone, 3);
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

		world.destroyBlock(new BlockPos(x - dir.getXOffset() * 4, y + vOff - 1, z - dir.getZOffset() * 4), false);
		world.destroyBlock(new BlockPos(x - dir.getXOffset() * 4, y + vOff, z - dir.getZOffset() * 4), false);

		if (ItemPoolsRedRoom.TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL != null && ItemPoolsRedRoom.TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL.length > 0) {
			BlockPos pedPos = new BlockPos(x, y + 1, z);
			world.setBlockState(pedPos, ModBlocks.pedestal.getDefaultState().withProperty(BlockPedestal.SHAFT, true), 3);
			TileEntity te = world.getTileEntity(pedPos);
			if (te instanceof TileEntityPedestal) {
				TileEntityPedestal pedestal = (TileEntityPedestal) te;
				pedestal.item = ItemPoolsRedRoom.getStack(ItemPoolsRedRoom.TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL, world.rand);
				pedestal.markDirty();
				IBlockState state = world.getBlockState(pedPos);
				world.notifyBlockUpdate(pedPos, state, state, 3);
			}
		}
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		EnumFaceMode face = EnumFaceMode.byIndex(meta & 7);
		boolean secret = (meta & 8) != 0;
		return this.getDefaultState().withProperty(FACE, face).withProperty(SECRET, secret);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACE).getIndex() | (state.getValue(SECRET) ? 8 : 0);
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { FACE, SECRET });
	}

	public enum EnumFaceMode implements IStringSerializable {
		DOWN(0, "down"),
		UP(1, "up"),
		NORTH(2, "north"),
		SOUTH(3, "south"),
		WEST(4, "west"),
		EAST(5, "east"),
		NONE(6, "none");

		private static final EnumFaceMode[] LOOKUP = new EnumFaceMode[values().length];
		private final int index;
		private final String name;

		EnumFaceMode(int index, String name) {
			this.index = index;
			this.name = name;
		}

		public int getIndex() {
			return this.index;
		}

		@Override
		public String getName() {
			return this.name;
		}

		public static EnumFaceMode byIndex(int index) {
			if (index < 0 || index >= LOOKUP.length) {
				return NONE;
			}
			return LOOKUP[index];
		}

		public static EnumFaceMode fromFacing(EnumFacing facing) {
			return byIndex(facing.getIndex());
		}

		static {
			for (EnumFaceMode mode : values()) {
				LOOKUP[mode.index] = mode;
			}
		}
	}
}
