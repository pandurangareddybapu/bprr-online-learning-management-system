package com.bprr.lms.shared.domain;

import java.text.Normalizer;
import java.util.Locale;

public final class Slugs {
    private Slugs() {}

    public static String slugify(String input) {
        String n = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String s = n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (s.length() > 120) s = s.substring(0, 120).replaceAll("-+$", "");
        return s.isEmpty() ? "item" : s;
    }
}
