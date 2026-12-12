package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.world.item.equipment.ArmorMaterials;

public final class LegacyArmorMaterials {
    public static final Holder<LegacyArmorMaterial> LEATHER = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.LEATHER));
    public static final Holder<LegacyArmorMaterial> CHAIN = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.CHAINMAIL));
    public static final Holder<LegacyArmorMaterial> IRON = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.IRON));
    public static final Holder<LegacyArmorMaterial> GOLD = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.GOLD));
    public static final Holder<LegacyArmorMaterial> DIAMOND = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.DIAMOND));
    public static final Holder<LegacyArmorMaterial> TURTLE = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.TURTLE_SCUTE));
    public static final Holder<LegacyArmorMaterial> NETHERITE = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.NETHERITE));
    public static final Holder<LegacyArmorMaterial> ARMADILLO = Holder.direct(LegacyArmorMaterial.of(ArmorMaterials.ARMADILLO_SCUTE));

    private LegacyArmorMaterials() {
    }
}
