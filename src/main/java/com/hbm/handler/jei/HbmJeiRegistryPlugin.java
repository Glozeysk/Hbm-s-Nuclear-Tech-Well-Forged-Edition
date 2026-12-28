package com.hbm.handler.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.google.common.collect.Lists;
import com.hbm.blocks.ModBlocks;
import com.hbm.handler.jei.JeiRecipes.AssemblerRecipeWrapper;
import com.hbm.inventory.AssemblerRecipes;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.machine.ItemFluidIcon;

import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocus.Mode;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeRegistryPlugin;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

public class HbmJeiRegistryPlugin implements IRecipeRegistryPlugin {

	// Drillgon200: This is needed because assembler recipes can change during
	// run time.
	@Override
	public <V> List<String> getRecipeCategoryUids(IFocus<V> focus) {
		if(focus == null || !(focus.getValue() instanceof ItemStack)) {
			return Collections.emptyList();
		}
		ItemStack stack = ((ItemStack) focus.getValue()).copy();
		if(stack.isEmpty()) {
			return Collections.emptyList();
		}
		stack.setCount(1);
		if(focus.getMode() == Mode.INPUT) {
			if(isAssemblerBlock(stack)) {
				return Lists.newArrayList(JEIConfig.ASSEMBLY);
			}
			for(Map.Entry<ComparableStack, AStack[]> recipe : AssemblerRecipes.recipes.entrySet()) {
				if(matchesInput(stack, recipe.getKey(), recipe.getValue())) {
					return Lists.newArrayList(JEIConfig.ASSEMBLY);
				}
			}
		} else if(focus.getMode() == Mode.OUTPUT) {
			if(ItemFluidIcon.getFluid(stack) != null) {
				return Collections.emptyList();
			}
			for(Map.Entry<ComparableStack, AStack[]> recipe : AssemblerRecipes.recipes.entrySet()) {
				if(matchesOutput(stack, recipe.getKey())) {
					return Lists.newArrayList(JEIConfig.ASSEMBLY);
				}
			}
		}
		return Collections.emptyList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T extends IRecipeWrapper, V> List<T> getRecipeWrappers(IRecipeCategory<T> recipeCategory, IFocus<V> focus) {
		if(!(focus.getValue() instanceof ItemStack) || !JEIConfig.ASSEMBLY.equals(recipeCategory.getUid())) {
			return Collections.emptyList();
		}
		ItemStack stack = ((ItemStack) focus.getValue()).copy();
		if(stack.isEmpty()) {
			return Collections.emptyList();
		}
		stack.setCount(1);
		if(focus.getMode() == Mode.INPUT) {
			if(isAssemblerBlock(stack)) {
				return getRecipeWrappers(recipeCategory);
			}
			List<AssemblerRecipeWrapper> list = new ArrayList<AssemblerRecipeWrapper>();
			for(Map.Entry<ComparableStack, AStack[]> recipe : AssemblerRecipes.recipes.entrySet()) {
				if(matchesInput(stack, recipe.getKey(), recipe.getValue())) {
					list.add(wrap(recipe));
				}
			}
			return (List<T>) list;
		} else if(focus.getMode() == Mode.OUTPUT) {
			if(ItemFluidIcon.getFluid(stack) != null) {
				return Collections.emptyList();
			}
			List<AssemblerRecipeWrapper> list = new ArrayList<AssemblerRecipeWrapper>();
			for(Map.Entry<ComparableStack, AStack[]> recipe : AssemblerRecipes.recipes.entrySet()) {
				if(matchesOutput(stack, recipe.getKey())) {
					list.add(wrap(recipe));
				}
			}
			return (List<T>) list;
		}
		return Collections.emptyList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T extends IRecipeWrapper> List<T> getRecipeWrappers(IRecipeCategory<T> recipeCategory) {
		if(recipeCategory.getUid().equals(JEIConfig.ASSEMBLY)) {
			List<AssemblerRecipeWrapper> list = new ArrayList<AssemblerRecipeWrapper>();
			for(Map.Entry<ComparableStack, AStack[]> recipe : AssemblerRecipes.recipes.entrySet()) {
				list.add(wrap(recipe));
			}
			return (List<T>) list;
		} else {
			return Collections.emptyList();
		}
	}

	private static boolean isAssemblerBlock(ItemStack stack) {
		return stack.getItem() == Item.getItemFromBlock(ModBlocks.machine_assembler) || stack.getItem() == Item.getItemFromBlock(ModBlocks.machine_assembly);
	}

	private static AssemblerRecipeWrapper wrap(Map.Entry<ComparableStack, AStack[]> recipe) {
		return new AssemblerRecipeWrapper(recipe.getKey().toStack(), recipe.getValue(), AssemblerRecipes.time.get(recipe.getKey()), AssemblerRecipes.fluidInputs.get(recipe.getKey()));
	}

	private static boolean matchesInput(ItemStack stack, ComparableStack key, AStack[] inputs) {
		Fluid fluid = ItemFluidIcon.getFluid(stack);
		if(fluid != null) {
			FluidStack[] fluids = AssemblerRecipes.fluidInputs.get(key);
			if(fluids != null) {
				for(FluidStack fs : fluids) {
					if(fs != null && fs.getFluid() == fluid) {
						return true;
					}
				}
			}
		}
		for(AStack input : inputs) {
			if(input != null && input.copy().singulize().isApplicable(stack)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesOutput(ItemStack stack, ComparableStack key) {
		return new ComparableStack(key.toStack()).matchesRecipe(stack, true);
	}
}
