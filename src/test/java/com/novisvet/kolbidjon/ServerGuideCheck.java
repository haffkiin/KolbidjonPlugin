package com.novisvet.kolbidjon;

import java.util.List;

public class ServerGuideCheck {

    public static void main(String[] args) {
        testAll28MechanicsAndAllFaithsCovered();
        testKeywordAndAliasSearch();
        testNpcPromptInjectionAndBookPages();
        System.out.println("ServerGuideCheck PASSED!");
    }

    private static void testAll28MechanicsAndAllFaithsCovered() {
        List<ServerGuideCatalog.Topic> topics = ServerGuideCatalog.allTopics();
        assertEquals(28, topics.size(), "Guide must cover all 28 detailed mechanic sections");
        assertEquals(2, ServerGuideCatalog.TOTAL_PAGES, "Guide has 2 GUI pages");

        String[] requiredIds = {
                "cities", "districts", "assaults", "villagers", "farmer", "merchant", "silicon",
                "secular", "islam", "shaitan", "christianity", "buddhism", "quickstart", "tips",
                "newyear", "dedmoroz", "winter", "bloodmoon", "bees", "customitems", "fences_cocaine",
                "structures", "secrets", "limbo", "npcs", "server_tech", "restart", "commands"
        };
        java.util.Set<String> usedPageSlots = new java.util.HashSet<>();
        for (String id : requiredIds) {
            ServerGuideCatalog.Topic t = ServerGuideCatalog.byId(id);
            assertTrue(t != null, "Missing required guide topic: " + id);
            assertTrue(t.page() == 1 || t.page() == 2, "Valid page 1 or 2 for " + id);
            assertTrue(t.title() != null && !t.title().isBlank(), "Topic title blank: " + id);
            assertTrue(t.lines().size() >= 6, "Topic must have >=6 detailed lines: " + id + " has " + t.lines().size());
            assertTrue(t.npcSummary() != null && !t.npcSummary().isBlank(), "Topic must have NPC summary: " + id);
            assertTrue(t.slot() >= 0 && t.slot() < 54, "Topic GUI slot valid: " + id);
            assertTrue(usedPageSlots.add(t.page() + ":" + t.slot()), "Duplicate page:slot on " + id);
        }
        assertEquals(14, ServerGuideCatalog.topicsForPage(1).size(), "Page 1 has 14 topics");
        assertEquals(14, ServerGuideCatalog.topicsForPage(2).size(), "Page 2 has 14 topics");
    }

    private static void testKeywordAndAliasSearch() {
        assertEquals("islam", idOf(ServerGuideCatalog.findTopic("ислам намаз рамадан")), "ислам -> islam");
        assertEquals("shaitan", idOf(ServerGuideCatalog.findTopic("тёмный путь шайтана и иблис")), "шайтан -> shaitan");
        assertEquals("christianity", idOf(ServerGuideCatalog.findTopic("православие крестик серафим")), "православие -> christianity");
        assertEquals("buddhism", idOf(ServerGuideCatalog.findTopic("буддизм карма медитация")), "буддизм -> buddhism");
        assertEquals("secular", idOf(ServerGuideCatalog.findTopic("светская доблесть до 1000")), "доблесть -> secular");
        assertEquals("farmer", idOf(ServerGuideCatalog.findTopic("фермер и рыбак")), "фермер -> farmer");
        assertEquals("assaults", idOf(ServerGuideCatalog.findTopic("штурм и колокол")), "штурм -> assaults");
        assertEquals("dedmoroz", idOf(ServerGuideCatalog.findTopic("живой дед мороз мешок")), "дед мороз -> dedmoroz");
        assertEquals("newyear", idOf(ServerGuideCatalog.findTopic("новогодняя ёлка размер")), "ёлка -> newyear");
        assertEquals("customitems", idOf(ServerGuideCatalog.findTopic("кастомные предметы крафты 16x16")), "предметы -> customitems");
        assertEquals("fences_cocaine", idOf(ServerGuideCatalog.findTopic("поводок на забор и кокаин")), "заборы/кокаин -> fences_cocaine");
        assertEquals("server_tech", idOf(ServerGuideCatalog.findTopic("голосовой чат моды voxy")), "моды/голос -> server_tech");
        assertEquals("server_tech", idOf(ServerGuideCatalog.findTopic("кастомная пластинка гимн города youtube")), "пластинки/гимн -> server_tech");
        assertEquals("restart", idOf(ServerGuideCatalog.findTopic("голосование rvote рестарт")), "рестарт -> restart");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("рост населения кровати плодятся жители")), "рост населения -> villagers");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("паспорт мигранты")), "паспорт мигранты -> villagers");
        assertEquals("cities", idOf(ServerGuideCatalog.findTopic("счастье города")), "счастье города -> cities");
        assertEquals("villagers", idOf(ServerGuideCatalog.findTopic("голод амбар")), "голод амбар -> villagers");
        assertTrue(ServerGuideCatalog.findTopic("абракадабра12345") == null, "Unknown gibberish -> null");
        ServerGuideCatalog.Topic villagers = ServerGuideCatalog.byId("villagers");
        assertTrue(villagers != null && villagers.lines().stream().anyMatch(l -> l.contains("Рост населения") && l.contains("чанкам")), "villagers must document city-wide bed growth");
        assertTrue(villagers != null && villagers.lines().stream().anyMatch(l -> l.contains("/city setbarn") && l.contains("сытост")), "villagers must document hunger and /city setbarn");
        assertTrue(villagers != null && villagers.lines().stream().anyMatch(l -> l.contains("/city passport") && l.contains("/city migrants")), "villagers must document passports and migration");
        ServerGuideCatalog.Topic cities = ServerGuideCatalog.byId("cities");
        assertTrue(cities != null && cities.lines().stream().anyMatch(l -> l.contains("/city happiness")), "cities must document /city happiness");
        ServerGuideCatalog.Topic assaults = ServerGuideCatalog.byId("assaults");
        assertTrue(assaults != null && assaults.lines().stream().anyMatch(l -> l.contains("снег")), "assaults must document snow-safe guards");
        ServerGuideCatalog.Topic tech = ServerGuideCatalog.byId("server_tech");
        assertTrue(tech != null && tech.lines().stream().anyMatch(l -> l.contains("/cd create remote")), "server_tech must document /cd create remote");
        assertTrue(tech != null && tech.lines().stream().anyMatch(l -> l.contains("/city anthem")), "server_tech must document /city anthem");
        ServerGuideCatalog.Topic cmds = ServerGuideCatalog.byId("commands");
        assertTrue(cmds != null && cmds.lines().stream().anyMatch(l -> l.contains("/cd")), "commands must list /cd");
        assertTrue(cmds != null && cmds.lines().stream().anyMatch(l -> l.contains("/city anthem")), "commands must list /city anthem");
        assertTrue(cmds != null && cmds.lines().stream().anyMatch(l -> l.contains("/city happiness") && l.contains("/city passport")), "commands must list /city happiness and /city passport");
    }

    private static void testNpcPromptInjectionAndBookPages() {
        String hint = ServerGuideCatalog.buildNpcKnowledgeSnippet("Тарик, расскажи про ислам и намаз?");
        assertTrue(hint != null && hint.contains("Намаз"), "NPC snippet includes Islam namaz details");

        List<String> pages = ServerGuideCatalog.buildEncyclopediaPages();
        assertEquals(29, pages.size(), "Encyclopedia book has 29 pages (cover + 28 topics)");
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
