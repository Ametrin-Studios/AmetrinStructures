package com.ametrin.structures.client;

import com.ametrin.structures.link.*;
import com.ametrin.structures.network.ASPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.OptionalInt;
import java.util.function.IntPredicate;

/// Edits a template link and pushes or pulls its build. It stays open after an action to show the new status.
public class TemplateLinkScreen extends Screen {
    public static final class Keys {
        public static final String TITLE = "gui.ametrin_structures.template_link.title";
        public static final String TEMPLATE = "gui.ametrin_structures.template_link.template";
        public static final String OFFSET = "gui.ametrin_structures.template_link.offset";
        public static final String SIZE = "gui.ametrin_structures.template_link.size";
        public static final String LINKED = "gui.ametrin_structures.template_link.linked";
        public static final String LINKED_TOOLTIP = "gui.ametrin_structures.template_link.linked.tooltip";
        public static final String INCLUDE_ENTITIES = "gui.ametrin_structures.template_link.include_entities";
        public static final String INCLUDE_ENTITIES_TOOLTIP = "gui.ametrin_structures.template_link.include_entities.tooltip";
        public static final String UNLINKED = "gui.ametrin_structures.template_link.unlinked";
        public static final String CHECKING = "gui.ametrin_structures.template_link.checking";
        public static final String DIFFERENCE = "gui.ametrin_structures.template_link.difference";
        public static final String SIZE_DIFFERS = "gui.ametrin_structures.template_link.size_differs";
        public static final String HIDDEN = "gui.ametrin_structures.template_link.hidden";
        public static final String APPLY = "gui.ametrin_structures.template_link.apply";
        public static final String APPLY_TOOLTIP = "gui.ametrin_structures.template_link.apply.tooltip";
        public static final String PUSH = "gui.ametrin_structures.template_link.push";
        public static final String PUSH_TOOLTIP = "gui.ametrin_structures.template_link.push.tooltip";
        public static final String SAVE_TO_WORLD = "gui.ametrin_structures.template_link.save_to_world";
        public static final String SAVE_TO_WORLD_TOOLTIP = "gui.ametrin_structures.template_link.save_to_world.tooltip";
        public static final String USE_MINE = "gui.ametrin_structures.template_link.use_mine";
        public static final String USE_MINE_TOOLTIP = "gui.ametrin_structures.template_link.use_mine.tooltip";
        public static final String ADD_AGAIN = "gui.ametrin_structures.template_link.add_again";
        public static final String ADD_AGAIN_TOOLTIP = "gui.ametrin_structures.template_link.add_again.tooltip";
        public static final String PULL = "gui.ametrin_structures.template_link.pull";
        public static final String PULL_TOOLTIP = "gui.ametrin_structures.template_link.pull.tooltip";
        public static final String REVERT = "gui.ametrin_structures.template_link.revert";
        public static final String USE_THEIRS = "gui.ametrin_structures.template_link.use_theirs";
        public static final String REPLACE_TOOLTIP = "gui.ametrin_structures.template_link.replace.tooltip";
        public static final String MOVE_SAVED_COPY = "gui.ametrin_structures.template_link.move_saved_copy";
        public static final String MOVE_SAVED_COPY_TOOLTIP = "gui.ametrin_structures.template_link.move_saved_copy.tooltip";

        private Keys() {}

        public static String status(LinkStatus status) {
            return "gui.ametrin_structures.template_link.status." + status.getSerializedName();
        }
    }

    private static final int WIDTH = 308;
    private static final int ROW_HEIGHT = 20;
    private static final int GAP = 4;
    private static final int LABEL_COLOR = 0xFFA0A0A0;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int INVALID_COLOR = 0xFFFF5555;
    private static final int TOP = 24;
    private static final String[] AXES = {"X", "Y", "Z"};

    private final TemplateLinkBlockEntity link;
    private final CompletionPopup completions;
    // The settings the fields were filled from.
    private LinkSettings saved;
    private @Nullable LinkReport shownReport;
    private boolean shownEdits;

    private boolean linked;
    private String template;
    private boolean includeEntities;
    private final String[] offset = new String[3];
    private final String[] size = new String[3];

    private @Nullable Button applyButton;
    private @Nullable Button pushButton;
    private @Nullable Button pullButton;
    private @Nullable Button moveSavedCopyButton;

    private TemplateLinkScreen(TemplateLinkBlockEntity link) {
        super(Component.translatable(Keys.TITLE));
        this.link = link;
        this.completions = new CompletionPopup(Minecraft.getInstance().font);
        this.saved = link.settings();
        this.template = saved.template();
        fill(saved);
        RegistryKeyCache.refresh();
    }

    public static void open(TemplateLinkBlockEntity link) {
        Minecraft.getInstance().gui.setScreen(new TemplateLinkScreen(link));
    }

    private void fill(LinkSettings settings) {
        saved = settings;
        linked = settings.linked();
        template = settings.template();
        includeEntities = settings.includeEntities();
        fill(offset, settings.offset());
        fill(size, settings.size());
    }

    private static void fill(String[] values, Vec3i vector) {
        values[0] = String.valueOf(vector.getX());
        values[1] = String.valueOf(vector.getY());
        values[2] = String.valueOf(vector.getZ());
    }

    private static boolean differs(String[] values, Vec3i vector) {
        var original = new String[3];
        fill(original, vector);
        return !Arrays.equals(values, original);
    }

    // Counts invalid values too, unlike comparing the settings.
    private boolean hasEdits() {
        return linked != saved.linked() || includeEntities != saved.includeEntities() || !template.trim().equals(saved.template()) || differs(offset, saved.offset()) || differs(size, saved.size());
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    // Each row has its label above it.
    private int row(int index) {
        return TOP + 10 + index * (ROW_HEIGHT + 12);
    }

    @Override
    protected void init() {
        completions.clear();
        var nameBox = new EditBox(font, left(), row(0), WIDTH, ROW_HEIGHT, Component.translatable(Keys.TEMPLATE));
        nameBox.setMaxLength(Integer.MAX_VALUE);
        nameBox.setValue(template);
        nameBox.setResponder(value -> {
            template = value;
            nameBox.setTextColor(isTemplateValid() ? EditBox.DEFAULT_TEXT_COLOR : INVALID_COLOR);
        });
        completions.attach(nameBox, Completer.filtering(() -> RegistryKeyCache.get(ASPayloads.RequestRegistryKeys.STRUCTURE_TEMPLATES).stream().map(Identifier::toString).toList()));
        addRenderableWidget(nameBox);

        int half = (WIDTH - 2 * GAP) / 2;
        addVector(left(), row(1), half, Keys.OFFSET, offset, LinkSettings::isValidOffset);
        addVector(left() + half + 2 * GAP, row(1), half, Keys.SIZE, size, LinkSettings::isValidSize);

        addRenderableWidget(CycleButton.onOffBuilder(linked)
                .withTooltip(_ -> Tooltip.create(Component.translatable(Keys.LINKED_TOOLTIP)))
                .create(left(), row(2) - 8, half, ROW_HEIGHT, Component.translatable(Keys.LINKED), (_, value) -> linked = value));
        addRenderableWidget(CycleButton.onOffBuilder(includeEntities)
                .withTooltip(_ -> Tooltip.create(Component.translatable(Keys.INCLUDE_ENTITIES_TOOLTIP)))
                .create(left() + half + 2 * GAP, row(2) - 8, half, ROW_HEIGHT, Component.translatable(Keys.INCLUDE_ENTITIES), (_, value) -> includeEntities = value));

        int third = (WIDTH - 2 * GAP) / 3;
        int actions = height - 2 * (ROW_HEIGHT + GAP) - GAP;
        applyButton = addRenderableWidget(Button.builder(Component.translatable(Keys.APPLY), _ -> apply())
                .bounds(left(), actions, third, ROW_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable(Keys.APPLY_TOOLTIP)))
                .build());
        pushButton = addRenderableWidget(Button.builder(Component.translatable(Keys.PUSH), _ -> run(link.report().readOnly().isPresent() ? LinkAction.SAVE_TO_WORLD : LinkAction.PUSH)).bounds(left(), actions, third, ROW_HEIGHT).build());
        pullButton = addRenderableWidget(Button.builder(Component.translatable(Keys.PULL), _ -> run(LinkAction.PULL)).bounds(left() + third + GAP, actions, third, ROW_HEIGHT).build());
        moveSavedCopyButton = addRenderableWidget(Button.builder(Component.translatable(Keys.MOVE_SAVED_COPY), _ -> run(LinkAction.MOVE_SAVED_COPY))
                .bounds(left() + 2 * (third + GAP), actions, third, ROW_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable(Keys.MOVE_SAVED_COPY_TOOLTIP)))
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, _ -> onClose()).bounds(left(), actions + ROW_HEIGHT + GAP, half, ROW_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, _ -> close()).bounds(left() + half + 2 * GAP, actions + ROW_HEIGHT + GAP, half, ROW_HEIGHT).build());
        updateActions();
    }

    private void addVector(int x, int y, int width, String label, String[] values, IntPredicate valid) {
        int boxWidth = (width - 2 * GAP) / 3;
        for (int axis = 0; axis < 3; axis++) {
            int index = axis;
            var box = new EditBox(font, x + axis * (boxWidth + GAP), y, boxWidth, ROW_HEIGHT, Component.translatable(label).append(" " + AXES[axis]));
            box.setValue(values[axis]);
            box.setResponder(value -> {
                values[index] = value;
                box.setTextColor(parse(value).stream().anyMatch(valid) ? EditBox.DEFAULT_TEXT_COLOR : INVALID_COLOR);
            });
            addRenderableWidget(box);
        }
    }

    private static OptionalInt parse(String value) {
        try {
            return OptionalInt.of(Integer.parseInt(value.trim()));
        } catch (NumberFormatException exception) {
            return OptionalInt.empty();
        }
    }

    private boolean isTemplateValid() {
        return template.isBlank() || Identifier.tryParse(template.trim()) != null;
    }

    /// The fields as settings. Anything invalid keeps its saved value.
    private LinkSettings settings() {
        var newOffset = new BlockPos(
                value(offset[0], saved.offset().getX(), LinkSettings::isValidOffset),
                value(offset[1], saved.offset().getY(), LinkSettings::isValidOffset),
                value(offset[2], saved.offset().getZ(), LinkSettings::isValidOffset));
        var newSize = new Vec3i(
                value(size[0], saved.size().getX(), LinkSettings::isValidSize),
                value(size[1], saved.size().getY(), LinkSettings::isValidSize),
                value(size[2], saved.size().getZ(), LinkSettings::isValidSize));
        return new LinkSettings(linked, isTemplateValid() ? template.trim() : saved.template(), newOffset, newSize, includeEntities);
    }

    private static int value(String text, int saved, IntPredicate valid) {
        var value = parse(text);
        return value.isPresent() && valid.test(value.getAsInt()) ? value.getAsInt() : saved;
    }

    @Override
    public void tick() {
        super.tick();
        if (link.isRemoved()) {
            close();
            return;
        }
        if (!link.settings().equals(saved)) {
            // The server changed or confirmed them, for example a pull that changed the size.
            fill(link.settings());
            rebuildWidgets();
        } else if (link.report() != shownReport || hasEdits() != shownEdits) {
            updateActions();
        }
    }

    private void updateActions() {
        shownReport = link.report();
        shownEdits = hasEdits();
        // The report is about the saved settings, so its actions wait until the edits are applied.
        var status = shownEdits ? null : shownReport.status().orElse(null);
        var readOnly = shownReport.readOnly().isPresent();
        show(pushButton, status == null ? null : switch (status) {
            case EDITED, NEW -> readOnly ? Keys.SAVE_TO_WORLD : Keys.PUSH;
            case CONFLICTED -> readOnly ? Keys.SAVE_TO_WORLD : Keys.USE_MINE;
            case REMOVED -> readOnly ? Keys.SAVE_TO_WORLD : Keys.ADD_AGAIN;
            case UP_TO_DATE, OUTDATED -> null;
        }, readOnly ? Keys.SAVE_TO_WORLD_TOOLTIP : status == LinkStatus.CONFLICTED ? Keys.USE_MINE_TOOLTIP : status == LinkStatus.REMOVED ? Keys.ADD_AGAIN_TOOLTIP : Keys.PUSH_TOOLTIP);
        show(pullButton, status == null ? null : switch (status) {
            case OUTDATED -> Keys.PULL;
            case EDITED -> Keys.REVERT;
            case CONFLICTED -> Keys.USE_THEIRS;
            case UP_TO_DATE, NEW, REMOVED -> null;
        }, status == LinkStatus.OUTDATED ? Keys.PULL_TOOLTIP : Keys.REPLACE_TOOLTIP);
        if (applyButton != null) {
            applyButton.visible = shownEdits;
        }
        if (moveSavedCopyButton != null) {
            moveSavedCopyButton.visible = !shownEdits && shownReport.hidden();
        }
    }

    private static void show(@Nullable Button button, @Nullable String label, String tooltip) {
        if (button == null) {
            return;
        }
        button.visible = label != null;
        if (label != null) {
            button.setMessage(Component.translatable(label));
            button.setTooltip(Tooltip.create(Component.translatable(tooltip)));
        }
    }

    private void run(LinkAction action) {
        if (shownReport != null && !hasEdits()) {
            shownReport.status().ifPresent(status -> ClientPacketDistributor.sendToServer(new ASPayloads.RunLinkAction(link.getBlockPos(), action, saved.template(), status)));
        }
    }

    // The server can refuse or adjust the settings, so the fields show what it has until it answers.
    private void apply() {
        sendUpdate();
        fill(link.settings());
        rebuildWidgets();
    }

    private void sendUpdate() {
        var settings = settings();
        if (!settings.equals(link.settings())) {
            ClientPacketDistributor.sendToServer(new ASPayloads.UpdateTemplateLink(link.getBlockPos(), settings));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 8, TEXT_COLOR);
        graphics.text(font, Component.translatable(Keys.TEMPLATE), left(), row(0) - 10, LABEL_COLOR);
        graphics.text(font, Component.translatable(Keys.OFFSET), left(), row(1) - 10, LABEL_COLOR);
        graphics.text(font, Component.translatable(Keys.SIZE), left() + WIDTH / 2 + GAP, row(1) - 10, LABEL_COLOR);

        var report = link.report();
        int y = row(3) - 12;
        y = line(graphics, statusText(report), y, report.problem().isPresent() ? INVALID_COLOR : report.status().map(LinkStatus::color).orElse(TEXT_COLOR));
        if (report.blockCount() > 0 || report.entityCount() > 0) {
            y = line(graphics, Component.translatable(Keys.DIFFERENCE, report.blockCount(), report.entityCount()), y, TEXT_COLOR);
        }
        if (report.sizeDiffers()) {
            y = line(graphics, Component.translatable(Keys.SIZE_DIFFERS), y, TEXT_COLOR);
        }
        if (report.hidden()) {
            y = line(graphics, Component.translatable(Keys.HIDDEN), y, TEXT_COLOR);
        }
        if (report.readOnly().isPresent()) {
            line(graphics, report.readOnly().get(), y, LABEL_COLOR);
        }
        completions.extractRenderState(graphics, mouseX, mouseY);
    }

    private Component statusText(LinkReport report) {
        if (!link.settings().linked()) {
            return Component.translatable(Keys.UNLINKED);
        }
        return report.problem().or(() -> report.status().map(status -> Component.translatable(Keys.status(status)))).orElseGet(() -> Component.translatable(Keys.CHECKING));
    }

    /// @return the Y of the next line
    private int line(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        for (var part : font.split(text, WIDTH)) {
            graphics.text(font, part, left(), y, color);
            y += font.lineHeight + 1;
        }
        return y + 2;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return completions.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return completions.mouseClicked(event) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return completions.mouseScrolled(x, y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    // Saves like pressing Done, as in the fixture screen.
    @Override
    public void onClose() {
        sendUpdate();
        close();
    }

    private void close() {
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
