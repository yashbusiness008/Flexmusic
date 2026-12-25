/*
 * Adapted from NewPipe Extractor, TeamNewPipe and contributors.
 * GPL-3.0. See THIRD_PARTY_NOTICES.md for revision and license.
 * Standalone local text helper; no stream extraction.
 */
package com.flex.music.upstream;

public final class LocalText {
    private LocalText() {}

    public static String removeUTF8BOM(final String s) {
        String result = s;
        if (result.startsWith("\uFEFF")) {
            result = result.substring(1);
        }
        if (result.endsWith("\uFEFF")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
