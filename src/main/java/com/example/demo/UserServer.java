package com.example.demo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.example.demo.UserRepository.User;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Collectors;

public final class UserServer {
    private static final System.Logger LOG = System.getLogger(UserServer.class.getName());
    private final UserRepository users;
    private final HttpServer server;

    public UserServer(int port, String databaseUrl) throws IOException, SQLException {
        users = new UserRepository(databaseUrl);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/users", this::handle);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public static void main(String[] args) throws IOException, SQLException {
        int port = args.length == 0 ? 8081 : Integer.parseInt(args[0]);
        String databaseUrl = args.length < 2 ? "jdbc:h2:file:./data/users" : args[1];
        new UserServer(port, databaseUrl).start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            route(exchange);
        } catch (IllegalArgumentException ex) {
            respond(exchange, 400, "Invalid request");
        } catch (SQLException | RuntimeException ex) {
            LOG.log(System.Logger.Level.ERROR, "Request failed", ex);
            respond(exchange, 500, "Internal server error");
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange) throws IOException, SQLException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        if (path.equals("/users") && method.equals("GET")) {
            String result = users.list().stream()
                    .map(this::format).collect(Collectors.joining("\n"));
            respond(exchange, 200, result);
            return;
        }
        if (path.equals("/users") && method.equals("POST")) {
            Map<String, String> fields = form(exchange);
            String name = required(fields, "name");
            String email = required(fields, "email");
            User user = users.create(name, email);
            exchange.getResponseHeaders().set("Location", "/users/" + user.id());
            respond(exchange, 201, format(user));
            return;
        }
        if (!path.matches("/users/[1-9][0-9]*")) {
            respond(exchange, 404, "Not found");
            return;
        }
        long id = Long.parseLong(path.substring("/users/".length()));
        User user = users.find(id).orElse(null);
        if (user == null) {
            respond(exchange, 404, "User not found");
        } else if (method.equals("GET")) {
            respond(exchange, 200, format(user));
        } else if (method.equals("PATCH")) {
            Map<String, String> fields = form(exchange);
           String name = fields.getOrDefault("name", user.name()).trim();
            String email = fields.getOrDefault("email", user.email()).trim(); // Add default value for email
            if (name.isBlank()) {
                throw new IllegalArgumentException("Name must not be blank");
            }
            User updated = new User(id, name, email);
            if (users.update(updated)) {
                respond(exchange, 200, format(updated));
            } else {
                respond(exchange, 404, "User not found");
            }
        } else if (method.equals("DELETE")) {
            if (users.delete(id)) {
                exchange.sendResponseHeaders(204, -1);
            } else {
                respond(exchange, 404, "User not found");
            }
        } else {
            respond(exchange, 405, "Method not allowed");
        }
    }

    private static Map<String, String> form(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return java.util.Arrays.stream(body.split("&"))
                .filter(part -> !part.isEmpty())
                .map(part -> part.split("=", 2))
                .collect(Collectors.toMap(
                        pair -> URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        pair -> URLDecoder.decode(pair.length == 2 ? pair[1] : "", StandardCharsets.UTF_8)));
    }

    private static String required(Map<String, String> fields, String key) {
        String value = fields.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + key);
        }
        return value.trim();
    }

    private String format(User user) {
        return "id=" + user.id() + "\nname=" + user.name() + "\nemail=" + user.email();
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
