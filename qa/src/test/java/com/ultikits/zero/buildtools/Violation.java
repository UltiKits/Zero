package com.ultikits.zero.buildtools;

/** A single rule violation found in the source tree. */
public record Violation(String rule, String file, int line, String detail) {

    @Override
    public String toString() {
        return file + ":" + line + " [" + rule + "] " + detail;
    }
}
