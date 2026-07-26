package net.ranold.eeaao;

import net.minecraft.world.level.GameRules;

public class EEAAOGameRules {
    /** Default for {@link #RULE_FORCELOAD_ALL_SUBLEVELS}. Installing the mod should do the thing it says on the tin. */
    public static final boolean DEFAULT_FORCELOAD_ALL_SUBLEVELS = true;

    public static GameRules.Key<GameRules.BooleanValue> RULE_FORCELOAD_ALL_SUBLEVELS;

    public static void register() {
        RULE_FORCELOAD_ALL_SUBLEVELS = GameRules.register("ForceloadAllSublevels", GameRules.Category.MISC,
                GameRules.BooleanValue.create(DEFAULT_FORCELOAD_ALL_SUBLEVELS, (server, value) -> EEAAO.onToggle(server, value.get())));
    }
}
