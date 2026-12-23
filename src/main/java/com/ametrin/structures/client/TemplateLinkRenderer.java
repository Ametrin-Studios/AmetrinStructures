package com.ametrin.structures.client;

import com.ametrin.structures.link.TemplateLinkBlockEntity;
import com.ametrin.structures.registry.ASItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityWithBoundingBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.BeaconRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityWithBoundingBoxRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/// Shows the build's box and its status as a beam. While the name tag shows, the blocks that differ from the resources are outlined.
public class TemplateLinkRenderer extends BlockEntityWithBoundingBoxRenderer<TemplateLinkBlockEntity> {
    private static final int DIFFERENCE_COLOR = 0xFFFF8000;

    private final BeaconRenderer<TemplateLinkBlockEntity> beacon = new BeaconRenderer<>();

    @Override
    public BlockEntityWithBoundingBoxRenderState createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
            TemplateLinkBlockEntity link, BlockEntityWithBoundingBoxRenderState state, float partialTicks, Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        super.extractRenderState(link, state, partialTicks, cameraPosition, breakProgress);
        if (state instanceof State linkState) {
            linkState.beam = new BeaconRenderState();
            BlockEntityRenderState.extractBase(link, linkState.beam, breakProgress);
            BeaconRenderer.extract(link, linkState.beam, partialTicks, cameraPosition);
            linkState.nameTag = state.isVisible ? BlockNameTag.of(link, ASItems.TEMPLATE_LINK.get(), () -> name(link)) : null;
            var corner = link.getBlockPos().offset(link.settings().offset());
            linkState.differences = linkState.nameTag == null ? List.of() : link.report().blocks().stream().map(corner::offset).toList();
        }
    }

    private static @Nullable Component name(TemplateLinkBlockEntity link) {
        var template = link.settings().template();
        return template.isEmpty() ? null : Component.literal(template);
    }

    @Override
    public void submit(BlockEntityWithBoundingBoxRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (!(state instanceof State linkState) || !state.isVisible) {
            return;
        }
        if (linkState.beam != null) {
            beacon.submit(linkState.beam, poseStack, collector, camera);
        }
        if (linkState.nameTag != null) {
            linkState.nameTag.submit(poseStack, collector, camera);
        }
        linkState.differences.forEach(pos -> Gizmos.cuboid(new AABB(pos).inflate(0.02), GizmoStyle.stroke(DIFFERENCE_COLOR)).setAlwaysOnTop());
    }

    // The beam is visible from further away than the box.
    @Override
    public int getViewDistance() {
        return Math.max(super.getViewDistance(), beacon.getViewDistance());
    }

    @Override
    public boolean shouldRender(TemplateLinkBlockEntity link, Vec3 cameraPosition) {
        return super.shouldRender(link, cameraPosition) || beacon.shouldRender(link, cameraPosition);
    }

    public static final class State extends BlockEntityWithBoundingBoxRenderState {
        private @Nullable BeaconRenderState beam;
        private @Nullable BlockNameTag nameTag;
        private List<BlockPos> differences = List.of();
    }
}
