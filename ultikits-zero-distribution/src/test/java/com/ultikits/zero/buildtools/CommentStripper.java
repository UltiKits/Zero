package com.ultikits.zero.buildtools;

/**
 * Removes Java comments while keeping string and character literals intact and preserving line
 * numbers. Source rules run against the stripped text, so documentation that mentions a banned API
 * does not fail the gate.
 */
public final class CommentStripper {

    private CommentStripper() {}

    public static String strip(String source) {
        char[] out = source.toCharArray();
        int index = 0;
        while (index < source.length()) {
            char current = source.charAt(index);
            if (current == '/' && index + 1 < source.length() && source.charAt(index + 1) == '/') {
                while (index < source.length() && source.charAt(index) != '\n') {
                    out[index++] = ' ';
                }
            } else if (current == '/'
                    && index + 1 < source.length()
                    && source.charAt(index + 1) == '*') {
                out[index++] = ' ';
                out[index++] = ' ';
                while (index < source.length()) {
                    if (source.charAt(index) == '*'
                            && index + 1 < source.length()
                            && source.charAt(index + 1) == '/') {
                        out[index++] = ' ';
                        out[index++] = ' ';
                        break;
                    }
                    if (source.charAt(index) != '\n') {
                        out[index] = ' ';
                    }
                    index++;
                }
            } else if (current == '"' || current == '\'') {
                char quote = current;
                index++;
                while (index < source.length()) {
                    char literal = source.charAt(index);
                    if (literal == '\\') {
                        index += 2;
                        continue;
                    }
                    index++;
                    if (literal == quote) {
                        break;
                    }
                }
            } else {
                index++;
            }
        }
        return new String(out);
    }
}
