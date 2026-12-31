package com.hbm.blocks.machine;

import net.minecraftforge.fml.relauncher.SideOnly;

import net.minecraftforge.fml.relauncher.Side;

import net.minecraft.client.util.ITooltipFlag;

import net.minecraft.client.resources.I18n;

import java.util.List;

import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.dummy.DummyBlockBase;
import com.hbm.handler.MultiblockHandler;
import com.hbm.handler.MultiblockPlacement;
import com.hbm.interfaces.IMultiBlock;
import com.hbm.lib.InventoryHelper;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.dummy.TileEntityDummy;
import com.hbm.tileentity.machine.oil.TileEntityMachinePumpjack;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class MachinePumpjack extends BlockContainer implements IMultiBlock {

	public static final PropertyDirection FACING = BlockHorizontal.FACING;

	public MachinePumpjack(Material materialIn, String s) {
		super(materialIn);
		this.setTranslationKey(s);
		this.setRegistryName(s);

		ModBlocks.ALL_BLOCKS.add(this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
		tooltip.add(I18n.format("trait.wellextraction.oil", 100));
		tooltip.add(I18n.format("trait.wellextraction.petrogas", 100));
		super.addInformation(stack, worldIn, tooltip, flagIn);
	}

	@Override
	public TileEntity createNewTileEntity(World worldIn, int meta) {
		return new TileEntityMachinePumpjack();
	}

	@Override
	public Item getItemDropped(IBlockState state, Random rand, int fortune) {
		return Item.getItemFromBlock(ModBlocks.machine_pumpjack);
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
		return new ItemStack(ModBlocks.machine_pumpjack);
	}

	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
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
	public boolean shouldSideBeRendered(IBlockState blockState, IBlockAccess blockAccess, BlockPos pos, EnumFacing side) {
		return false;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
		if(world.isRemote) {
			return true;
		} else if(!player.isSneaking()) {
			TileEntity te = world.getTileEntity(pos);
			if(te instanceof TileEntityMachinePumpjack) {
				player.openGui(MainRegistry.instance, ModBlocks.guiID_machine_pumpjack, world, pos.getX(), pos.getY(), pos.getZ());

			}
			return true;
		} else {
			return false;
		}
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		InventoryHelper.dropInventoryItems(worldIn, pos, worldIn.getTileEntity(pos));
		super.breakBlock(worldIn, pos, state);
	}

	@Override
	public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		int i = MathHelper.floor(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		EnumFacing e = placer.getHorizontalFacing().getOpposite();
		world.setBlockState(pos, state.withProperty(FACING, e));

		if(i == 0) {
			if(MultiblockHandler.checkSpace(world, pos, MultiblockHandler.pumpjackDimensionEast)) {
				MultiblockHandler.fillUp(world, pos, MultiblockHandler.pumpjackDimensionEast, ModBlocks.dummy_block_pumpjack);

				//
				DummyBlockBase.safeBreak = true;
				world.setBlockState(pos.add(-2, 0, 1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te = world.getTileEntity(pos.add(-2, 0, 1));
				if(te instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-2, 0, -1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te2 = world.getTileEntity(pos.add(-2, 0, -1));
				if(te2 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te2;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-4, 0, 1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te3 = world.getTileEntity(pos.add(-4, 0, 1));
				if(te3 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te3;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-4, 0, -1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te4 = world.getTileEntity(pos.add(-4, 0, -1));
				if(te4 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te4;
					dummy.setTarget(pos);
				}
				DummyBlockBase.safeBreak = false;

			} else
				world.destroyBlock(pos, true);
		}
		if(i == 1) {
			if(MultiblockHandler.checkSpace(world, pos, MultiblockHandler.pumpjackDimensionSouth)) {
				MultiblockHandler.fillUp(world, pos, MultiblockHandler.pumpjackDimensionSouth, ModBlocks.dummy_block_pumpjack);

				DummyBlockBase.safeBreak = true;
				world.setBlockState(pos.add(1, 0, -2), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te = world.getTileEntity(pos.add(1, 0, -2));
				if(te instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-1, 0, -2), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te2 = world.getTileEntity(pos.add(-1, 0, -2));
				if(te2 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te2;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(1, 0, -4), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te3 = world.getTileEntity(pos.add(1, 0, -4));
				if(te3 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te3;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-1, 0, -4), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te4 = world.getTileEntity(pos.add(-1, 0, -4));
				if(te4 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te4;
					dummy.setTarget(pos);
				}
				DummyBlockBase.safeBreak = false;
				//

			} else
				world.destroyBlock(pos, true);
		}
		if(i == 2) {
			if(MultiblockHandler.checkSpace(world, pos, MultiblockHandler.pumpjackDimensionWest)) {
				MultiblockHandler.fillUp(world, pos, MultiblockHandler.pumpjackDimensionWest, ModBlocks.dummy_block_pumpjack);

				//
				DummyBlockBase.safeBreak = true;
				world.setBlockState(pos.add(2, 0, 1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te = world.getTileEntity(pos.add(2, 0, 1));
				if(te instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(2, 0, -1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te2 = world.getTileEntity(pos.add(2, 0, -1));
				if(te2 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te2;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(4, 0, 1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te3 = world.getTileEntity(pos.add(4, 0, 1));
				if(te3 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te3;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(4, 0, -1), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te4 = world.getTileEntity(pos.add(4, 0, -1));
				if(te4 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te4;
					dummy.setTarget(pos);
				}
				DummyBlockBase.safeBreak = false;
				//

			} else
				world.destroyBlock(pos, true);
		}
		if(i == 3) {
			if(MultiblockHandler.checkSpace(world, pos, MultiblockHandler.pumpjackDimensionNorth)) {
				MultiblockHandler.fillUp(world, pos, MultiblockHandler.pumpjackDimensionNorth, ModBlocks.dummy_block_pumpjack);

				DummyBlockBase.safeBreak = true;
				world.setBlockState(pos.add(1, 0, 2), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te = world.getTileEntity(pos.add(1, 0, 2));
				if(te instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-1, 0, 2), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te2 = world.getTileEntity(pos.add(-1, 0, 2));
				if(te2 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te2;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(1, 0, 4), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te3 = world.getTileEntity(pos.add(1, 0, 4));
				if(te3 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te3;
					dummy.setTarget(pos);
				}
				world.setBlockState(pos.add(-1, 0, 4), ModBlocks.dummy_port_pumpjack.getDefaultState());
				TileEntity te4 = world.getTileEntity(pos.add(-1, 0, 4));
				if(te4 instanceof TileEntityDummy) {
					TileEntityDummy dummy = (TileEntityDummy) te4;
					dummy.setTarget(pos);
				}
				DummyBlockBase.safeBreak = false;
				//

			} else
				world.destroyBlock(pos, true);
		}
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[] { FACING });
	}

	@Override
	public MultiblockPlacement getPlacementPreview(World world, BlockPos pos, EntityPlayer player) {
		int i = MathHelper.floor(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		EnumFacing facing = player.getHorizontalFacing().getOpposite();
		int[] dimensions;

		if(i == 0) {
			dimensions = MultiblockHandler.pumpjackDimensionEast;
		} else if(i == 1) {
			dimensions = MultiblockHandler.pumpjackDimensionSouth;
		} else if(i == 2) {
			dimensions = MultiblockHandler.pumpjackDimensionWest;
		} else {
			dimensions = MultiblockHandler.pumpjackDimensionNorth;
		}

		return MultiblockPlacement.create(this, world, pos, facing, facing.getIndex(), dimensions);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return ((EnumFacing) state.getValue(FACING)).getIndex();
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		EnumFacing enumfacing = EnumFacing.byIndex(meta);

		if(enumfacing.getAxis() == EnumFacing.Axis.Y) {
			enumfacing = EnumFacing.NORTH;
		}

		return this.getDefaultState().withProperty(FACING, enumfacing);
	}

}
