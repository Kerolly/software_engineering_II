package com.ttvz.kodeling.problems.dto;

/** {@code xpIfSolved} is before the daily cap, and 0 once the problem is solved. */
public record HintResponse(int position, String text, int xpIfSolved) {
}
