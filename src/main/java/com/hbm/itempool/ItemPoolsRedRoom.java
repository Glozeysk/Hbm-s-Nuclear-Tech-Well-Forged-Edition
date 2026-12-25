package com.hbm.itempool;

import java.util.Arrays;
import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.handler.WeightedRandomChestContentFrom1710;
import com.hbm.items.ModItems;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandom;

public class ItemPoolsRedRoom {

	/**
	 * Original donor weights preserved. Items absent in Well-Forged Edition 1.12.2 are excluded:
	 * - ballistic_gauntlet (10)
	 * - card_aos (5), card_qos (5), gem_alexandrite (5), crackpipe (5), flask_infusion (5)
	 * - gun_hangman (1), gun_mas36 (1)
	 * - item_secret (FOLLY: 1)
	 * - weapon_mod_special (NICKEL: 1, DOUBLOONS: 1)
	 */
	public static final WeightedRandomChestContentFrom1710[] POOL_RED_PEDESTAL = new WeightedRandomChestContentFrom1710[] {
			new WeightedRandomChestContentFrom1710(ModItems.armor_polish, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.bandaid, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.serum, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.quartz_plutonium, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.morning_glory, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.spider_milk, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.ink, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.heart_container, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.black_diamond, 0, 1, 1, 10),
			new WeightedRandomChestContentFrom1710(ModItems.scrumpy, 0, 1, 1, 10),

			new WeightedRandomChestContentFrom1710(ModItems.wild_p, 0, 1, 1, 5),
			new WeightedRandomChestContentFrom1710(ModItems.starmetal_sword, 0, 1, 1, 5),
			new WeightedRandomChestContentFrom1710(Item.getItemFromBlock(ModBlocks.boxcar), 0, 1, 1, 5),
			new WeightedRandomChestContentFrom1710(ModItems.book_of_, 0, 1, 1, 5)
	};

	/**
	 * Original donor pool only contained clay_tablet (10), which is absent in target.
	 */
	public static final WeightedRandomChestContentFrom1710[] POOL_BLACK_SLAB = new WeightedRandomChestContentFrom1710[0];

	/**
	 * Original donor pool only contained item_secret (SELENIUM_STEEL, CONTROLLER, CANISTER) and blueprint_folder (meta 2),
	 * all of which are absent in target.
	 */
	public static final WeightedRandomChestContentFrom1710[] POOL_BLACK_PART = new WeightedRandomChestContentFrom1710[0];

	/**
	 * Original donor pool only contained item_secret (ABERRATOR, FOLLY) and blueprint_folder (meta 2),
	 * all of which are absent in target.
	 */
	public static final WeightedRandomChestContentFrom1710[] TEMPORARY_GLUNCH_BEYOND_BLACK_ROOM_ITEM_POOL = new WeightedRandomChestContentFrom1710[0];

	public static ItemStack getStack(WeightedRandomChestContentFrom1710[] pool, Random rand) {
		if (pool == null || pool.length == 0) {
			return ItemStack.EMPTY;
		}
		WeightedRandomChestContentFrom1710 weighted = WeightedRandom.getRandomItem(rand, Arrays.asList(pool));
		if (weighted == null || weighted.theItemId == null || weighted.theItemId.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = weighted.theItemId.copy();
		int range = weighted.theMaximumChanceToGenerateItem - weighted.theMinimumChanceToGenerateItem + 1;
		stack.setCount(weighted.theMinimumChanceToGenerateItem + (range > 1 ? rand.nextInt(range) : 0));
		return stack;
	}
}
