package net.ranold.eeaao;

import net.minecraft.world.level.GameRules;

public class EEAAOGameRules {
    /** Default for {@link #RULE_LOAD_EVERYTHING}. Installing the mod should do the thing it says on the tin. */
    public static final boolean DEFAULT_LOAD_EVERYTHING = true;

    public static GameRules.Key<GameRules.BooleanValue> RULE_LOAD_EVERYTHING;

    public static void register() {
        RULE_LOAD_EVERYTHING = GameRules.register("eeaaoLoadEverything", GameRules.Category.MISC,
                GameRules.BooleanValue.create(DEFAULT_LOAD_EVERYTHING, (server, value) -> EEAAO.onToggle(server, value.get())));
    }
}
