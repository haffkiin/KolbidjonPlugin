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
        assertTrue(topics.size() >= 21, "Guide must cover at least 21 detailed mechanic sections, got " + topics.size());

        String[] requiredIds = {
                "cities", "districts", "assaults", "villagers", "farmer", "merchant", "silicon",
                "secular", "faiths", "newyear", "winter", "bloodmoon", "bees", "crafts",
                "structures", "secrets", "limbo", "npcs", "quickstart", "tips", "commands"
        };
        java.util.Set<Integer> usedSlots = new java.util.HashSet<>();
        for (String id : requiredIds) {
            ServerGuideCatalog.Topic t = ServerGuideCatalog.byId(id);
            assertTrue(t != null, "Missing required guide topic: " + id);
            assertTrue(t.title() != null && !t.title().isBlank(), "Topic title blank: " + id);
            assertTrue(t.lines().size() >= 6, "Topic must have rich detailed steps (>=6 lines): " + id + " has " + t.lines().size());
            assertTrue(t.npcSummary() != null && !t.npcSummary().isBlank(), "Topic must have NPC summary: " + id);
            assertTrue(t.slot() >= 0 && t.slot() < 54, "Topic GUI slot valid: " + id);
            assertTrue(usedSlots.add(t.slot()), "Duplicate GUI slot " + t.slot() + " on topic " + id);
        }
    }

    private static void testKeywordAndAliasSearch() {
        assertEquals("farmer", idOf(ServerGuideCatalog.findTopic("фермер")), "фермер -> farmer");
        assertEquals("farmer", idOf(ServerGuideCatalog.findTopic("как настроить рыбака и бочку")), "рыбак -> farmer");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("все 13 профессий и станок")), "профессии -> villagers");
        assertEquals("districts", idOf(ServerGuideCatalog.findTopic("районы и карта межевания")), "районы/карта -> districts");
        assertEquals("assaults", idOf(ServerGuideCatalog.findTopic("штурм и колокол подсветки")), "штурм -> assaults");
        assertEquals("secular", idOf(ServerGuideCatalog.findTopic("светская доблесть до 1000")), "доблесть -> secular");
        assertEquals("faiths", idOf(ServerGuideCatalog.findTopic("ислам намаз православие буддизм")), "религии -> faiths");
        assertEquals("silicon", idOf(ServerGuideCatalog.findTopic("дата-центр и голда")), "дата-центр -> silicon");
        assertEquals("newyear", idOf(ServerGuideCatalog.findTopic("дед мороз и ёлка")), "дед мороз -> newyear");
        assertEquals("winter", idOf(ServerGuideCatalog.findTopic("холодно в броне и снеговики")), "климат/снеговики -> winter");
        assertEquals("bloodmoon", idOf(ServerGuideCatalog.findTopic("кровавая луна и умный ии")), "луна -> bloodmoon");
        assertEquals("bees", idOf(ServerGuideCatalog.findTopic("пасека и мёд")), "пасека -> bees");
        assertEquals("crafts", idOf(ServerGuideCatalog.findTopic("поводок на забор и кокаин")), "поводок/кокаин -> crafts");
        assertEquals("structures", idOf(ServerGuideCatalog.findTopic("караван-сарай и кузница")), "структуры -> structures");
        assertEquals("secrets", idOf(ServerGuideCatalog.findTopic("свитки загадок и звездопад")), "тайны -> secrets");
        assertEquals("limbo", idOf(ServerGuideCatalog.findTopic("паркур и бедварс в лимбо")), "лимбо -> limbo");
        assertEquals("quickstart", idOf(ServerGuideCatalog.findTopic("с чего начать новичку")), "новичок -> quickstart");
        assertEquals("merchant", idOf(ServerGuideCatalog.findTopic("городской скупщик и рынок")), "скупщик -> merchant");
        assertTrue(ServerGuideCatalog.findTopic("абракадабра12345") == null, "Unknown gibberish -> null");
    }

    private static void testNpcPromptInjectionAndBookPages() {
        String hint = ServerGuideCatalog.buildNpcKnowledgeSnippet("Тарик, как работает фермер и грядки?");
        assertTrue(hint != null && hint.contains("мотыг"), "NPC knowledge snippet includes farmer hoe instructions");

        List<String> pages = ServerGuideCatalog.buildEncyclopediaPages();
        assertTrue(pages.size() >= 22, "Encyclopedia book has >= 22 readable pages (cover + 21 topics)");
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
