package com.hbm.inventory.container;

import com.hbm.tileentity.network.TileEntityCraneRouter;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

public class ContainerCraneRouter extends Container {
    private final TileEntityCraneRouter router;

    public ContainerCraneRouter(InventoryPlayer invPlayer, TileEntityCraneRouter router) {
        this.router = router;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return router.isUseableByPlayer(player);
    }
}
