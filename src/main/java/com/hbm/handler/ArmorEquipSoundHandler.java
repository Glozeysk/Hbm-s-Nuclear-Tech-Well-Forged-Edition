package com.hbm.handler;

import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.gear.ArmorFSB;
import com.hbm.lib.HBMSoundHandler;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Plays a heavy metal equip sound for powered/hard-landing armor sets.
 * The sound event contains three samples; Minecraft picks one of them at
 * random every time the armor is equipped.
 */
public class ArmorEquipSoundHandler {

	@SubscribeEvent
	public void onEquipmentChange(LivingEquipmentChangeEvent event) {
		EntityLivingBase entity = (EntityLivingBase) event.getEntity();
		if(entity == null || entity.world.isRemote || !(entity instanceof EntityPlayer)) {
			return;
		}
		if(event.getSlot().getSlotType() != EntityEquipmentSlot.Type.ARMOR) {
			return;
		}

		ItemStack from = event.getFrom();
		ItemStack to = event.getTo();
		if(to.isEmpty() || from.getItem() == to.getItem() || !(to.getItem() instanceof ArmorFSB)) {
			return;
		}

		ArmorFSB armor = (ArmorFSB) to.getItem();
		if(!armor.isHardLanding() && !(armor instanceof ArmorFSBPowered)) {
			return;
		}

		EntityPlayer player = (EntityPlayer) entity;
		player.world.playSound(null, player.posX, player.posY, player.posZ,
				HBMSoundHandler.armorEquipHeavy, SoundCategory.PLAYERS, 0.8F, 1.0F);
	}
}
