package com.pratik.mitra;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Compares names by how they sound, so that a name spoken in one script finds the same name saved
 * in another, such as रमेश and Ramesh. Plain Java without Android, so test/NamesTest.java can run it.
 */
class Names {
    /** From this score on, two names in different scripts are taken to be the same. */
    static final double GOOD = 0.75;
    /** Names in the same script have fewer reasons to differ. */
    private static final double GOOD_SAME_SCRIPT = 0.85;

    // Indian scripts from U+0900 to U+0D7F are blocks of 128 characters with the same order of sounds.
    private static final String[] CONSONANTS = ("k kh g gh n ch chh j jh n t th d dh n t th d dh n n p ph b bh m y r r l l l v sh sh s h").split(" ");
    private static final Map<Integer, String> VOWELS = new HashMap<>();
    private static final Map<Character, String> SPECIAL = new HashMap<>();
    private static final Map<Character, String> URDU = new HashMap<>();
    // English words whose spelling is far from how they sound.
    private static final String[] ENGLISH = ("whatsapp vatsap youtube yutyub camera kemera chrome krom facebook fesbuk paytm petiem "
            + "phonepe fonpe google gugal gmail jimel photos fotos clock klok messages mesejes mummy mami daddy dadi").split(" ");
    private static final String[][] SOUNDS = {
            {"tch", "C"}, {"chh", "C"}, {"ch", "C"}, {"sh", "s"}, {"ph", "f"}, {"wh", "v"}, {"w", "v"}, {"th", "t"}, {"dh", "d"},
            {"bh", "b"}, {"gh", "g"}, {"kh", "k"}, {"jh", "j"}, {"zh", "l"}, {"z", "j"}, {"ck", "k"}, {"c", "k"}, {"q", "k"},
            {"x", "ks"}, {"ee", "i"}, {"oo", "u"}, {"ou", "u"}, {"y", "i"}, {"C", "c"}, {"vh", "v"}};

    static {
        String[] v = "a a a i i u u ri l e e e ai o o o au".split(" ");
        for (int i = 0; i < v.length; i++) VOWELS.put(0x04 + i, v[i]);
        String[] signs = "a i i u u ri ri e e e ai o o o au".split(" ");
        for (int i = 0; i < signs.length; i++) VOWELS.put(0x3E + i, signs[i]);
        VOWELS.put(0x72, "e");
        put(SPECIAL, "ৰ r ৱ v ୟ y ୱ v ৎ t ൺ n ൻ n ർ r ൽ l ൾ l ൿ k \u0A70 n");
        put(URDU, "ا a آ a ب b پ p ت t ٹ t ث s ج j چ ch ح h خ kh د d ڈ d ذ z ر r ڑ r ز z ژ z س s ش sh ص s ض z ط t ظ z ع a "
                + "غ gh ف f ق q ک k ك k گ g ل l م m ن n ں n و o ہ h ه h ھ h ی i ي i ے e ئ i ؤ o ۃ a ة a");
    }

    private static void put(Map<Character, String> into, String pairs) {
        String[] p = pairs.split(" ");
        for (int i = 0; i < p.length; i += 2) into.put(p[i].charAt(0), p[i + 1]);
    }

    private static boolean indian(char c) {
        return c >= 0x900 && c <= 0xD7F;
    }

    private static boolean urdu(char c) {
        return c >= 0x600 && c <= 0x6FF;
    }

    /** Writes Indian scripts with Latin letters. Everything else stays the same. */
    static String latin(String text) {
        String s = Normalizer.normalize(text, Normalizer.Form.NFC).replace("অ্যা", "এ").replaceAll("[\u200B-\u200F]", "");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int at = indian(c) ? c & 0x7F : -1;
            boolean consonant = at >= 0x15 && at <= 0x39 && !SPECIAL.containsKey(c) || "ৰৱୟୱ".indexOf(c) >= 0;
            if (consonant) {
                out.append(SPECIAL.containsKey(c) ? SPECIAL.get(c) : CONSONANTS[at - 0x15]);
                if (i + 1 < s.length() && indian(s.charAt(i + 1)) && (s.charAt(i + 1) & 0x7F) == 0x3C) i++; // dot below
                char next = i + 1 < s.length() ? s.charAt(i + 1) : ' ';
                int nextAt = indian(next) ? next & 0x7F : -1;
                if (nextAt == 0x4D) i++; // no vowel follows
                else if (nextAt >= 0x3E && nextAt <= 0x4C) continue; // its own vowel follows
                else if (nextAt >= 0 || c >= 0xB00) out.append('a'); // silent at the end of northern words
            } else if (URDU.containsKey(c)) out.append(URDU.get(c));
            else if (SPECIAL.containsKey(c)) out.append(SPECIAL.get(c));
            else if (at == -1) out.append(c);
            else if (VOWELS.containsKey(at)) out.append(VOWELS.get(at));
            else if (at == 1 || at == 2) out.append('n');
            else if (at >= 0x66 && at <= 0x6F) out.append(at - 0x66);
        }
        return out.toString();
    }

    /** Spells words the same way if they sound alike. */
    private static String sound(String text, boolean tamil, boolean urdu) {
        String s = latin(text).toLowerCase(Locale.ROOT);
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{Mn}", "").replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
        for (int i = 0; i < ENGLISH.length; i += 2) s = s.replace(ENGLISH[i], ENGLISH[i + 1]);
        s = s.replace("kya", "ke").replaceAll("(?<=[^aeiou ])ai", "e").replace("ae", "a").replace("hoya", "va");
        for (String[] r : SOUNDS) s = s.replace(r[0], r[1]);
        if (tamil) s = s.replace('g', 'k').replace('b', 'p').replace('d', 't').replace('c', 's'); // one letter in Tamil
        if (urdu) s = s.replaceAll("[aeiouvh]", ""); // Urdu leaves out most vowels
        return s.replaceAll("(\\p{L})\\1+", "$1").replaceAll("a\\b", "");
    }

    private static double alike(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int[] row = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int corner = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int swap = corner + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                corner = row[j];
                row[j] = Math.min(swap, Math.min(row[j], row[j - 1]) + 1);
            }
        }
        return 1 - row[b.length()] / (double) Math.max(a.length(), b.length());
    }

    /** 0 if the names are different, otherwise how alike they are, up to 1. */
    static double score(String wanted, String name) {
        boolean tamil = false, urdu = false, otherA = false, otherB = false, latinA = false, latinB = false;
        for (char c : (wanted + name).toCharArray()) {
            tamil |= c >= 0xB80 && c <= 0xBFF;
            urdu |= urdu(c);
        }
        for (char c : wanted.toCharArray()) { otherA |= indian(c) || urdu(c); latinA |= Character.isLetter(c) && c < 0x250; }
        for (char c : name.toCharArray()) { otherB |= indian(c) || urdu(c); latinB |= Character.isLetter(c) && c < 0x250; }
        String a = sound(wanted, tamil, urdu), b = sound(name, tamil, urdu);
        double best = alike(a.replace(" ", ""), b.replace(" ", ""));
        String[] want = a.split(" "), have = b.split(" ");
        double sum = 0;
        for (String w : want) {
            double top = 0;
            for (String h : have) top = Math.max(top, alike(w, h));
            sum += top;
        }
        best = Math.max(best, sum / want.length - (want.length < have.length ? 0.01 : 0)); // the full name wins
        boolean different = otherA && latinB || otherB && latinA;
        return best >= (different ? GOOD : GOOD_SAME_SCRIPT) ? best : 0;
    }
}
