package com.portingdeadmods.researchd.client.screens.editor.widgets.popups.category;

import com.google.common.base.Suppliers;
import com.portingdeadmods.researchd.compat.RecipeViewerHelper;
import com.portingdeadmods.researchd.utils.researches.ResearchEditorHelperClient;
import java.util.Collection;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public enum DefaultItemSelectorCategory implements ItemSelectorCategory {
    RECIPE_VIEWER(
            RecipeViewerHelper::isAnyLoaded,
            RecipeViewerHelper::getAllItems,
            Items.APPLE::getDefaultInstance,
            () -> RecipeViewerHelper.isAnyLoaded()
                    ? Component.literal(RecipeViewerHelper.getLoadedName())
                    : Component.empty()),
    ALL(
            () -> true,
            () -> BuiltInRegistries.ITEM.stream().map(ItemStack::new).toList(),
            Items.COMPASS::getDefaultInstance,
            () -> Component.literal("All Items")),
    INV(
            () -> true,
            () -> ResearchEditorHelperClient.getPlayerInventory().items,
            Items.CHEST::getDefaultInstance,
            () -> Component.literal("Inventory"));

    private final BooleanSupplier exists;
    private final Supplier<Collection<ItemStack>> itemsGetter;
    private final Supplier<ItemStack> icon;
    private final Supplier<Component> name;

    DefaultItemSelectorCategory(
            BooleanSupplier exists,
            com.google.common.base.Supplier<Collection<ItemStack>> itemsGetter,
            Supplier<ItemStack> icon,
            Supplier<Component> name) {
        this.exists = exists;
        this.itemsGetter = Suppliers.memoize(itemsGetter);
        this.icon = icon;
        this.name = name;
    }

    @Override
    public boolean exists() {
        return this.exists.getAsBoolean();
    }

    @Override
    public Collection<ItemStack> getItems() {
        return this.itemsGetter.get();
    }

    @Override
    public ItemStack getIcon() {
        return this.icon.get();
    }

    @Override
    public Component getName() {
        return name.get();
    }

    public static DefaultItemSelectorCategory getDefault() {
        return DefaultItemSelectorCategory.RECIPE_VIEWER.exists()
                ? DefaultItemSelectorCategory.RECIPE_VIEWER
                : DefaultItemSelectorCategory.ALL;
    }
}
