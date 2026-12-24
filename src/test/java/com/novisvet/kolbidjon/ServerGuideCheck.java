package com.novisvet.kolbidjon;

import java.util.List;

public class ServerGuideCheck {

    public static void main(String[] args) {
        testAllMechanicsCovered();
        testKeywordAndAliasSearch();
        testNpcPromptInjectionAndBookPages();
        System.out.println("ServerGuideCheck PASSED!");
    }

    private static void testAllMechanicsCovered() {
        List<ServerGuideCatalog.Topic> topics = ServerGuideCatalog.allTopics();
        assertTrue(topics.size() >= 14, "Guide must cover at least 14 major mechanic categories");

        String[] requiredIds = {
                "cities", "assaults", "villagers", "economy", "silicon",
                "religions", "newyear", "winter", "bees", "crafts",
                "world", "limbo", "npcs", "commands"
        };
        for (String id : requiredIds) {
            ServerGuideCatalog.Topic t = ServerGuideCatalog.byId(id);
            assertTrue(t != null, "Missing required guide topic: " + id);
            assertTrue(t.title() != null && !t.title().isBlank(), "Topic title blank: " + id);
            assertTrue(t.lines().size() >= 4, "Topic must have detailed steps (>=4 lines): " + id);
            assertTrue(t.npcSummary() != null && !t.npcSummary().isBlank(), "Topic must have NPC summary: " + id);
            assertTrue(t.slot() >= 0 && t.slot() < 54, "Topic GUI slot valid: " + id);
        }
    }

    private static void testKeywordAndAliasSearch() {
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("фермер")), "фермер -> villagers");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("как настроить рыбака и станок")), "рыбак/станок -> villagers");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("кровать и двери жителей")), "кровать/двери -> villagers");
        assertEquals("assaults", idOf(ServerGuideCatalog.findTopic("штурм")), "штурм -> assaults");
        assertEquals("assaults", idOf(ServerGuideCatalog.findTopic("как подсветить врагов колоколом на налёте")), "колокол/налёт -> assaults");
        assertEquals("religions", idOf(ServerGuideCatalog.findTopic("доблесть до 1000")), "доблесть -> religions");
        assertEquals("silicon", idOf(ServerGuideCatalog.findTopic("дата-центр и голда")), "дата-центр -> silicon");
        assertEquals("newyear", idOf(ServerGuideCatalog.findTopic("дед мороз и ёлка")), "дед мороз -> newyear");
        assertEquals("bees", idOf(ServerGuideCatalog.findTopic("пасека и мёд")), "пасека -> bees");
        assertEquals("crafts", idOf(ServerGuideCatalog.findTopic("поводок на забор и кокаин")), "поводок/кокаин -> crafts");
        assertEquals("limbo", idOf(ServerGuideCatalog.findTopic("паркур и бедварс в лимбо")), "лимбо -> limbo");
        assertEquals("winter", idOf(ServerGuideCatalog.findTopic("холодно в броне и снеговики")), "климат/снеговики -> winter");
        assertEquals("economy", idOf(ServerGuideCatalog.findTopic("скупщик и карта межевания")), "скупщик -> economy");
        assertTrue(ServerGuideCatalog.findTopic("абракадабра12345") == null, "Unknown gibberish -> null");
    }

    private static void testNpcPromptInjectionAndBookPages() {
        String hint = ServerGuideCatalog.buildNpcKnowledgeSnippet("Тарик, как работает фермер и грядки?");
        assertTrue(hint != null && hint.contains("мотыг"), "NPC knowledge snippet includes farmer hoe instructions");

        List<String> pages = ServerGuideCatalog.buildEncyclopediaPages();
        assertTrue(pages.size() >= 10, "Encyclopedia book has >= 10 readable pages");
        for (String page : pages) {
            assertTrue(page.length() <= 256, "Book page must fit vanilla 256-char limit, got " + page.length());
        }
    }

    private static String idOf(ServerGuideCatalog.Topic t) {
        return t == null ? null : t.id();
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + " actual=" + actual);
        }
    }
}
