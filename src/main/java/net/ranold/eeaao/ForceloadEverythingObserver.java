package net.ranold.eeaao;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;

/**
 * Watches a level's sub-level container and gives every sub-level a permanent
 * force-loading ticket as it is added.
 *
 * <p>Sable's tickets are idempotent (one ticket per type+key per sub-level) and are
 * persisted in the world's saved data, so a sub-level ticketed once stays loaded
 * across restarts until the ticket is explicitly removed.
 */
public class ForceloadEverythingObserver implements SubLevelObserver {

    /**
     * Our own ticket type, keyed by {@link Unit} so there is exactly one EEAAO ticket
     * per sub-level. Distinct from Sable's COMMAND_FORCED so that turning this mod off
     * never removes tickets a player added by hand with /sable forceload.
     */
    public static final SubLevelLoadingTicketType<Unit> EEAAO_FORCED =
            SubLevelLoadingTicketType.create(ResourceLocation.fromNamespaceAndPath(EEAAO.MODID, "forced"), Unit.CODEC);

    private final ServerLevel level;
    private final ServerSubLevelContainer container;

    public ForceloadEverythingObserver(final ServerLevel level, final ServerSubLevelContainer container) {
        this.level = level;
        this.container = container;
    }

    @Override
    public void onSubLevelAdded(final SubLevel subLevel) {
        if (!(subLevel instanceof final ServerSubLevel serverSubLevel)) {
            return;
        }
        if (!EEAAO.isEnabled(this.level)) {
            return;
        }
        forceload(this.container, serverSubLevel);
    }

    /** @return true if a new ticket was added (false if one already existed). */
    public static boolean forceload(final ServerSubLevelContainer container, final ServerSubLevel subLevel) {
        return container.addForceLoadTicket(subLevel, EEAAO_FORCED, Unit.INSTANCE);
    }

    /** @return true if a ticket was actually removed. */
    public static boolean release(final ServerSubLevelContainer container, final ServerSubLevel subLevel) {
        return container.removeForceLoadTicket(subLevel, EEAAO_FORCED, Unit.INSTANCE);
    }
}
