package com.hbm.items.tool;

import java.util.List;

import com.hbm.items.ModItems;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.lib.Library;
import com.hbm.saveddata.OilReservoirData;

import api.hbm.energy.IBatteryItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

public class ItemOilDetector extends Item implements IBatteryItem {

	public static final int FILTER_ALL = 0;
	public static final int FILTER_OIL = 1;
	public static final int FILTER_GAS = 2;
	public static final int FILTER_BEDROCK = 3;
	public static final long MAX_CHARGE = 60_000L;
	public static final long PING_COST_HE = 1_000L;
	public static final long CHARGE_RATE = 1000L;
	private static final String FILTER_TAG = "GpsFilter";
	private static final String CHARGE_TAG = "charge";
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
		long charge = getCharge(stack);
		tooltip.add("§6" + I18n.format("desc.energychargecur") + " " + Library.getShortNumber(charge) + "/" + Library.getShortNumber(MAX_CHARGE) + "HE§r");
		tooltip.add(I18n.format(this.getTranslationKey() + ".desc1"));
		tooltip.add(I18n.format(this.getTranslationKey() + ".desc2", Library.getShortNumber(PING_COST_HE)));
	}

	public static int getFilterMode(ItemStack stack) {
		if(stack == null || stack.isEmpty() || !stack.hasTagCompound()) return FILTER_ALL;
		int mode = stack.getTagCompound().getInteger(FILTER_TAG);
		return mode >= FILTER_ALL && mode <= FILTER_BEDROCK ? mode : FILTER_ALL;
	}

	public static int cycleFilterMode(ItemStack stack) {
		int next = (getFilterMode(stack) + 1) % 4;
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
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
		int remaining = data.getPingRemaining(player, REFRESH_COOLDOWN_TICKS);
		// Passive scanning is disabled; only finish an active ping started with right-click.
		if(remaining <= 0) return;

		if(data.tickScan(player, PING_SCAN_BUDGET_NANOS)) {
			data.sendMarkers(player, getFilterMode(stack), remaining);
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
				int remaining = data.getPingRemaining(serverPlayer, REFRESH_COOLDOWN_TICKS);
				data.sendMarkers(serverPlayer, getFilterMode(stack), remaining);
			} else {
				int remaining = data.getPingRemaining(serverPlayer, REFRESH_COOLDOWN_TICKS);
				if(remaining > 0) return ActionResult.newResult(EnumActionResult.SUCCESS, stack);

				if(getCharge(stack) < PING_COST_HE) {
					return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
				}

				if(data.tryStartRefresh(serverPlayer, REFRESH_COOLDOWN_TICKS)) {
					dischargeBattery(stack, PING_COST_HE);
					data.refresh(serverPlayer, PING_SCAN_BUDGET_NANOS);
					data.sendMarkers(serverPlayer, getFilterMode(stack), data.getPingRemaining(serverPlayer, REFRESH_COOLDOWN_TICKS));
				}
			}
		} else if(world.isRemote) {
			if(sneaking) {
				// Filter cycling always gives feedback, even during the refresh cooldown.
				com.hbm.handler.FirstPersonGunHandler.triggerGpsButtonPress();
				world.playSound(player, player.posX, player.posY, player.posZ, HBMSoundHandler.techBleep, SoundCategory.PLAYERS, 1.0F, 1.25F);
				player.swingArm(hand);
			} else {
				long now = world.getTotalWorldTime();
				boolean cooldownReady = lastClientRefreshTick < 0L || now < lastClientRefreshTick || now - lastClientRefreshTick >= REFRESH_COOLDOWN_TICKS;
				boolean hasCharge = getCharge(stack) >= PING_COST_HE;
				if(cooldownReady && hasCharge) {
					lastClientRefreshTick = now;
					com.hbm.render.GpsScreenRenderer.triggerRefresh();
					world.playSound(player, player.posX, player.posY, player.posZ, HBMSoundHandler.techBleep, SoundCategory.PLAYERS, 1.0F, 1.0F);
					player.swingArm(hand);
				}
			}
		}

		return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
	}

	@Override
	public void chargeBattery(ItemStack stack, long i) {
		if(stack != null) setCharge(stack, Math.min(MAX_CHARGE, getCharge(stack) + Math.max(0L, i)));
	}

	@Override
	public void setCharge(ItemStack stack, long i) {
		if(stack == null) return;
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
		stack.getTagCompound().setLong(CHARGE_TAG, Math.max(0L, Math.min(MAX_CHARGE, i)));
	}

	@Override
	public void dischargeBattery(ItemStack stack, long i) {
		setCharge(stack, getCharge(stack) - Math.max(0L, i));
	}

	@Override
	public long getCharge(ItemStack stack) {
		if(stack == null) return 0L;
		if(stack.hasTagCompound() && stack.getTagCompound().hasKey(CHARGE_TAG, 4)) {
			return Math.max(0L, Math.min(MAX_CHARGE, stack.getTagCompound().getLong(CHARGE_TAG)));
		}
		return MAX_CHARGE;
	}

	@Override
	public long getMaxCharge(ItemStack stack) {
		return MAX_CHARGE;
	}

	@Override
	public long getChargeRate() {
		return CHARGE_RATE;
	}

	@Override
	public long getDischargeRate() {
		return 0L;
	}

	@Override
	public String getChargeTagName() {
		return CHARGE_TAG;
	}

	@Override
	public boolean showDurabilityBar(ItemStack stack) {
		return getCharge(stack) < MAX_CHARGE;
	}

	@Override
	public double getDurabilityForDisplay(ItemStack stack) {
		return 1D - (double) getCharge(stack) / (double) MAX_CHARGE;
	}
}
