package com.akmadnudin.gateway;

import java.util.regex.Pattern;

final class Guard {
    private Guard() {}

    private static final Pattern EMAIL =
            Pattern.compile(
                    "[A-Za-z0-9_+%'-]+(?:[.][A-Za-z0-9_+%'-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?[.])+[a-zA-Z]{2,63}");

    static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Invalid input");
    }

    static String label(String input, int max) {
        require(
                input != null
                        && input.length() <= max
                        && input.codePoints().noneMatch(Character::isISOControl));
        return input.strip();
    }

    static String required(String input, int max) {
        String value = label(input, max);
        require(!value.isEmpty());
        return value;
    }

    static String email(String input) {
        require(
                input != null
                        && input.length() <= 254
                        && input.indexOf('@') <= 64
                        && EMAIL.matcher(input).matches());
        return input;
    }
}
