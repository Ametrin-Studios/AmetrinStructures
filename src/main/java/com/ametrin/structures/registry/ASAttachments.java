package com.ametrin.structures.registry;

import com.ametrin.structures.AmetrinStructures;
import com.ametrin.structures.fixture.EntityFixture;
import com.ametrin.structures.fixture.FillContainerFixture;
import com.ametrin.structures.spawner.SpawnerProfileAttachment;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class ASAttachments {
    public static final DeferredRegister<AttachmentType<?>> REGISTER = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, AmetrinStructures.MOD_ID);

    // Not synced, since clients can't resolve profiles. The server sends them the applied result.
    public static final Supplier<AttachmentType<SpawnerProfileAttachment>> SPAWNER_PROFILE = REGISTER.register("spawner_profile",
            () -> AttachmentType.builder(() -> SpawnerProfileAttachment.DEFAULT)
                    .serialize(SpawnerProfileAttachment.CODEC.codec())
                    .build());

    public static final Supplier<AttachmentType<FillContainerFixture.PendingLoot>> PENDING_LOOT = REGISTER.register("pending_loot",
            () -> AttachmentType.<FillContainerFixture.PendingLoot>builder(ASAttachments::noDefault)
                    .serialize(FillContainerFixture.PendingLoot.CODEC.codec())
                    .build());
    public static final Supplier<AttachmentType<EntityFixture.PendingEquipment>> PENDING_EQUIPMENT = REGISTER.register("pending_equipment",
            () -> AttachmentType.<EntityFixture.PendingEquipment>builder(ASAttachments::noDefault)
                    .serialize(EntityFixture.PendingEquipment.CODEC.codec())
                    .build());

    private static <T> T noDefault() {
        throw new IllegalStateException("attachment has no default");
    }
}
