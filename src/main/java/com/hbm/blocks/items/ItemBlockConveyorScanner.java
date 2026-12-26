package com.hbm.blocks.items;

import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorChute;
import com.hbm.blocks.network.conveyor.block.BlockConveyorScanner;
import com.hbm.util.I18nUtil;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

public class ItemBlockConveyorScanner extends ItemBlock {

    public ItemBlockConveyorScanner(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        tooltip.add(I18nUtil.resolveKey("desc.conveyor_scanner.1"));
        super.addInformation(stack, worldIn, tooltip, flagIn);
    }

    private static boolean isHorizontalConveyor(IBlockState state) {
        Block block = state.getBlock();
        return block instanceof BlockConveyor && !(block instanceof BlockConveyorChute);
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side, EntityPlayer player, ItemStack stack) {
        IBlockState clicked = world.getBlockState(pos);
        if(isHorizontalConveyor(clicked)) {
            BlockPos scannerPos = pos.up();
            return world.getBlockState(scannerPos).getBlock().isReplaceable(world, scannerPos)
                    && ModBlocks.conveyor_scanner.canPlaceBlockAt(world, scannerPos);
        }
        return super.canPlaceBlockOnSide(world, pos, side, player, stack);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
            EnumFacing facing, float hitX, float hitY, float hitZ) {
        IBlockState clicked = world.getBlockState(pos);
        if(!isHorizontalConveyor(clicked)) return EnumActionResult.PASS;

        BlockPos scannerPos = pos.up();
        if(!world.getBlockState(scannerPos).getBlock().isReplaceable(world, scannerPos)) return EnumActionResult.FAIL;
        if(!ModBlocks.conveyor_scanner.canPlaceBlockAt(world, scannerPos)) return EnumActionResult.FAIL;

        BlockConveyor conveyor = (BlockConveyor) clicked.getBlock();
        Vec3d hit = new Vec3d(pos.getX() + hitX, pos.getY() + hitY, pos.getZ() + hitZ);
        int slot = BlockConveyorScanner.getSlotForHit(world, conveyor, pos, hit);

        if(world.isRemote) return EnumActionResult.SUCCESS;

        IBlockState state = ModBlocks.conveyor_scanner.getDefaultState()
                .withProperty(BlockConveyorScanner.FACING, clicked.getValue(BlockConveyor.FACING))
                .withProperty(BlockConveyorScanner.POSITION, slot);
        if(!world.setBlockState(scannerPos, state, 3)) return EnumActionResult.FAIL;
        world.notifyBlockUpdate(scannerPos, state, state, 3);

        ItemStack stack = player.getHeldItem(hand);
        if(!player.capabilities.isCreativeMode) stack.shrink(1);
        player.sendStatusMessage(new TextComponentString("Scan position: " + (slot + 1) + "/4"), true);
        return EnumActionResult.SUCCESS;
    }
}
