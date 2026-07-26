package net.ranold.eeaao;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelStorage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wakes sub-levels that no player has ever visited.
 *
 * <p>Sable only exposes sub-levels that are already loaded; unloaded ones live in its own
 * region storage under {@code <dimension>/sublevels/}, anchored to a "holding chunk". Sable
 * only notices them once that anchor chunk loads.
 *
 * <p>This sweeper reads that storage directly (no world chunks involved) to find every
 * anchor chunk, then vanilla-force-loads them. Sable's own {@code updateChunkStatus} ->
 * {@code processChanges} pipeline then wakes the sub-levels normally, and
 * {@link ForceloadEverythingObserver} tickets each one as it arrives. We never call any
 * of Sable's internal loading methods.
 *
 * <p>The scan is throttled across ticks: waking every ship in a large world at once would
 * stall the server hard.
 */
public class HoldingSubLevelSweeper {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** How many candidate chunk slots to probe per tick. */
    private static final int PROBES_PER_TICK = 128;

    /** Region files cover a 32x32 area of chunks, matching SubLevelRegionFile.SIDE_LENGTH. */
    private static final int REGION_SIDE = 32;

    /** {@code r.<x>.<z>.slvlr} - Sable's holding-chunk region files. */
    private static final Pattern REGION_FILE = Pattern.compile("^r\\.(-?\\d+)\\.(-?\\d+)\\.slvlr$");

    private final ServerLevel level;
    private final ServerSubLevelContainer container;
    private final Deque<ChunkPos> pending = new ArrayDeque<>();

    /** true = force-load anchors (wake), false = release them. */
    private final boolean forcing;

    private int anchorsChanged;
    private boolean finished;

    public HoldingSubLevelSweeper(final ServerLevel level, final ServerSubLevelContainer container, final boolean forcing) {
        this.level = level;
        this.container = container;
        this.forcing = forcing;
        this.enqueueCandidates();
    }

    public boolean isFinished() {
        return this.finished;
    }

    /**
     * Lists Sable's region files and queues every chunk slot they could contain. Probing a
     * slot is an index lookup in an already-open region file, so this is cheap per slot;
     * the queue just spreads that cost over time.
     */
    private void enqueueCandidates() {
        final Path dimensionFolder = DimensionType.getStorageFolder(
                this.level.dimension(), this.level.getServer().getWorldPath(LevelResource.ROOT));
        final File subLevelsFolder = dimensionFolder.resolve("sublevels").toFile();

        final File[] files = subLevelsFolder.listFiles();
        if (files == null) {
            this.finished = true;
            return;
        }

        int regions = 0;
        for (final File file : files) {
            final Matcher matcher = REGION_FILE.matcher(file.getName());
            if (!matcher.matches()) {
                continue;
            }

            final int regionX = Integer.parseInt(matcher.group(1));
            final int regionZ = Integer.parseInt(matcher.group(2));
            regions++;

            for (int localX = 0; localX < REGION_SIDE; localX++) {
                for (int localZ = 0; localZ < REGION_SIDE; localZ++) {
                    this.pending.add(new ChunkPos(regionX * REGION_SIDE + localX, regionZ * REGION_SIDE + localZ));
                }
            }
        }

        if (this.pending.isEmpty()) {
            this.finished = true;
            return;
        }

        LOGGER.info("EEAAO: Sweeping {} sub-level region file(s) in {} ({} chunk slots to probe)",
                regions, this.level.dimension().location(), this.pending.size());
    }

    /** Processes a slice of the queue. Call once per level tick until {@link #isFinished()}. */
    public void tick() {
        if (this.finished) {
            return;
        }

        final SubLevelStorage storage = this.container.getHoldingChunkMap().getStorage();

        for (int i = 0; i < PROBES_PER_TICK && !this.pending.isEmpty(); i++) {
            final ChunkPos chunkPos = this.pending.poll();

            final SubLevelHoldingChunk holdingChunk = storage.attemptLoadHoldingChunk(chunkPos);
            if (holdingChunk == null || holdingChunk.getSubLevelPointers().isEmpty()) {
                continue;
            }

            // Forcing the anchor chunk hands control back to Sable: it sees the chunk load and
            // wakes the sub-levels held there through its normal path.
            if (this.level.setChunkForced(chunkPos.x, chunkPos.z, this.forcing)) {
                this.anchorsChanged++;
            }
        }

        if (this.pending.isEmpty()) {
            this.finished = true;
            LOGGER.info("EEAAO: Sweep of {} complete - {} anchor chunk(s) {}.",
                    this.level.dimension().location(), this.anchorsChanged,
                    this.forcing ? "force-loaded" : "released");
        }
    }
}
