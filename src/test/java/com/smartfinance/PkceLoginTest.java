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
import java.math.BigDecimal;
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

        String bearer = accessToken.group(1);
        assertEquals(200, get("/categories", bearer).statusCode());
        assertEquals(403, authorizedRequest("POST", "/categories", bearer, "{\"name\":\"New\"}").statusCode());
        assertEquals(403, authorizedRequest("PUT", "/categories/1", bearer, "{\"name\":\"New\"}").statusCode());
        assertEquals(403, authorizedRequest("DELETE", "/categories/1", bearer, "").statusCode());
        assertEquals(400, authorizedRequest("PUT", "/users/me", bearer,
                "{\"name\":\"PKCE test\",\"password\":\"bypass-password\"}").statusCode());
        assertEquals(400, authorizedRequest("PUT", "/users/me/password", bearer,
                "{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-password\"}").statusCode());
        assertEquals(204, authorizedRequest("PUT", "/users/me/password", bearer,
                "{\"currentPassword\":\"password123\",\"newPassword\":\"new-password\"}").statusCode());
        assertEquals(400, authorizedRequest("PUT", "/users/me/password", bearer,
                "{\"currentPassword\":\"password123\",\"newPassword\":\"other-password\"}").statusCode());
        assertEquals(204, authorizedRequest("PUT", "/users/me/password", bearer,
                "{\"currentPassword\":\"new-password\",\"newPassword\":\"other-password\"}").statusCode());
        HttpResponse<String> account = authorizedRequest("POST", "/accounts", bearer,
                "{\"bank\":\"Test bank\",\"balance\":100,\"accountType\":\"CHECKING\"}");
        assertEquals(201, account.statusCode(), account.body());
        Matcher accountId = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(account.body());
        assertTrue(accountId.find());
        String id = accountId.group(1);
        assertEquals(422, authorizedRequest("POST", "/accounts", bearer,
                "{\"bank\":\"Invalid\",\"balance\":-1,\"accountType\":\"CHECKING\"}").statusCode());
        HttpResponse<String> accountUpdate = authorizedRequest("PUT", "/accounts/" + id, bearer,
                "{\"bank\":\"Updated bank\",\"accountType\":\"SAVINGS\"}");
        assertEquals(200, accountUpdate.statusCode(), accountUpdate.body());
        assertTrue(accountUpdate.body().contains("Updated bank"));
        assertDecimal("100.00", get("/accounts/" + id, bearer).body(), "balance");
        String movementBody = "{\"description\":\"Test\",\"amount\":25,\"transactionDate\":\"2026-01-10T12:00:00Z\","
                + "\"transactionType\":\"EXPENSE\",\"accountId\":" + id
                + ",\"categoryId\":1,\"installments\":[]}";
        HttpResponse<String> created = authorizedRequest("POST", "/movements", bearer, movementBody);
        assertEquals(201, created.statusCode(), created.body());
        assertEquals("1", fieldNumber(created.body(), "categoryId"));
        assertEquals(404, authorizedRequest("POST", "/movements", bearer,
                movementBody.replace("\"categoryId\":1", "\"categoryId\":999999")).statusCode());
        assertEquals(422, authorizedRequest("POST", "/movements", bearer,
                movementBody.replace(",\"categoryId\":1", "")).statusCode());
        Matcher movementId = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(created.body());
        assertTrue(movementId.find());
        assertTrue(get("/accounts/" + id, bearer).body().matches("(?s).*\"balance\"\\s*:\\s*75\\.0.*"));
        String updatedBody = movementBody.replace("\"amount\":25", "\"amount\":30")
                .replace("\"categoryId\":1", "\"categoryId\":2");
        HttpResponse<String> updated = authorizedRequest("PUT", "/movements/" + movementId.group(1), bearer, updatedBody);
        assertEquals(200, updated.statusCode());
        assertEquals("2", fieldNumber(updated.body(), "categoryId"));
        assertTrue(get("/accounts/" + id, bearer).body().matches("(?s).*\"balance\"\\s*:\\s*70\\.0.*"));
        assertEquals(204, authorizedRequest("DELETE", "/movements/" + movementId.group(1), bearer, "").statusCode());
        assertTrue(get("/accounts/" + id, bearer).body().matches("(?s).*\"balance\"\\s*:\\s*100\\.0.*"));

        String installmentBody = "{\"description\":\"Installments\",\"amount\":50,\"transactionDate\":\"2026-01-10T12:00:00Z\","
                + "\"transactionType\":\"EXPENSE\",\"accountId\":" + id
                + ",\"categoryId\":1,"
                + "\"installments\":[{\"number\":1,\"dueDate\":\"2026-01-31\"},{\"number\":2,\"dueDate\":\"2026-02-28\"}]}";
        HttpResponse<String> installmentMovement = authorizedRequest("POST", "/movements", bearer, installmentBody);
        assertEquals(201, installmentMovement.statusCode(), installmentMovement.body());
        assertTrue(installmentMovement.body().contains("2026-02-28"));
        assertTrue(get("/accounts/" + id, bearer).body().matches("(?s).*\"balance\"\\s*:\\s*100\\.0.*"));

        // Decimal amounts must remain exact across balance reversals.
        String decimalMovement = "{\"description\":\"Cents\",\"amount\":0.30,\"transactionDate\":\"2026-01-10T12:00:00Z\","
                + "\"transactionType\":\"EXPENSE\",\"accountId\":" + id
                + ",\"categoryId\":1,\"installments\":[]}";
        HttpResponse<String> decimalCreated = authorizedRequest("POST", "/movements", bearer, decimalMovement);
        assertEquals(201, decimalCreated.statusCode(), decimalCreated.body());
        String decimalId = fieldNumber(decimalCreated.body(), "id");
        assertDecimal("99.70", get("/accounts/" + id, bearer).body(), "balance");
        String decimalUpdate = decimalMovement.replace("\"amount\":0.30", "\"amount\":0.35");
        HttpResponse<String> decimalUpdated = authorizedRequest("PUT", "/movements/" + decimalId, bearer, decimalUpdate);
        assertEquals(200, decimalUpdated.statusCode(), decimalUpdated.body());
        assertDecimal("99.65", get("/accounts/" + id, bearer).body(), "balance");
        assertEquals(204, authorizedRequest("DELETE", "/movements/" + decimalId, bearer, "").statusCode());
        assertDecimal("100.00", get("/accounts/" + id, bearer).body(), "balance");

        String invalidScale = decimalMovement.replace("\"amount\":0.30", "\"amount\":0.301");
        assertEquals(422, authorizedRequest("POST", "/movements", bearer, invalidScale).statusCode());
        assertEquals(422, authorizedRequest("POST", "/accounts", bearer,
                "{\"bank\":\"Invalid\",\"balance\":1.001,\"accountType\":\"CHECKING\"}").statusCode());

        String smallInstallments = "{\"description\":\"Remainder\",\"amount\":0.05,\"transactionDate\":\"2026-01-10T12:00:00Z\","
                + "\"transactionType\":\"EXPENSE\",\"accountId\":" + id
                + ",\"categoryId\":1,"
                + "\"installments\":[{\"number\":1,\"dueDate\":\"2026-01-31\"},{\"number\":2,\"dueDate\":\"2026-02-28\"},{\"number\":3,\"dueDate\":\"2026-03-31\"}]}";
        HttpResponse<String> smallCreated = authorizedRequest("POST", "/movements", bearer, smallInstallments);
        assertEquals(201, smallCreated.statusCode(), smallCreated.body());
        Matcher firstInstallment = Pattern.compile("\"id\"\\s*:\\s*(\\d+)\\s*,\\s*\"number\"\\s*:\\s*1\\s*,\\s*\"amount\"\\s*:\\s*0\\.01").matcher(smallCreated.body());
        assertTrue(firstInstallment.find(), smallCreated.body());
        Matcher otherAmounts = Pattern.compile("\"amount\"\\s*:\\s*0\\.02").matcher(smallCreated.body());
        assertTrue(otherAmounts.find(), smallCreated.body());
        assertTrue(otherAmounts.find(), smallCreated.body());
        assertDecimal("100.00", get("/accounts/" + id, bearer).body(), "balance");
        HttpResponse<String> payment = authorizedRequest("POST", "/payments", bearer,
                "{\"installmentId\":" + firstInstallment.group(1) + "}");
        assertEquals(201, payment.statusCode(), payment.body());
        assertDecimal("99.99", get("/accounts/" + id, bearer).body(), "balance");
        assertEquals(204, authorizedRequest("DELETE", "/payments/" + fieldNumber(payment.body(), "id"), bearer, "").statusCode());
        assertDecimal("100.00", get("/accounts/" + id, bearer).body(), "balance");
        String impossibleInstallments = smallInstallments.replace("\"amount\":0.05", "\"amount\":0.02");
        assertEquals(400, authorizedRequest("POST", "/movements", bearer, impossibleInstallments).statusCode());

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

    private HttpResponse<String> authorizedRequest(String method, String path, String token, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, method.equals("DELETE") ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create(path.startsWith("http") ? path : "http://localhost:" + port + path);
    }

    private static String fieldNumber(String body, String field) {
        Matcher matcher = Pattern.compile("\"" + field + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(body);
        assertTrue(matcher.find(), "Missing " + field + " in " + body);
        return matcher.group(1);
    }

    private static void assertDecimal(String expected, String body, String field) {
        assertEquals(0, new BigDecimal(expected).compareTo(new BigDecimal(fieldNumber(body, field))), body);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
