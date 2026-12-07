package com.embro.engine.analysis;

/** The checks of spec section "Checks and alerts", in spec order. */
public enum CheckId {
    C1("File reads cleanly"),
    C2("Header matches content"),
    C3("Design width vs head interval"),
    C4("Design size vs frame travel"),
    C5("Colours vs free needles"),
    C6("Very short stitches"),
    C7("Long stitches"),
    C8("Needle hits in any 1 mm circle"),
    C9("Untrimmed jumps"),
    C10("Tie-in and tie-off at trims"),
    C11("Colour stops"),
    C12("Wide satin columns");

    private final String title;

    CheckId(String title) {
        this.title = title;
    }

    /** Short name shown in the passed-checks list. */
    public String title() {
        return title;
    }
}
