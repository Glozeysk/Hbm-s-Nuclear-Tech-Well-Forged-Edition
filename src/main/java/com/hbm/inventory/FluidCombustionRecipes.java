package com.hbm.inventory;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import com.hbm.forgefluid.ModForgeFluids;

import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

public class FluidCombustionRecipes {
	
	public static HashMap<Fluid, Integer> resultingTU = new HashMap<Fluid, Integer>();
	private static final LinkedHashSet<Fluid> flamethrowerFuels = new LinkedHashSet<>();
	//for 1000 mb
	public static void registerFluidCombustionRecipes() {
		//oil and ethanol stay manual (kept as manual fluids); everything else via HbmFluid.applyAllFuels
		addBurnableFluid(ModForgeFluids.oil, 25);
		addBurnableFluid(ModForgeFluids.ethanol, 275);

		addBurnableFluid("liquidhydrogen", 5);
		addBurnableFluid("liquiddeuterium", 5);
		addBurnableFluid("liquidtritium", 5);
		addBurnableFluid("crude_oil", 25);
		addBurnableFluid("oilgc", 25);
		addBurnableFluid("fuel", 120);
		addBurnableFluid("refined_biofuel", 150);
		addBurnableFluid("pyrotheum", 1_500);
		addBurnableFluid("ethanol", 275);
		addBurnableFluid("plantoil", 50);
		addBurnableFluid("acetaldehyde", 80);
		addBurnableFluid("biodiesel", 175);

		com.hbm.forgefluid.HbmFluid.applyAllFuels();
		registerFlamethrowerFuels();
	}

	private static void registerFlamethrowerFuels() {
		flamethrowerFuels.clear();
		addFlamethrowerFuel(ModForgeFluids.reclaimed);
		addFlamethrowerFuel(ModForgeFluids.petroil);
		addFlamethrowerFuel(ModForgeFluids.petroil_hq);
		addFlamethrowerFuel(ModForgeFluids.diesel);
		addFlamethrowerFuel(ModForgeFluids.diesel_hq);
		addFlamethrowerFuel(ModForgeFluids.heatingoil);
		addFlamethrowerFuel(ModForgeFluids.naphtha);
		addFlamethrowerFuel(ModForgeFluids.naphtha_pure);
		addFlamethrowerFuel(ModForgeFluids.lightoil);
		addFlamethrowerFuel(ModForgeFluids.lightoil_pure);
		addFlamethrowerFuel(ModForgeFluids.kerosene);
		addFlamethrowerFuel(ModForgeFluids.kerosene_hq);
		addFlamethrowerFuel(ModForgeFluids.gasoline);
		addFlamethrowerFuel(ModForgeFluids.gasoline_hq);
		addFlamethrowerFuel(ModForgeFluids.biofuel);
		addFlamethrowerFuel(ModForgeFluids.ethanol);
		addFlamethrowerFuel(ModForgeFluids.napalm);
		addFlamethrowerFuel(ModForgeFluids.chlorine);
		addFlamethrowerFuel(ModForgeFluids.nitan);
		addFlamethrowerFuel(ModForgeFluids.sparkfuel);
		addFlamethrowerFuel(ModForgeFluids.balefire);
	}

	public static void addFlamethrowerFuel(Fluid fluid) {
		if(fluid != null)
			flamethrowerFuels.add(fluid);
	}

	public static boolean hasFlamethrowerFuel(Fluid fluid) {
		return fluid != null && flamethrowerFuels.contains(fluid);
	}

	public static Set<Fluid> getFlamethrowerFuels() {
		return Collections.unmodifiableSet(flamethrowerFuels);
	}

	public static int getFlameEnergy(Fluid f){
		Integer heat = resultingTU.get(f);
		if(heat != null)
			return heat;
		return 0;
	}

	public static boolean hasFuelRecipe(Fluid fluid){
		return resultingTU.containsKey(fluid);
	}

	public static void addBurnableFluid(Fluid fluid, int heatPerMiliBucket) {
		resultingTU.put(fluid, heatPerMiliBucket);
	}

	public static void addBurnableFluid(String fluid, int heatPerMiliBucket){
		if(FluidRegistry.isFluidRegistered(fluid)){
			addBurnableFluid(FluidRegistry.getFluid(fluid), heatPerMiliBucket);
		}
	}

	public static void removeBurnableFluid(Fluid fluid){
		resultingTU.remove(fluid);
	}

	public static void removeBurnableFluid(String fluid){
		if(FluidRegistry.isFluidRegistered(fluid)){
			resultingTU.remove(FluidRegistry.getFluid(fluid));
		}
	}
}