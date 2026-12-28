package com.hbm.inventory.gui;

import net.minecraft.item.ItemStack;

public interface IGuiGhostItems {

	ItemStack getGhostItemUnderMouse(int mouseX, int mouseY);
}
