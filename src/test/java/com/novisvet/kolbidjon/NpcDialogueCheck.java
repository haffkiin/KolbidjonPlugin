package com.novisvet.kolbidjon;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class NpcDialogueCheck {
    private static final String VALID = "{\"choices\":[{\"message\":{\"content\":\"§cПривет, **путник**! [[INITIATE]]\"}}]}";

    private static void require(boolean valid, String problem) {
        if (!valid) throw new AssertionError(problem);
    }

    private static void pureChecks() {
        require(NpcDialogueText.address(" Серафим, как тут Тарик? ") == NpcDialogueText.Address.PRIEST, "first explicit address");
        require(NpcDialogueText.address("Магистр Тарик: где обоз?") == NpcDialogueText.Address.ADVISOR, "title as address");
        require(NpcDialogueText.address("Отступник Иблиса — откуда ты?") == NpcDialogueText.Address.APOSTATE, "em dash");
        require(NpcDialogueText.address("Пойдём к Колбиджону") == null, "casual mention is not a request");
        require(NpcDialogueText.address("Серафимов день") == null, "address must match a whole name");
        require(NpcDialogueText.isAddressed("Юсуф, привет", "Юсуф") && !NpcDialogueText.isAddressed("Как там Юсуф?", "Юсуф"), "citizen address");
        require(NpcDialogueText.exit(" ПОКА ") && !NpcDialogueText.exit("пока не знаю"), "explicit exit only");
        require("Привет, путник!".equals(NpcDialogueTransport.content(VALID)), "AI markup is removed from text");
        for (String bad : List.of(
                "{'choices':[{'message':{'content':'not JSON'}}]}",
                VALID + " trailing",
                "{\"choices\":[{\"message\":{\"content\":\"unterminated",
                "{\"content\":\"unrelated\"}",
                "{\"choices\":[]}",
                "{\"choices\":[{\"message\":{\"content\":12}}]}",
                "{\"choices\":[{\"message\":{\"content\":\"[[INITIATE]]\"}}]}",
                "{\"choices\":[{\"message\":{\"content\":null}}]}")) {
            require(NpcDialogueTransport.content(bad) == null, "must reject invalid or empty provider content");
        }
        require(NpcDialogueText.capQuestion("🧭".repeat(300)).codePointCount(0, 520) == 260, "do not split a surrogate pair");
        require(NpcDialogueText.clean("🧭".repeat(500)).endsWith("..."), "cap long replies");
        require("https".equals(NpcDialogueTransport.endpoint("https://example.test/a").getScheme()), "HTTPS provider");
        require("127.0.0.1".equals(NpcDialogueTransport.endpoint("http://127.0.0.1:31025/test").getHost()), "loopback testing");
        for (String bad : List.of("http://example.test/a", "file:///test", "https://u:p@example.test/a", "https://example.test/a#fragment")) {
            try {
                NpcDialogueTransport.endpoint(bad);
                throw new AssertionError("must reject insecure or ambiguous endpoint");
            } catch (IllegalArgumentException expected) {}
        }
    }

    private static void loopbackChecks() throws Exception {
        var fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var redirected = new AtomicInteger();
        fake.createContext("/ok", exchange -> {
            String request = new String(exchange.getRequestBody().readNBytes(65536), StandardCharsets.UTF_8);
            boolean valid = "POST".equals(exchange.getRequestMethod())
                    && "Bearer fixture-key".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    && request.contains("Проверка") && request.contains("фиктивная история")
                    && exchange.getRequestHeaders().getFirst("x-opencode-session").matches("kolbidjon-[0-9a-f-]{36}");
            send(exchange, valid ? 200 : 400, valid ? VALID : "");
        });
        fake.createContext("/bad", exchange -> send(exchange, 200, "{\"choices\":[]"));
        fake.createContext("/http", exchange -> send(exchange, 429, "{\"error\":\"not displayed\"}"));
        fake.createContext("/slow", exchange -> {
            try { Thread.sleep(4000); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            send(exchange, 200, VALID);
        });
        fake.createContext("/large", exchange -> send(exchange, 200, "x".repeat(200_000)));
        fake.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().set("Location", "/target");
            send(exchange, 302, "");
        });
        fake.createContext("/target", exchange -> {
            redirected.incrementAndGet();
            send(exchange, 200, VALID);
        });
        try (var threads = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            fake.setExecutor(threads);
            fake.start();
            try {
                var transport = new NpcDialogueTransport();
                var base = "http://127.0.0.1:" + fake.getAddress().getPort();
                var ok = request(transport, base + "/ok");
                require(ok.status() == NpcDialogueTransport.Status.OK && "Привет, путник!".equals(ok.text()), "request body and response fixture");
                require(request(transport, base + "/bad").status() == NpcDialogueTransport.Status.EMPTY, "malformed JSON");
                var rejected = request(transport, base + "/http");
                require(rejected.status() == NpcDialogueTransport.Status.HTTP && rejected.httpStatus() == 429 && rejected.text() == null, "HTTP error");
                require(request(transport, base + "/large").status() == NpcDialogueTransport.Status.UNAVAILABLE, "size limit");
                require(request(transport, base + "/slow").status() == NpcDialogueTransport.Status.UNAVAILABLE, "timeout");
                require(request(transport, base + "/redirect").httpStatus() == 302 && redirected.get() == 0, "don't redirect auth");
                require(request(transport, base + "/ok").status() == NpcDialogueTransport.Status.OK, "next request still works");
                System.out.println("PASS: loopback NPC transport, fake auth, HTTP error, malformed JSON, size, timeout and redirect");
            } finally { fake.stop(0); }
        }
    }

    private static NpcDialogueTransport.Result request(NpcDialogueTransport transport, String endpoint) throws Exception {
        return transport.ask(endpoint, "fixture-key", 2, "fixture-model", "Система",
                List.of(new NpcDialogueTransport.Turn("user", "фиктивная история")), "Проверка", 120).get(6, TimeUnit.SECONDS);
    }

    private static void send(HttpExchange exchange, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        try (exchange) {
            exchange.sendResponseHeaders(code, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    public static void main(String[] args) throws Exception {
        pureChecks();
        System.out.println("PASS: explicit NPC addresses, safe reply formatting, strict JSON and endpoint checks");
        if (args.length == 1 && "--loopback".equals(args[0])) loopbackChecks();
    }
}
