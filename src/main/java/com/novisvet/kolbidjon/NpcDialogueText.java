package com.novisvet.kolbidjon;

import java.util.List;
import java.util.Locale;

final class NpcDialogueText {
    enum Address {
        KOLBIDJON("колбиджон"),
        PRIEST("отец серафим", "серафим", "священник", "батюшка"),
        ADVISOR("магистр тарик", "тарик", "магистр", "советник", "летописец"),
        APOSTATE("отступник иблиса", "отступник", "иблис");

        final List<String> names;
        Address(String... names) { this.names = List.of(names); }
    }

    static Address address(String message) {
        for (Address address : Address.values()) {
            for (String name : address.names) {
                if (isAddressed(message, name)) return address;
            }
        }
        return null;
    }

    static boolean isAddressed(String message, String name) {
        String lower = message.strip().toLowerCase(Locale.ROOT);
        String target = name.strip().toLowerCase(Locale.ROOT);
        if (target.isEmpty() || !lower.startsWith(target)) return false;
        String rest = lower.substring(target.length()).stripLeading();
        if (rest.isEmpty()) return true;
        char delimiter = rest.charAt(0);
        return (delimiter == ',' || delimiter == ':' || delimiter == '—' || delimiter == '-')
                && !rest.substring(1).isBlank();
    }

    static boolean hasDelimiter(String message) {
        return message.indexOf(',') >= 0 || message.indexOf(':') >= 0
                || message.indexOf('—') >= 0 || message.indexOf('-') >= 0;
    }

    static boolean exit(String message) {
        return switch (message.strip().toLowerCase(Locale.ROOT)) {
            case "пока", "хватит", "стоп", "выход" -> true;
            default -> false;
        };
    }

    static String clean(String message) {
        if (message == null) return "";
        String text = message.replaceAll("(?i)\\[\\[?[A-Z_]+\\]?\\]", "")
                .replaceAll("§.", "")
                .replace("**", "").replace("__", "").replace(String.valueOf((char) 96), "")
                .replaceAll("[\\p{Cc}\\p{Cf}\\s]+", " ")
                .strip();
        int n = text.codePointCount(0, text.length());
        return n > 400 ? text.substring(0, text.offsetByCodePoints(0, 397)) + "..." : text;
    }

    static String capQuestion(String question) {
        int length = question.codePointCount(0, question.length());
        return length > 260 ? question.substring(0, question.offsetByCodePoints(0, 260)) : question;
    }

    private NpcDialogueText() {}
}
