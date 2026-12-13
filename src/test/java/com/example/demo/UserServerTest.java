package com.example.demo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserServerTest {
    private UserServer server;
    private final HttpClient client = HttpClient.newHttpClient();
    @TempDir
    Path databaseDirectory;

    @BeforeEach
    void start() throws Exception {
        server = new UserServer(0, databaseUrl());
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    @Test
    void createReadUpdateAndDeleteUser() throws Exception {
        HttpResponse<String> created = request("POST", "/users", "name=Anita&email=anita%40example.com");
        assertEquals(201, created.statusCode());
        assertEquals("/users/1", created.headers().firstValue("Location").orElseThrow());
        assertTrue(request("GET", "/users", null).body().contains("name=Anita"));
        assertEquals(200, request("GET", "/users/1", null).statusCode());
        HttpResponse<String> updated = request("PATCH", "/users/1", "name=Anita+Rao&email=anita%40example.com");
        assertEquals(200, updated.statusCode());
        assertTrue(updated.body().contains("name=Anita Rao"));
        assertEquals(204, request("DELETE", "/users/1", null).statusCode());
        assertEquals(404, request("GET", "/users/1", null).statusCode());
    }

    @Test
    void rejectsMissingFieldsOnCreate() throws Exception {
        assertEquals(400, request("POST", "/users", "name=Anita").statusCode());
    }

    @Test
    void emailOnlyUpdateKeepsNameAndRejectsBlankEmail() throws Exception {
        request("POST", "/users", "name=Anita&email=anita%40example.com");
        HttpResponse<String> updated = request("PATCH", "/users/1", "email=new%40example.com");
        assertEquals(200, updated.statusCode());
        assertTrue(updated.body().contains("name=Anita"));
        assertEquals(400, request("PATCH", "/users/1", "email=").statusCode());
    }

    @Test
    void usersPersistWhenServerRestarts() throws Exception {
        request("POST", "/users", "name=Anita&email=anita%40example.com");
        server.stop();
        server = new UserServer(0, databaseUrl());
        server.start();
        assertTrue(request("GET", "/users/1", null).body().contains("email=anita@example.com"));
    }

    @Disabled("Enable when fixing the intentionally broken partial update")
    @Test
    void partialUpdateKeepsExistingEmail() throws Exception {
        request("POST", "/users", "name=Anita&email=anita%40example.com");
        HttpResponse<String> updated = request("PATCH", "/users/1", "name=Anita+Rao");
        assertEquals(200, updated.statusCode());
        assertTrue(updated.body().contains("email=anita@example.com"));
    }

    private HttpResponse<String> request(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/x-www-form-urlencoded")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String databaseUrl() {
        return "jdbc:h2:file:" + databaseDirectory.resolve("users").toAbsolutePath().toString().replace('\\', '/');
    }
}
