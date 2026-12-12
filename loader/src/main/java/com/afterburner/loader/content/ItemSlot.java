package com.afterburner.loader.content;

import com.afterburner.loader.api.content.ItemBehaviors;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.item.LiveComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

public final class ItemSlot extends ContentSlot<ItemSpec, ItemBehaviors> {
    private final LiveComponentMap components = new LiveComponentMap();
    private Item item;

    public ItemSlot(final String pool, final int index, final Identifier id) {
        super(pool, index, id);
    }

    @Override
    protected ItemSpec defaultSpec() {
        final ItemSpec spec = new ItemSpec();
        spec.name = "Unused Afterburner Slot";
        return spec;
    }

    @Override
    protected ItemBehaviors defaultBehaviors() {
        return new ItemBehaviors();
    }

    public Item item() {
        return item;
    }

    void setItem(final Item item) {
        this.item = item;
    }

    public LiveComponentMap components() {
        return components;
    }
}
