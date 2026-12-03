package com.devscafe.citymustgrow.core.naming;

/** Positive integers as Roman numerals ("II", "XIV"). */
final class RomanNumerals {

    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private RomanNumerals() {
    }

    static String of(int number) {
        var result = new StringBuilder();
        int remaining = number;
        for (int i = 0; i < VALUES.length; i++) {
            result.append(SYMBOLS[i].repeat(remaining / VALUES[i]));
            remaining %= VALUES[i];
        }
        return result.toString();
    }
}
