package com.typer.football.internal.domain;

import java.util.Locale;

public final class SearchText {

    static final String FROM = "áàâäãåāăąćĉčċçďđðéèêëēĕėęěğĝġģĥħíìîïĩīĭįıĵķĺļľŀłńňñņóòôöõøōŏőŕřŗśšşșŝťţțŧúùûüũūŭůűųýÿŷźżž";
    static final String TO = "aaaaaaaaacccccdddeeeeeeeeegggghhiiiiiiiiijklllllnnnnooooooooorrrsssssttttuuuuuuuuuuyyyzzz";

    private SearchText() {
    }

    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.strip().toLowerCase(Locale.ROOT);
        StringBuilder folded = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            int at = FROM.indexOf(c);
            folded.append(at < 0 ? c : TO.charAt(at));
        }
        return folded.toString();
    }
}
