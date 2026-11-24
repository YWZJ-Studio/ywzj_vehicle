package org.ywzj.vehicle.client.resource;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import org.ywzj.vehicle.recipe.VehiclePrintingRecipe;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@EventBusSubscriber(value = Dist.CLIENT)
public class ClientRecipeCache {

    private static final Map<Identifier, Recipe<?>> RECIPES = new HashMap<>();

    @SubscribeEvent
    public static void receive(RecipesReceivedEvent event) {
        RECIPES.clear();
        for (var holder : event.getRecipeMap().values()) {
            if (holder.value() instanceof VehiclePrintingRecipe) {
                RECIPES.put(holder.id().identifier(), holder.value());
            }
        }
    }

    @SubscribeEvent
    public static void clear(ClientPlayerNetworkEvent.LoggingOut event) {
        RECIPES.clear();
    }

    public static Optional<Recipe<?>> get(Identifier id) {
        return Optional.ofNullable(RECIPES.get(id));
    }

}
