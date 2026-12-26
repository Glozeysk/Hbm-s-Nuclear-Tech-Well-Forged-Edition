package com.hbm.blocks.items;

import java.util.List;

import com.hbm.util.I18nUtil;

import net.minecraft.block.Block;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemBlockConveyorBoard extends ItemBlock {

    public ItemBlockConveyorBoard(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
        tooltip.add(I18nUtil.resolveKey("desc.conveyor_board.1"));
        super.addInformation(stack, worldIn, tooltip, flagIn);
    }
}
