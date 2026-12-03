package com.hbm.creativetabs;

import com.hbm.blocks.ModBlocks;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class LogisticsTab extends CreativeTabs {

	public LogisticsTab(int index, String label) {
		super(index, label);
	}

	@Override
	public ItemStack createIcon() {
		if(ModBlocks.conveyor != null)
			return new ItemStack(Item.getItemFromBlock(ModBlocks.conveyor));
		return new ItemStack(Items.IRON_PICKAXE);
	}

}
