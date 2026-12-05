package com.smartfinance;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:pkcetest;DB_CLOSE_DELAY=-1")
class PkceLoginTest {
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    private static final String CALLBACK = "http://localhost:4200/auth/callback";

    @Test
    void directLoginReturnsToFrontend() throws Exception {
        String email = "direct-" + UUID.randomUUID() + "@example.com";
        assertEquals(201, request("/users", "application/json",
                "{\"name\":\"Direct login\",\"email\":\"" + email + "\",\"password\":\"password123\"}").statusCode());
        HttpResponse<String> loginPage = get("/login", null);
        Matcher csrf = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(loginPage.body());
        assertTrue(csrf.find());
        HttpResponse<String> login = request("/login", "application/x-www-form-urlencoded",
                "username=" + encode(email) + "&password=password123&_csrf=" + encode(csrf.group(1)));
        assertEquals(302, login.statusCode());
        assertEquals("http://localhost:4200/", login.headers().firstValue("location").orElseThrow());
    }

    @Test
    void publicClientCanLoginAndAccessOnlyItsMovements() throws Exception {
        String email = "pkce-" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> registration = request("/users", "application/json",
                "{\"name\":\"PKCE test\",\"email\":\"" + email + "\",\"password\":\"password123\"}");
        assertEquals(201, registration.statusCode());

        String verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~";
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String authorize = "/oauth2/authorize?response_type=code&client_id=smartfinance-angular&redirect_uri="
                + encode(CALLBACK) + "&scope=read%20write&state=expected-state&code_challenge=" + challenge
                + "&code_challenge_method=S256";
        HttpResponse<String> initial = get(authorize, null);
        assertEquals(302, initial.statusCode());
        assertTrue(initial.headers().firstValue("location").orElseThrow().contains("/login"), initial.headers().toString());

        HttpResponse<String> loginPage = get("/login", null);
        HttpResponse<String> loginStyles = get("/default-ui.css", null);
        assertEquals(200, loginStyles.statusCode(), "The login stylesheet must be available before authentication");
        assertTrue(loginStyles.headers().firstValue("content-type").orElse("").contains("text/css"));
        Matcher csrf = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(loginPage.body());
        assertTrue(csrf.find(), "CSRF field should be present in the login form");
        HttpResponse<String> login = request("/login", "application/x-www-form-urlencoded",
                "username=" + encode(email) + "&password=password123&_csrf=" + encode(csrf.group(1)));
        assertEquals(302, login.statusCode());
        HttpResponse<String> authorized = get(login.headers().firstValue("location").orElseThrow(), null);
        assertEquals(302, authorized.statusCode());
        String redirect = authorized.headers().firstValue("location").orElseThrow();
        assertTrue(redirect.startsWith(CALLBACK + "?"));
        assertTrue(redirect.contains("state=expected-state"));
        Matcher code = Pattern.compile("[?&]code=([^&]+)").matcher(redirect);
        assertTrue(code.find());

        HttpResponse<String> token = request("/oauth2/token", "application/x-www-form-urlencoded",
                "grant_type=authorization_code&client_id=smartfinance-angular&redirect_uri=" + encode(CALLBACK)
                        + "&code=" + code.group(1) + "&code_verifier=" + encode(verifier));
        assertEquals(200, token.statusCode(), token.body());
        assertEquals("http://localhost:4200", token.headers().firstValue("access-control-allow-origin").orElse(null));
        Matcher accessToken = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"").matcher(token.body());
        assertTrue(accessToken.find());
        HttpResponse<String> movements = get("/movements", accessToken.group(1));
        assertEquals(200, movements.statusCode(), movements.body());
        assertEquals("[]", movements.body());

        HttpResponse<String> logoutPage = get("/logout", null);
        assertEquals(200, logoutPage.statusCode());
        Matcher logoutCsrf = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(logoutPage.body());
        assertTrue(logoutCsrf.find(), "Logout confirmation must include CSRF protection");
        assertEquals(403, request("/logout", "application/x-www-form-urlencoded", "").statusCode());
        HttpResponse<String> logout = request("/logout", "application/x-www-form-urlencoded", "_csrf=" + encode(logoutCsrf.group(1)));
        assertEquals(302, logout.statusCode());
        assertEquals("http://localhost:4200/", logout.headers().firstValue("location").orElseThrow());
        HttpResponse<String> afterLogout = get(authorize, null);
        assertEquals(302, afterLogout.statusCode());
        assertTrue(afterLogout.headers().firstValue("location").orElseThrow().contains("/login"));
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> request(String path, String contentType, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", contentType)
                .header("Origin", "http://localhost:4200")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create(path.startsWith("http") ? path : "http://localhost:" + port + path);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
