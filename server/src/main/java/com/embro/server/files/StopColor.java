package com.embro.server.files;

/**
 * The thread of one colour stop.
 *
 * @param color   colour as "#RRGGBB"
 * @param name    thread name, e.g. "Gold 1012"
 * @param guessed true while the app is still using its own guess (spec: guessed colours are marked)
 */
public record StopColor(String color, String name, boolean guessed) {

    /** Colours the app guesses for stops the user hasn't set, in order. */
    static final String[] PALETTE = {
            "#C89B3C", "#2F6B35", "#E07A2E", "#D9628F", "#2F55A4", "#8A3B2E",
            "#5FA8A1", "#7B4FA0", "#D4C26A", "#3D3D3D", "#B0B5BC", "#A8452F"};

    static StopColor guess(int stop) {
        return new StopColor(PALETTE[stop % PALETTE.length], "Colour " + (stop + 1), true);
    }

    void validate() {
        if (color == null || !color.matches("#[0-9A-Fa-f]{6}")) {
            throw new IllegalArgumentException("Thread colour must look like #C89B3C.");
        }
        if (name == null || name.isBlank() || name.length() > 60) {
            throw new IllegalArgumentException("Give each thread a name of up to 60 characters.");
        }
    }
}
