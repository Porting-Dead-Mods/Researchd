package com.portingdeadmods.researchd.compat;

import java.util.Collection;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

public final class RecipeViewerHelper {
    public static void openRecipe(RecipeHolder<?> recipe) {
        if (ResearchdCompatHandler.isEmiLoaded()) {
            EMICompat.openRecipe(recipe);
        } else if (ResearchdCompatHandler.isJeiLoaded()) {
            JEICompat.openRecipes(List.of(recipe));
        }
    }

    public static void openRecipesByResult(ItemStack result) {
        if (ResearchdCompatHandler.isEmiLoaded()) {
            EMICompat.openRecipesByResult(result);
        } else if (ResearchdCompatHandler.isJeiLoaded()) {
            JEICompat.openRecipesFor(List.of(result));
        }
    }

    public static Collection<ItemStack> getAllItems() {
        if (ResearchdCompatHandler.isEmiLoaded()) {
            return EMICompat.getItems();
        } else if (ResearchdCompatHandler.isJeiLoaded()) {
            return JEICompat.getItems();
        }
        return null;
    }

    public static boolean isAnyLoaded() {
        return ResearchdCompatHandler.isEmiLoaded() || ResearchdCompatHandler.isJeiLoaded();
    }

    public static String getLoadedName() {
        if (ResearchdCompatHandler.isEmiLoaded()) {
            return "Emi";
        } else if (ResearchdCompatHandler.isJeiLoaded()) {
            return "Jei";
        }
        return null;
    }
}
