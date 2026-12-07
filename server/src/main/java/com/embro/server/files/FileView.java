package com.embro.server.files;

import com.embro.engine.analysis.Alert;
import com.embro.engine.analysis.CheckStatus;
import com.embro.engine.analysis.RunTimeSettings;
import com.embro.engine.analysis.Summary;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Everything the inspector screen needs about one file, except the stitches themselves
 * (those come as binary from {@code /api/files/{id}/stitches}).
 */
public record FileView(UUID id, String name, Instant uploadedAt, int sizeBytes,
                       Long profileId, String profileName, String fabric,
                       String result, long errors, long warnings, long passed,
                       Summary summary, RunTimeSettings speeds, int events,
                       List<Stop> stops, List<Alert> alerts, List<CheckStatus> statuses) {

    /**
     * One colour stop for the colour sequence list.
     *
     * @param index    0-based; shown as index + 1
     * @param color    thread colour "#RRGGBB"
     * @param name     thread name
     * @param guessed  true while the colour is the app's guess
     * @param sequin   true when this stop is on a sequin needle
     * @param empty    true when nothing is sewn in this stop
     */
    public record Stop(int index, String color, String name, boolean guessed, boolean sequin, boolean empty,
                       int stitches, int sequinDrops, int trims) {
    }
}
