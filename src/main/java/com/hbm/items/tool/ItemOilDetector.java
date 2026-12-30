package com.hbm.items.tool;

import java.util.List;

import com.hbm.items.ModItems;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.saveddata.OilReservoirData;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

public class ItemOilDetector extends Item {

	public static final int FILTER_ALL = 0;
	public static final int FILTER_OIL = 1;
	public static final int FILTER_GAS = 2;
	public static final int FILTER_BEDROCK = 3;
	private static final String FILTER_TAG = "GpsFilter";
	private static final long PING_SCAN_BUDGET_NANOS = 4_000_000L;
	public static final int REFRESH_COOLDOWN_TICKS = 40;
	private static long lastClientRefreshTick = -1L;

	public ItemOilDetector(String s) {
		this.setTranslationKey(s);
		this.setRegistryName(s);

		ModItems.ALL_ITEMS.add(this);
	}

	@Override
	public void addInformation(ItemStack stack, World worldIn, List<String> tooltip, ITooltipFlag flagIn) {
		tooltip.add(I18n.format(this.getTranslationKey() + ".desc1"));
		tooltip.add(I18n.format(this.getTranslationKey() + ".desc2"));
	}

	public static int getFilterMode(ItemStack stack) {
		if(stack == null || stack.isEmpty() || !stack.hasTagCompound()) return FILTER_ALL;
		int mode = stack.getTagCompound().getInteger(FILTER_TAG);
		return mode >= FILTER_ALL && mode <= FILTER_BEDROCK ? mode : FILTER_ALL;
	}

	public static int cycleFilterMode(ItemStack stack) {
		int next = (getFilterMode(stack) + 1) % 4;
		if(!stack.hasTagCompound()) stack.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
		stack.getTagCompound().setInteger(FILTER_TAG, next);
		return next;
	}

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int itemSlot, boolean isSelected) {
		if(world.isRemote || !(entity instanceof EntityPlayerMP)) return;

		EntityPlayerMP player = (EntityPlayerMP) entity;
		boolean held = player.getHeldItemMainhand() == stack || player.getHeldItemOffhand() == stack;
		if(!held) return;

		OilReservoirData data = OilReservoirData.get(world);
		boolean scanned = data.tickScan(player, 1_500_000L);
		if(scanned || world.getTotalWorldTime() % 5L == 0L) {
			data.sendMarkers(player, getFilterMode(stack));
		}
	}

	@Override
	public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
		ItemStack stack = player.getHeldItem(hand);
		boolean sneaking = player.isSneaking();
		if(!world.isRemote && player instanceof EntityPlayerMP) {
			EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
			OilReservoirData data = OilReservoirData.get(world);
			if(sneaking) {
				// Filter cycling always succeeds; the scan refresh cooldown must not swallow it.
				cycleFilterMode(stack);
				data.sendMarkers(serverPlayer, getFilterMode(stack));
			} else if(data.tryStartRefresh(serverPlayer, REFRESH_COOLDOWN_TICKS)) {
				data.refresh(serverPlayer, PING_SCAN_BUDGET_NANOS);
				data.sendMarkers(serverPlayer, getFilterMode(stack));
			}
		} else if(world.isRemote) {
			if(sneaking) {
				// Filter cycling always gives feedback, even during the refresh cooldown.
				com.hbm.handler.FirstPersonGunHandler.triggerGpsButtonPress();
				world.playSound(player, player.posX, player.posY, player.posZ, HBMSoundHandler.techBleep, SoundCategory.PLAYERS, 1.0F, 1.25F);
				player.swingArm(hand);
			} else {
				long now = world.getTotalWorldTime();
				boolean refreshAccepted = lastClientRefreshTick < 0L || now < lastClientRefreshTick || now - lastClientRefreshTick >= REFRESH_COOLDOWN_TICKS;
				if(refreshAccepted) {
					lastClientRefreshTick = now;
					com.hbm.render.GpsScreenRenderer.triggerRefresh();
					world.playSound(player, player.posX, player.posY, player.posZ, HBMSoundHandler.techBleep, SoundCategory.PLAYERS, 1.0F, 1.0F);
					player.swingArm(hand);
				}
			}
		}

		return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
	}
}
