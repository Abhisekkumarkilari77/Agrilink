package com.agrilink;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Someone who types the backend's address into a browser belongs on the website. */
class BrowserVisitTest extends ApiTestBase {

    private HttpResponse<String> get(String path, String accept) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                        .header("Accept", accept).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aBrowserIsSentToTheWebsite() throws Exception {
        HttpResponse<String> reply = get("/", "text/html,application/xhtml+xml,*/*;q=0.8");
        assertEquals(302, reply.statusCode(), reply.body());
        assertEquals("http://localhost:5173", reply.headers().firstValue("Location").orElse(null));
    }

    @Test
    void theWebsitesOwnCallsStillGetAnUnauthorizedReply() throws Exception {
        HttpResponse<String> reply = get("/orders/x", "application/json, text/plain, */*");
        assertEquals(401, reply.statusCode());
        assertTrue(reply.body().contains("\"success\":false"), reply.body());
    }
}
