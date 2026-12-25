package com.hbm.blocks.generic;

import com.hbm.blocks.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlockPedestal extends BlockContainer {

	public static final PropertyBool SHAFT = PropertyBool.create("shaft");

	public BlockPedestal(String s) {
		super(Material.ROCK);
		this.setTranslationKey(s);
		this.setRegistryName(s);
		this.setSoundType(SoundType.STONE);
		this.setHardness(2.0F);
		this.setResistance(10.0F);
		this.setCreativeTab(null);
		this.setDefaultState(this.blockState.getBaseState().withProperty(SHAFT, false));

		ModBlocks.ALL_BLOCKS.add(this);
	}

	@Override
	public TileEntity createNewTileEntity(World worldIn, int meta) {
		return new TileEntityPedestal();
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
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
		if (player.isSneaking()) {
			return false;
		}

		TileEntity te = world.getTileEntity(pos);
		if (!(te instanceof TileEntityPedestal)) {
			return false;
		}

		TileEntityPedestal pedestal = (TileEntityPedestal) te;
		ItemStack held = player.getHeldItem(hand);

		if (pedestal.item.isEmpty() && !held.isEmpty()) {
			if (world.isRemote) {
				return true;
			}
			pedestal.item = held.copy();
			player.setHeldItem(hand, ItemStack.EMPTY);
			pedestal.markDirty();
			world.notifyBlockUpdate(pos, state, state, 3);
			return true;
		} else if (!pedestal.item.isEmpty() && held.isEmpty()) {
			if (world.isRemote) {
				return true;
			}
			ItemStack taken = pedestal.item.copy();
			pedestal.item = ItemStack.EMPTY;
			pedestal.markDirty();
			player.setHeldItem(hand, taken);
			if (state.getValue(SHAFT)) {
				world.destroyBlock(pos, false);
			} else {
				world.notifyBlockUpdate(pos, state, state, 3);
			}
			return true;
		}

		return false;
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote) {
			TileEntity te = world.getTileEntity(pos);
			if (te instanceof TileEntityPedestal) {
				TileEntityPedestal pedestal = (TileEntityPedestal) te;
				if (!pedestal.item.isEmpty()) {
					EntityItem item = new EntityItem(world, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, pedestal.item.copy());
					pedestal.item = ItemStack.EMPTY;
					world.spawnEntity(item);
				}
			}
		}

		super.breakBlock(world, pos, state);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(SHAFT, (meta & 1) != 0);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(SHAFT) ? 1 : 0;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { SHAFT });
	}

	public static class TileEntityPedestal extends TileEntity {

		public ItemStack item = ItemStack.EMPTY;

		@Override
		public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
			return oldState.getBlock() != newState.getBlock();
		}

		@Override
		public SPacketUpdateTileEntity getUpdatePacket() {
			return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag());
		}

		@Override
		public NBTTagCompound getUpdateTag() {
			return this.writeToNBT(new NBTTagCompound());
		}

		@Override
		public void handleUpdateTag(NBTTagCompound tag) {
			this.readFromNBT(tag);
		}

		@Override
		public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
			this.readFromNBT(pkt.getNbtCompound());
		}

		@Override
		public void readFromNBT(NBTTagCompound nbt) {
			super.readFromNBT(nbt);
			if (nbt.hasKey("item", 10)) {
				this.item = new ItemStack(nbt.getCompoundTag("item"));
			} else {
				this.item = ItemStack.EMPTY;
			}
		}

		@Override
		public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
			super.writeToNBT(nbt);
			if (!this.item.isEmpty()) {
				nbt.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
			}
			return nbt;
		}
	}
}
