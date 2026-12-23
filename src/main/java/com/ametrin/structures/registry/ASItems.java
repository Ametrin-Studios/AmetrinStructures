package com.ametrin.structures.registry;

import com.ametrin.structures.AmetrinStructures;
import com.ametrin.structures.foam.FoamBlockItem;
import com.ametrin.structures.link.TemplateLinkItem;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ASItems {
    public static final DeferredRegister.Items REGISTER = DeferredRegister.createItems(AmetrinStructures.MOD_ID);

    public static final DeferredItem<FoamBlockItem> FOAM = REGISTER.registerItem("foam",
            properties -> new FoamBlockItem(ASBlocks.FOAM.get(), properties),
            Item.Properties::useBlockDescriptionPrefix);

    public static final DeferredItem<GameMasterBlockItem> FIXTURE = REGISTER.registerItem("fixture",
            properties -> new GameMasterBlockItem(ASBlocks.FIXTURE.get(), properties),
            Item.Properties::useBlockDescriptionPrefix);

    public static final DeferredItem<TemplateLinkItem> TEMPLATE_LINK = REGISTER.registerItem("template_link",
            properties -> new TemplateLinkItem(ASBlocks.TEMPLATE_LINK.get(), properties),
            Item.Properties::useBlockDescriptionPrefix);
}
