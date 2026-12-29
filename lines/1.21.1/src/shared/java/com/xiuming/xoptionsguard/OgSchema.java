package com.xiuming.xoptionsguard;

import com.xiuming.xcore.config.ConfigGroup;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionSpec;

public final class OgSchema {

    public static final String OWNER_ID = "xoptionsguard";
    public static final String OPEN_KEYBIND_ID = "open_config.keybind";
    public static final String OPEN_KEYBIND_DEFAULT = "X+G";

    private OgSchema() {}

    public static ConfigSchema create() {
        final ConfigSchema.Builder b = ConfigSchema.of(OWNER_ID);

        b.group(ConfigGroup.section("packs", "xoptionsguard.config.group.packs", 0));
        b.group(ConfigGroup.section("gamma", "xoptionsguard.config.group.gamma", 10));
        b.group(ConfigGroup.section("recovery", "xoptionsguard.config.group.recovery", 20));
        b.group(ConfigGroup.section("advanced", "xoptionsguard.config.group.advanced", 30));

        b.option(OptionSpec.bool("lock_resource_packs", true).group("packs")
                .label("xoptionsguard.config.lockResourcePacks.label")
                .comment("xoptionsguard.config.lockResourcePacks.comment").build());
        b.option(OptionSpec.bool("lock_whole_pack_list", true).group("packs")
                .label("xoptionsguard.config.lockWholePackList.label")
                .comment("xoptionsguard.config.lockWholePackList.comment").build());
        b.option(OptionSpec.bool("move_incompatible_to_packs", true).group("packs")
                .label("xoptionsguard.config.moveIncompatibleToPacks.label")
                .comment("xoptionsguard.config.moveIncompatibleToPacks.comment").build());
        b.option(OptionSpec.bool("auto_capture_packs", true).group("packs")
                .label("xoptionsguard.config.autoCapturePacks.label")
                .comment("xoptionsguard.config.autoCapturePacks.comment").build());
        b.option(OptionSpec.stringList("force_resource_packs").group("packs")
                .label("xoptionsguard.config.forceResourcePacks.label")
                .comment("xoptionsguard.config.forceResourcePacks.comment").build());
        b.option(OptionSpec.of("recapture_packs", OptionKind.ACTION).defaultAction().group("packs")
                .label("xoptionsguard.config.recapturePacks.label")
                .comment("xoptionsguard.config.recapturePacks.comment")
                .actionLabel("xoptionsguard.config.recapturePacks.action")
                .onAction(store -> Guard.recapturePacks()).build());

        b.option(OptionSpec.bool("lock_gamma", true).group("gamma")
                .label("xoptionsguard.config.lockGamma.label")
                .comment("xoptionsguard.config.lockGamma.comment").build());
        b.option(OptionSpec.doubleRange("gamma", 0.5D, 0.0D, 1.0D, 0.01D).group("gamma")
                .label("xoptionsguard.config.gamma.label")
                .comment("xoptionsguard.config.gamma.comment").build());
        b.option(OptionSpec.bool("clamp_gamma_on_save", true).group("gamma")
                .label("xoptionsguard.config.clampGammaOnSave.label")
                .comment("xoptionsguard.config.clampGammaOnSave.comment").build());

        b.option(OptionSpec.bool("restore_keybinds_on_start", true).group("recovery")
                .label("xoptionsguard.config.restoreKeybindsOnStart.label")
                .comment("xoptionsguard.config.restoreKeybindsOnStart.comment").build());
        b.option(OptionSpec.bool("restore_missing_lines", true).group("recovery")
                .label("xoptionsguard.config.restoreMissingLines.label")
                .comment("xoptionsguard.config.restoreMissingLines.comment").build());
        b.option(OptionSpec.bool("keep_missing_keybind_lines", true).group("recovery")
                .label("xoptionsguard.config.keepMissingKeybindLines.label")
                .comment("xoptionsguard.config.keepMissingKeybindLines.comment").build());

        b.option(OptionSpec.bool("observe_only", false).group("advanced")
                .label("xoptionsguard.config.observeOnly.label")
                .comment("xoptionsguard.config.observeOnly.comment").build());
        b.option(OptionSpec.of(OPEN_KEYBIND_ID, OptionKind.KEYBIND).defaultKeyBind(OPEN_KEYBIND_DEFAULT).group("advanced")
                .label("xoptionsguard.config.open.keybind.label")
                .comment("xoptionsguard.config.open.keybind.comment").build());

        return b.build();
    }
}
