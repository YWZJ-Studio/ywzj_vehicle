package org.ywzj.vehicle.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import org.ywzj.vehicle.all.AllRecipe;

import java.util.List;

public class VehiclePrintingRecipe implements CraftingRecipe {

    private final ItemStackTemplate result;
    private final List<VehiclePrintingIngredient> inputs;
    private final int printingTime;

    public VehiclePrintingRecipe(ItemStackTemplate result, List<VehiclePrintingIngredient> inputs, int printingTime) {
        this.result = result;
        this.inputs = inputs;
        this.printingTime = printingTime;
    }

    @Override
    public boolean matches(CraftingInput craftingInput, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(CraftingInput craftingInput) {
        return result.create();
    }

    @Override
    public RecipeSerializer<VehiclePrintingRecipe> getSerializer() {
        return AllRecipe.VEHICLE_PRINTING_SERIALIZER.get();
    }

    public ItemStack getResult() {
        return result.create();
    }

    public ItemStackTemplate getResultTemplate() {
        return result;
    }

    public List<VehiclePrintingIngredient> getInputs() {
        return inputs;
    }

    public int getPrintingTime() {
        return printingTime;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

}
