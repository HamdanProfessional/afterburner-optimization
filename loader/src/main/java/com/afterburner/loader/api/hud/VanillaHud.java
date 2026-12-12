package com.afterburner.loader.api.hud;

public enum VanillaHud {
    CROSSHAIR("pre_sleep_phase", "crosshair"),
    HOTBAR("hotbar", "item_hotbar"),
    PLAYER_HEALTH("hotbar", "health_bar"),
    VEHICLE_HEALTH("hotbar", "vehicle_health"),
    EXPERIENCE_LEVEL("hotbar", "experience_level"),
    EXPERIENCE("hotbar", "contextual_info"),
    SELECTED_ITEM_NAME("hotbar", "selected_item_name"),
    EFFECTS("pre_sleep_phase", "potion_effects"),
    BOSS_BARS("pre_sleep_phase", "boss_overlay"),
    SIDEBAR("post_sleep_phase", "scoreboard"),
    ACTION_BAR("post_sleep_phase", "hotbar_message"),
    TITLE("post_sleep_phase", "title"),
    CHAT("post_sleep_phase", "chat_overlay"),
    TAB_LIST("post_sleep_phase", "tab_list");

    private final String stack;
    private final String layer;

    VanillaHud(final String stack, final String layer) {
        this.stack = stack;
        this.layer = layer;
    }

    public String stack() {
        return stack;
    }

    public String layer() {
        return layer;
    }
}
