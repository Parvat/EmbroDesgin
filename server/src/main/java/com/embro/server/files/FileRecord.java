package com.embro.server.files;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One saved file as stored in the database.
 *
 * @param stopColors  colours the user set, or null when none were set yet
 * @param sequinStops 0-based colour stops on a sequin needle
 */
public record FileRecord(UUID id, String name, String originalName, String storedPath, int sizeBytes,
                         Instant uploadedAt, Long profileId, String fabric,
                         List<StopColor> stopColors, List<Integer> sequinStops,
                         String result, int stitches, double widthMm, double heightMm, int errors, int warnings) {

    /** Row for the files list. */
    public record ListItem(UUID id, String name, Instant uploadedAt, String result, int stitches,
                           double widthMm, double heightMm, int errors, int warnings) {
    }

    ListItem listItem() {
        return new ListItem(id, name, uploadedAt, result, stitches, widthMm, heightMm, errors, warnings);
    }
}
