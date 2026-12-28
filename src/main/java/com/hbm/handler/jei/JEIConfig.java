package com.hbm.handler.jei;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.forgefluid.FFUtils;
import com.hbm.inventory.AssemblerRecipes;
import com.hbm.inventory.CentrifugeRecipes;
import com.hbm.inventory.CrystallizerRecipes;
import com.hbm.inventory.ShredderRecipes;
import com.hbm.inventory.RBMKOutgasserRecipes;
import com.hbm.inventory.DFCRecipes;
import com.hbm.inventory.CrackRecipes;
import com.hbm.inventory.gui.*;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.items.weapon.ItemCustomMissile;
import com.hbm.items.machine.ItemFELCrystal.EnumWavelengths;
import com.hbm.main.MainRegistry;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.ISubtypeRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IAdvancedGuiHandler;
import mezz.jei.api.ingredients.IIngredientBlacklist;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

@JEIPlugin
public class JEIConfig implements IModPlugin {

	public static final String ASSEMBLY = "hbm.assembly";
	public static final String CHEMPLANT = "hbm.chemplant";
	public static final String MIXER = "hbm.mixer";
	public static final String CYCLOTRON = "hbm.cyclotron";
	public static final String PRESS = "hbm.press";
	public static final String ALLOY = "hbm.alloy";
	public static final String BOILER = "hbm.boiler";
	public static final String CENTRIFUGE = "hbm.centrifuge";
	public static final String CMB = "hbm.cmb_furnace";
	public static final String GAS_CENT = "hbm.gas_centrifuge";
	public static final String REACTOR = "hbm.reactor";
	public static final String REFINERY = "hbm.refinery";
	public static final String CRACKING = "hbm.cracking";
	public static final String HYDROTREATING = "hbm.hydrotreating";
	public static final String CATALYTIC_REFORMING = "hbm.catalytic_reforming";
	public static final String PYROLYSIS = "hbm.pyrolysis";
	public static final String ELECTROLYSIS_FLUID = "hbm.electrolysis_fluid";
	public static final String ELECTROLYSIS_METAL = "hbm.electrolysis_metal";
	public static final String GAS_FLARE = "hbm.gas_flare";
	public static final String ARC_WELDER = "hbm.arc_welder";
	public static final String SOLDERING_STATION = "hbm.soldering_station";
	public static final String SOLIDIFICATION = "hbm.solidification";
	public static final String LIQUEFACTION = "hbm.liquefaction";
	public static final String COMPRESSOR = "hbm.compressor";
	public static final String FRACTIONING = "hbm.fracturing";
	public static final String SHREDDER = "hbm.shredder";
	public static final String FLUIDS = "hbm.fluids";
	public static final String CRYSTALLIZER = "hbm.crystallizer";
	public static final String BOOK = "hbm.book_of";
	public static final String FUSION_BYPRODUCT = "hbm.fusionbyproduct";
	public static final String HADRON = "hbm.hadron";
	public static final String SILEX = "hbm.silex";
	public static final String SILEX_RADIO = "hbm.silexradio";
	public static final String SILEX_MICRO = "hbm.silexmicro";
	public static final String SILEX_IR = "hbm.silexir";
	public static final String SILEX_VISIBLE = "hbm.silexvisible";
	public static final String SILEX_UV = "hbm.silexuv";
	public static final String SILEX_XRAY = "hbm.silexray";
	public static final String SILEX_GAMMA = "hbm.silexgamma";
	public static final String SILEX_DIGAMMA = "hbm.silexdigamma";
	public static final String WASTEDRUM = "hbm.waste_drum";
	public static final String STORAGEDRUM = "hbm.storage_drum";
	public static final String SMITHING = "hbm.smithing";
	public static final String ANVIL = "hbm.anvil";
	public static final String RBMKOUTGASSER = "hbm.rbmk_outgasser";
	public static final String RBMKFUEL = "hbm.rbmkfueluncrafting";
	public static final String SAFE_REACTOR = "hbm.safe_reactor";
	public static final String DFC = "hbm.dfc";
	public static final String TRANSMUTATION = "hbm.transmutation";

	private IIngredientRegistry ingredientRegistry;

	@Override
	public void register(IModRegistry registry) {
		if(!GeneralConfig.jei)
			return;

		this.ingredientRegistry = registry.getIngredientRegistry();

		registry.addRecipeRegistryPlugin(new HbmJeiRegistryPlugin());

		registry.addAdvancedGuiHandlers(new IAdvancedGuiHandler<GuiInfoContainer>() {
			@Override
			public Class<GuiInfoContainer> getGuiContainerClass() {
				return GuiInfoContainer.class;
			}

			@Override
			public Object getIngredientUnderMouse(GuiInfoContainer guiContainer, int mouseX, int mouseY) {
				if(guiContainer instanceof IGuiGhostItems) {
					ItemStack stack = ((IGuiGhostItems) guiContainer).getGhostItemUnderMouse(mouseX, mouseY);
					if(stack != null && !stack.isEmpty()) {
						return stack.copy();
					}
				}
				return null;
			}
		});

		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_autocrafter), VanillaRecipeCategoryUid.CRAFTING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_assembler), ASSEMBLY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_assembly), ASSEMBLY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_chemplant), CHEMPLANT);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_chemical), CHEMPLANT);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_mixer), MIXER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_cyclotron), CYCLOTRON);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_schrabidium_transmutator), TRANSMUTATION);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_press), PRESS);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_epress), PRESS);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_difurnace_off), ALLOY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_difurnace_rtg_off), ALLOY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_difurnace_big), ALLOY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_boiler_off), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_boiler_electric_off), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_boiler_rtg_off), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_solar_boiler), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.heat_boiler), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.rbmk_heater), BOILER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_centrifuge), CENTRIFUGE);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_combine_factory), CMB);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_gascent), GAS_CENT);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_reactor), REACTOR);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_waste_drum), WASTEDRUM);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_waste_drum_t2), WASTEDRUM);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_storage_drum), STORAGEDRUM);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_refinery), REFINERY);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_catalytic_cracker), CRACKING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_hydrotreater), HYDROTREATING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_catalytic_reformer), CATALYTIC_REFORMING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_pyrooven), PYROLYSIS);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_electrolyser), ELECTROLYSIS_FLUID);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_electrolyser), ELECTROLYSIS_METAL);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_flare), GAS_FLARE);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_arc_welder), ARC_WELDER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_soldering_station), SOLDERING_STATION);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_solidifier), SOLIDIFICATION);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_liquefactor), LIQUEFACTION);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_compressor_compact), COMPRESSOR);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_fraction_tower), FRACTIONING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_shredder), SHREDDER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_shreddermk2), SHREDDER);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_fluidtank), FLUIDS);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_crystallizer), CRYSTALLIZER);
		registry.addRecipeCatalyst(new ItemStack(ModItems.book_of_), BOOK);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.iter), FUSION_BYPRODUCT);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.hadron_core), HADRON);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.machine_silex), SILEX);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_nano), SILEX_RADIO);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_pentacene), SILEX_MICRO);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_co2), SILEX_IR);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_bismuth), SILEX_VISIBLE);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_cmb), SILEX_UV);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_dem), SILEX_XRAY);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_bale), SILEX_GAMMA);
		registry.addRecipeCatalyst(new ItemStack(ModItems.laser_crystal_digamma), SILEX_DIGAMMA);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.anvil_iron), SMITHING);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.anvil_steel), ANVIL);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.rbmk_outgasser), RBMKOUTGASSER);
		registry.addRecipeCatalyst(new ItemStack(Blocks.CRAFTING_TABLE), RBMKFUEL);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.fwatz_core), SAFE_REACTOR);
		registry.addRecipeCatalyst(new ItemStack(ModBlocks.crate_tungsten), DFC);

		registry.addRecipes(JeiRecipes.getChemistryRecipes(), CHEMPLANT);
		registry.addRecipes(JeiRecipes.getMixerRecipes(), MIXER);
		registry.addRecipes(JeiRecipes.getCyclotronRecipes(), CYCLOTRON);
		registry.addRecipes(JeiRecipes.getTransmutationRecipes(), TRANSMUTATION);
		registry.addRecipes(JeiRecipes.getPressRecipes(), PRESS);
		registry.addRecipes(JeiRecipes.getAlloyRecipes(), ALLOY);
		registry.addRecipes(JeiRecipes.getBoilerRecipes(), BOILER);
		registry.addRecipes(CentrifugeRecipes.getCentrifugeRecipes(), CENTRIFUGE);
		registry.addRecipes(JeiRecipes.getCMBRecipes(), CMB);
		registry.addRecipes(JeiRecipes.getGasCentrifugeRecipes(), GAS_CENT);
		registry.addRecipes(JeiRecipes.getReactorRecipes(), REACTOR);
		registry.addRecipes(JeiRecipes.getWasteDrumRecipes(), WASTEDRUM);
		registry.addRecipes(JeiRecipes.getStorageDrumRecipes(), STORAGEDRUM);
		registry.addRecipes(JeiRecipes.getRefineryRecipe(), REFINERY);
		registry.addRecipes(JeiRecipes.getCrackingRecipe(), CRACKING);
		registry.addRecipes(JeiRecipes.getHydrotreatingRecipe(), HYDROTREATING);
		registry.addRecipes(JeiRecipes.getCatalyticReformingRecipes(), CATALYTIC_REFORMING);
		registry.addRecipes(JeiRecipes.getPyroOvenRecipes(), PYROLYSIS);
		registry.addRecipes(ElectrolyserFluidRecipeHandler.getRecipes(), ELECTROLYSIS_FLUID);
		registry.addRecipes(ElectrolyserMetalRecipeHandler.getRecipes(), ELECTROLYSIS_METAL);
		registry.addRecipes(GasFlareRecipeHandler.getRecipes(), GAS_FLARE);
		registry.addRecipes(ArcWelderRecipeHandler.getRecipes(), ARC_WELDER);
		registry.addRecipes(SolderingStationRecipeHandler.getRecipes(), SOLDERING_STATION);
		registry.addRecipes(SolidificationRecipeHandler.getRecipes(), SOLIDIFICATION);
		registry.addRecipes(LiquefactionRecipeHandler.getRecipes(), LIQUEFACTION);
		registry.addRecipes(CompressorRecipeHandler.getRecipes(), COMPRESSOR);
		registry.addRecipes(JeiRecipes.getFractioningRecipe(), FRACTIONING);
		registry.addRecipes(ShredderRecipes.getShredderRecipes(), SHREDDER);
		registry.addRecipes(JeiRecipes.getFluidEquivalences(), FLUIDS);
		registry.addRecipes(CrystallizerRecipes.getRecipes(), CRYSTALLIZER);
		registry.addRecipes(JeiRecipes.getBookRecipes(), BOOK);
		registry.addRecipes(JeiRecipes.getFusionByproducts(), FUSION_BYPRODUCT);
		registry.addRecipes(JeiRecipes.getHadronRecipes(), HADRON);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(), SILEX);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.RADIO), SILEX_RADIO);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.MICRO), SILEX_MICRO);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.IR), SILEX_IR);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.VISIBLE), SILEX_VISIBLE);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.UV), SILEX_UV);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.XRAY), SILEX_XRAY);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.GAMMA), SILEX_GAMMA);
		registry.addRecipes(JeiRecipes.getSILEXRecipes(EnumWavelengths.DRX), SILEX_DIGAMMA);
		registry.addRecipes(JeiRecipes.getSmithingRecipes(), SMITHING);
		registry.addRecipes(JeiRecipes.getAnvilRecipes(), ANVIL);
		registry.addRecipes(RBMKOutgasserRecipes.getRBMKOutgasserRecipes(), RBMKOUTGASSER);
		registry.addRecipes(JeiRecipes.getRBMKFuelRecipes(), RBMKFUEL);
		registry.addRecipes(JeiRecipes.getSAFERecipes(), SAFE_REACTOR);
		registry.addRecipes(DFCRecipes.getDFCRecipes(), DFC);

		registry.addRecipeClickArea(GUIAutocrafter.class, 97, 39, 17, 17, VanillaRecipeCategoryUid.CRAFTING);
		registry.addRecipeClickArea(GUIMachineAssembly.class, 15, 75, 91, 33, ASSEMBLY);
		registry.addRecipeClickArea(GUIMachineAssembler.class, 45, 83, 82, 30, ASSEMBLY);
		registry.addRecipeClickArea(GUIMachineChemplant.class, 45, 90, 85, 15, CHEMPLANT);
		registry.addRecipeClickArea(GUIMachineChemical.class, 45, 71, 52, 36, CHEMPLANT);
		registry.addRecipeClickArea(GUIMixer.class, 62, 36, 52, 44, MIXER);
		registry.addRecipeClickArea(GUIMachineCyclotron.class, 50, 24, 40, 40, CYCLOTRON);
		registry.addRecipeClickArea(GUIMachinePress.class, 80, 35, 15, 15, PRESS);
		registry.addRecipeClickArea(GUIMachineEPress.class, 80, 35, 15, 15, PRESS);
		registry.addRecipeClickArea(GUITestDiFurnace.class, 102, 36, 21, 14, ALLOY);
		registry.addRecipeClickArea(GUIDiFurnaceRTG.class, 102, 36, 21, 14, ALLOY);
		registry.addRecipeClickArea(GUIDiFurnaceBig.class, 95, 45, 30, 16, ALLOY);
		registry.addRecipeClickArea(GUIMachineBoiler.class, 61, 34, 17, 35, BOILER);
		registry.addRecipeClickArea(GUIMachineBoilerElectric.class, 61, 34, 17, 35, BOILER);
		registry.addRecipeClickArea(GUIMachineBoilerRTG.class, 61, 34, 17, 17, BOILER);
		registry.addRecipeClickArea(GUIMachineCentrifuge.class, 35, 9, 106, 40, CENTRIFUGE);
		registry.addRecipeClickArea(GUIMachineCMBFactory.class, 111, 35, 21, 14, CMB);
		registry.addRecipeClickArea(GUIMachineGasCent.class, 118, 36, 51, 13, GAS_CENT);
		registry.addRecipeClickArea(GUIMachineReactor.class, 80, 35, 21, 14, REACTOR);
		registry.addRecipeClickArea(GUIMachineRefinery.class, 79, 71, 71, 17, REFINERY);
		registry.addRecipeClickArea(GUIMachineArcWelder.class, 72, 37, 33, 14, ARC_WELDER);
		registry.addRecipeClickArea(GUIMachineSolderingStation.class, 72, 28, 33, 14, SOLDERING_STATION);
		registry.addRecipeClickArea(GUISolidifier.class, 42, 17, 38, 17, SOLIDIFICATION);
		registry.addRecipeClickArea(GUILiquefactor.class, 42, 18, 41, 16, LIQUEFACTION);
		registry.addRecipeClickArea(GUICompressor.class, 42, 26, 55, 17, COMPRESSOR);
		registry.addRecipeClickArea(GUIMachineHydrotreater.class, 85, 82, 24, 24, HYDROTREATING);
		registry.addRecipeClickArea(GUIMachineCatalyticReformer.class, 67, 82, 24, 24, CATALYTIC_REFORMING);
		registry.addRecipeClickArea(GUIMachinePyroOven.class, 57, 47, 27, 12, PYROLYSIS);
		registry.addRecipeClickArea(GUIElectrolyserFluid.class, 46, 25, 12, 40, ELECTROLYSIS_FLUID);
		registry.addRecipeClickArea(GUIElectrolyserMetal.class, 12, 45, 22, 25, ELECTROLYSIS_METAL);
		registry.addRecipeClickArea(GUIMachineShredder.class, 43, 89, 53, 17, SHREDDER);
		registry.addRecipeClickArea(GUIMachineShreddermk2.class, 80, 35, 21, 14, SHREDDER);
		registry.addRecipeClickArea(GUICrystallizer.class, 79, 40, 29, 26, CRYSTALLIZER);
		registry.addRecipeClickArea(GUIBook.class, 89, 34, 23, 16, BOOK);
		registry.addRecipeClickArea(GUIHadron.class, 71, 28, 32, 32, HADRON);
		registry.addRecipeClickArea(GUISILEX.class, 45, 82, 113 - 45, 125 - 82, SILEX);
		registry.addRecipeClickArea(GUIAnvil.class, 34, 26, 52 - 34, 44 - 26, SMITHING);
		registry.addRecipeClickArea(GUIAnvil.class, 12, 50, 48 - 12, 66 - 50, ANVIL);
		registry.addRecipeClickArea(GUIFWatzCore.class, 52, 64, 72, 19, SAFE_REACTOR);
		registry.addRecipeClickArea(GUIRBMKOutgasser.class, 64, 53, 48, 16, RBMKOUTGASSER);
		registry.addRecipeClickArea(GUIMachineSchrabidiumTransmutator.class, 64, 56, 66, 31, TRANSMUTATION);

		IIngredientBlacklist blacklist = registry.getJeiHelpers().getIngredientBlacklist();

		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_ejector_alt));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_ejector_alt_2));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_ejector_alt_3));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_ejector_alt_4));

		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_inserter_alt));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_inserter_alt_2));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_inserter_alt_3));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.crane_inserter_alt_4));

		DisabledBedrockOres.blacklistItems(blacklist);
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.memory));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_coal_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_electric_furnace_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_difurnace_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_difurnace_rtg_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_nuke_furnace_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.machine_rtg_furnace_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.reinforced_lamp_on));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.statue_elb));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.statue_elb_g));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.statue_elb_w));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.statue_elb_f));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.cheater_virus));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.cheater_virus_seed));
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.euphemium_kit));
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.bobmazon_hidden));

		if(MainRegistry.polaroidID != 11) {
			blacklist.addIngredientToBlacklist(new ItemStack(ModItems.book_secret));
			blacklist.addIngredientToBlacklist(new ItemStack(ModItems.ams_core_thingy));
		}

		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_assembler));
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.assembly_template));
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.chemistry_template));
		blacklist.addIngredientToBlacklist(new ItemStack(ModItems.chemistry_icon));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_centrifuge));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_chemplant));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_cyclotron));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_flare));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_fluidtank));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_pumpjack));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_refinery));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_turbofan));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_well));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_ams_base));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_ams_emitter));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_ams_limiter));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_reactor_small));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_assembler));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_chemplant));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_cyclotron));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_flare));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_fluidtank));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_pumpjack));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_refinery));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_turbofan));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_well));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_ams_base));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_ams_emitter));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_ams_limiter));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_port_reactor_small));
		blacklist.addIngredientToBlacklist(new ItemStack(ModBlocks.dummy_block_silo_hatch));
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registry) {
		if(!GeneralConfig.jei)
			return;
		IGuiHelper help = registry.getJeiHelpers().getGuiHelper();
		registry.addRecipeCategories(
				new AnvilRecipeHandler(help),
				new SmithingRecipeHandler(help),
				new PressRecipeHandler(help),
				new AlloyFurnaceRecipeHandler(help),
				new ShredderRecipeHandler(help),
				new AssemblerRecipeHandler(help),
				new ChemplantRecipeHandler(help),
				new MixerRecipeHandler(help),
				new BoilerRecipeHandler(help),
				new RefineryRecipeHandler(help),
				new CrackingRecipeHandler(help),
				new HydrotreatingRecipeHandler(help),
				new CatalyticReformingRecipeHandler(help),
				new PyroOvenRecipeHandler(help),
				new ElectrolyserFluidRecipeHandler(help),
				new ElectrolyserMetalRecipeHandler(help),
				new GasFlareRecipeHandler(help),
				new ArcWelderRecipeHandler(help),
				new SolderingStationRecipeHandler(help),
				new SolidificationRecipeHandler(help),
				new LiquefactionRecipeHandler(help),
				new CompressorRecipeHandler(help),
				new FractioningRecipeHandler(help),
				new CrystallizerRecipeHandler(help),
				new CentrifugeRecipeHandler(help),
				new GasCentrifugeRecipeHandler(help),
				new CyclotronRecipeHandler(help),
				new TransmutationRecipeHandler(help),
				new CMBFurnaceRecipeHandler(help),
				new ReactorRecipeHandler(help),
				new WasteDrumRecipeHandler(help),
				new StorageDrumRecipeHandler(help),
				new FluidRecipeHandler(help),
				new SILEXRecipeHandler(help),
				new SILEXRadioRecipeHandler(help),
				new SILEXMicroRecipeHandler(help),
				new SILEXIrRecipeHandler(help),
				new SILEXVisibleRecipeHandler(help),
				new SILEXUVRecipeHandler(help),
				new SILEXXRayRecipeHandler(help),
				new SILEXGammaRecipeHandler(help),
				new SILEXDigammaRecipeHandler(help),
				new RBMKOutgasserRecipeHandler(help),
				new RBMKFuelRecipeHandler(help),
				new FusionRecipeHandler(help),
				new HadronRecipeHandler(help),
				new SAFERecipeHandler(help),
				new DFCRecipeHandler(help),
				new BookRecipeHandler(help)
		);
	}

	@Override
	public void registerItemSubtypes(ISubtypeRegistry subtypeRegistry) {
		if(!GeneralConfig.jei)
			return;

		subtypeRegistry.registerSubtypeInterpreter(ModItems.cell, (ItemStack stack) -> {
			FluidStack fluid = FluidUtil.getFluidContained(stack);
			return ModItems.cell.getTranslationKey() + (fluid == null ? "empty" : fluid.getFluid().getUnlocalizedName() + fluid.amount);
		});

		subtypeRegistry.registerSubtypeInterpreter(ModItems.fluid_barrel_full, (ItemStack stack) -> {
			FluidStack fluid = FluidUtil.getFluidContained(stack);
			return ModItems.fluid_barrel_full.getTranslationKey() + (fluid == null ? "empty" : fluid.getFluid().getUnlocalizedName() + fluid.amount);
		});

		subtypeRegistry.registerSubtypeInterpreter(ModItems.fluid_tank_full, (ItemStack stack) -> {
			FluidStack fluid = FluidUtil.getFluidContained(stack);
			return ModItems.fluid_tank_full.getTranslationKey() + (fluid == null ? "empty" : fluid.getFluid().getUnlocalizedName() + fluid.amount);
		});

		subtypeRegistry.registerSubtypeInterpreter(ModItems.canister_generic, (ItemStack stack) -> {
			FluidStack fluid = FluidUtil.getFluidContained(stack);
			return ModItems.canister_generic.getTranslationKey() + (fluid == null ? "empty" : fluid.getFluid().getUnlocalizedName() + fluid.amount);
		});

		subtypeRegistry.registerSubtypeInterpreter(ModItems.missile_custom, (ItemStack stack) -> {
			return ModItems.missile_custom.getTranslationKey() + "w" + Integer.toString(ItemCustomMissile.readFromNBT(stack, "warhead")) + "f" + Integer.toString(ItemCustomMissile.readFromNBT(stack, "fuselage")) + "s" + Integer.toString(ItemCustomMissile.readFromNBT(stack, "stability")) + "t" + Integer.toString(ItemCustomMissile.readFromNBT(stack, "thruster"));
		});

		subtypeRegistry.registerSubtypeInterpreter(ModItems.fluid_icon, (ItemStack stack) -> {
			if(stack.hasTagCompound() && stack.getTagCompound().hasKey("type")) {
				return stack.getTagCompound().getString("type");
			}
			return "";
		});
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
		if(!GeneralConfig.jei || ingredientRegistry == null)
			return;
		ingredientRegistry.addIngredientsAtRuntime(VanillaTypes.ITEM, JeiRecipes.getFluidIcons());
		DisabledBedrockOres.hideRecipes(jeiRuntime.getRecipeRegistry());
	}
}