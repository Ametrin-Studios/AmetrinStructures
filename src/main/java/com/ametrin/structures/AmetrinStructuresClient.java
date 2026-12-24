package com.ametrin.structures;

import com.ametrin.structures.client.*;
import com.ametrin.structures.client.compat.SpreadWaypointsClient;
import com.ametrin.structures.network.ASPayloads;
import com.ametrin.structures.registry.ASBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.ApiStatus;

@Mod(value = AmetrinStructures.MOD_ID, dist = Dist.CLIENT)
@ApiStatus.Internal
public class AmetrinStructuresClient {
    private static final DependentDeferredRegister.BlockEntityRenderers RENDERERS = DependentDeferredRegister.createBlockEntityRenderers(AmetrinStructures.MOD_ID);

    public AmetrinStructuresClient(IEventBus modBus, ModContainer container) {
        RENDERERS.registerRenderer(ASBlockEntities.FIXTURE, FixtureRenderer::new);
        RENDERERS.registerRenderer(ASBlockEntities.TEMPLATE_LINK, _ -> new TemplateLinkRenderer());
        RENDERERS.register(modBus);
        container.registerConfig(ModConfig.Type.CLIENT, ASClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @EventBusSubscriber(value = Dist.CLIENT)
    public static final class EventBus {
        private EventBus() {}

        @SubscribeEvent
        static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
            event.register(
                    ASPayloads.SendRegistryKeys.TYPE,
                    (payload, context) -> RegistryKeyCache.accept(payload.registry(), payload.keys()));
            event.register(ASPayloads.SpreadWaypoints.TYPE, (payload, context) -> SpreadWaypointsClient.show(payload));
            event.register(ASPayloads.ClearSpreadWaypoints.TYPE, (payload, context) -> SpreadWaypointsClient.clear());
        }

        @SubscribeEvent
        static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            RegistryKeyCache.clear();
        }

        @SubscribeEvent
        static void onItemTooltip(ItemTooltipEvent event) {
            FixtureTooltip.append(event);
        }
    }
}
