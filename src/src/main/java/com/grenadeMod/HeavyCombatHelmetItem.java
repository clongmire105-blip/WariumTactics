package com.grenadeMod;

import com.grenadeMod.client.model.HeavyCombatHelmetModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public class HeavyCombatHelmetItem extends ArmorItem {
    public HeavyCombatHelmetItem(ArmorMaterial material, Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public @NotNull HumanoidModel<?> getHumanoidArmorModel(LivingEntity entityLiving, ItemStack itemStack, EquipmentSlot armorSlot, HumanoidModel<?> _default) {
                if (armorSlot == EquipmentSlot.HEAD) {
                    HeavyCombatHelmetModel<LivingEntity> model = new HeavyCombatHelmetModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(HeavyCombatHelmetModel.LAYER_LOCATION));
                    model.head.visible = true;
                    model.crouching = _default.crouching;
                    model.riding = _default.riding;
                    model.young = _default.young;
                    return model;
                }
                return _default;
            }
        });
    }

    @Override
    public String getArmorTexture(ItemStack stack, net.minecraft.world.entity.Entity entity, EquipmentSlot slot, String type) {
        return "wariumtactics:textures/models/armor/heavy_combat_helmet.png";
    }
}
