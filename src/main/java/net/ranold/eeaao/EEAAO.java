package net.ranold.eeaao;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.Logger;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mod(EEAAO.MODID)
public class EEAAO {
    public static final String MODID = "eeaao";
    private static final Logger LOGGER = LogUtils.getLogger();

    /** In-progress holding-storage sweeps, one per level. */
    private static final Map<ResourceKey<Level>, HoldingSubLevelSweeper> SWEEPERS = new ConcurrentHashMap<>();

    public EEAAO(final IEventBus modEventBus, final ModContainer modContainer) {
        modEventBus.addListener(this::onCommonSetup);
        NeoForge.EVENT_BUS.register(this);
        LOGGER.info("EEAAO: Initialized v{}", modContainer.getModInfo().getVersion());
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(EEAAOGameRules::register);
    }

    /**
     * Sable creates a level's sub-level container during ServerLevel construction, so by the
     * time this event fires the container exists and can be observed.
     */
    @SubscribeEvent
    public void onLevelLoad(final LevelEvent.Load event) {
        if (!(event.getLevel() instanceof final ServerLevel serverLevel)) {
            return;
        }

        final ServerSubLevelContainer container = SubLevelContainer.getContainer(serverLevel);
        if (container == null) {
            return;
        }

        container.addObserver(new ForceloadEverythingObserver(serverLevel, container));
        LOGGER.info("EEAAO: Watching sub-levels in {}", serverLevel.dimension().location());

        // Anything already present (e.g. sub-levels restored by Sable before we attached)
        if (isEnabled(serverLevel)) {
            applyToLoaded(serverLevel, container, true);
            startSweep(serverLevel, container, true);
        }
    }

    @SubscribeEvent
    public void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() instanceof final ServerLevel serverLevel) {
            SWEEPERS.remove(serverLevel.dimension());
        }
    }

    /** Drives the throttled holding-chunk sweep. */
    @SubscribeEvent
    public void onLevelTick(final LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof final ServerLevel serverLevel)) {
            return;
        }

        final HoldingSubLevelSweeper sweeper = SWEEPERS.get(serverLevel.dimension());
        if (sweeper == null) {
            return;
        }

        sweeper.tick();
        if (sweeper.isFinished()) {
            SWEEPERS.remove(serverLevel.dimension());
        }
    }

    /**
     * Queues a sweep of Sable's holding storage, replacing any sweep already running for
     * that level (so rapid gamerule flips do not stack).
     */
    private static void startSweep(final ServerLevel level, final ServerSubLevelContainer container, final boolean forcing) {
        SWEEPERS.put(level.dimension(), new HoldingSubLevelSweeper(level, container, forcing));
    }

    public static boolean isEnabled(final Level level) {
        if (EEAAOGameRules.RULE_FORCELOAD_ALL_SUBLEVELS == null) {
            return EEAAOGameRules.DEFAULT_FORCELOAD_ALL_SUBLEVELS;
        }
        return level.getGameRules().getBoolean(EEAAOGameRules.RULE_FORCELOAD_ALL_SUBLEVELS);
    }

    /** Called when ForceloadAllSublevels changes, so the toggle takes effect immediately. */
    public static void onToggle(final MinecraftServer server, final boolean enabled) {
        int total = 0;
        for (final ServerLevel level : server.getAllLevels()) {
            final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) {
                continue;
            }
            total += applyToLoaded(level, container, enabled);
            // Enabling wakes never-visited sub-levels; disabling releases their anchor chunks.
            startSweep(level, container, enabled);
        }
        LOGGER.info("EEAAO: {} - {} sub-level ticket(s) changed, sweeping holding storage.",
                enabled ? "Enabled" : "Disabled", total);
    }

    /**
     * Adds or removes our ticket on every currently loaded sub-level in a level.
     *
     * <p>Note this only reaches sub-levels that are loaded right now. Sable's selectors and
     * container list only ever expose loaded sub-levels; unloaded ones live in the holding
     * chunk map keyed by their anchor chunk. See the README for what that means.
     *
     * @return the number of tickets actually changed
     */
    private static int applyToLoaded(final ServerLevel level, final ServerSubLevelContainer container, final boolean enabled) {
        int changed = 0;
        // Copy first: adding a ticket can load dependent sub-levels and mutate the live list.
        for (final ServerSubLevel subLevel : List.copyOf(container.getAllSubLevels())) {
            final boolean didChange = enabled
                    ? ForceloadEverythingObserver.forceload(container, subLevel)
                    : ForceloadEverythingObserver.release(container, subLevel);
            if (didChange) {
                changed++;
            }
        }
        return changed;
    }
}
