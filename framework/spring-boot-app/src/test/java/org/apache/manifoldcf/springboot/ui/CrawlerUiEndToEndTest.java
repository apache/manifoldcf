/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.manifoldcf.springboot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Target-agnostic end-to-end UI test suite for Apache ManifoldCF Crawler-UI.
 * Works identically against both the legacy WAR (e.g. {@code -Dmcf.ui.baseUrl=http://localhost:8345/mcf-crawler-ui})
 * and the new Spring Boot executable WAR (e.g. {@code -Dmcf.ui.baseUrl=http://localhost:8345}).
 *
 * <p>Run with:
 * <pre>
 * mvn -pl framework/spring-boot-app test -Dtest=CrawlerUiEndToEndTest -Dmcf.ui.baseUrl=http://localhost:8345
 * </pre>
 */
@EnabledIfSystemProperty(named = "mcf.ui.baseUrl", matches = "https?://.+")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CrawlerUiEndToEndTest {

  private static final Pattern CSRF_META_PATTERN =
      Pattern.compile("<meta\\s+name=\"mcf-token\"\\s+content=\"([^\"]+)\"");

  private static String baseUrl;
  private static String username;
  private static String password;
  private static CookieManager cookieManager;
  private static HttpClient client;
  private static String csrfToken;
  private static String outputConnName;
  private static String repoConnName;

  @BeforeAll
  static void setUp() {
    baseUrl = System.getProperty("mcf.ui.baseUrl").replaceAll("/+$", "");
    username = System.getProperty("mcf.ui.username", "admin");
    password = System.getProperty("mcf.ui.password", "admin");
    cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    client = HttpClient.newBuilder()
        .cookieHandler(cookieManager)
        .followRedirects(HttpClient.Redirect.NEVER)
        .connectTimeout(Duration.ofSeconds(10))
        .build();
    final String suffix = UUID.randomUUID().toString().substring(0, 8);
    outputConnName = "UiTestOut_" + suffix;
    repoConnName = "UiTestRepo_" + suffix;
  }

  @Test
  @Order(1)
  void unauthenticatedRequestsRedirectToLogin() throws Exception {
    for (final String path : List.of("/index.jsp", "/listconnections.jsp", "/listjobs.jsp")) {
      final HttpResponse<String> resp = get(path);
      assertEquals(302, resp.statusCode(), "Expected redirect to login for " + path);
      assertTrue(resp.headers().firstValue("Location").orElse("").contains("login.jsp"),
          "Expected login.jsp redirect for " + path);
    }

    final HttpResponse<String> execResp = postForm("/execute.jsp", Map.of("type", "connection", "op", "Delete"), Map.of());
    assertEquals(302, execResp.statusCode(), "Unauthenticated execute.jsp must redirect to login");
  }

  @Test
  @Order(2)
  void invalidLoginFailsAndOpenRedirectIsBlocked() throws Exception {
    final HttpResponse<String> badLogin = postForm("/setupAdminProfile.jsp",
        Map.of("userID", username, "password", "wrong-password-xyz"), Map.of());
    assertEquals(302, badLogin.statusCode());
    assertTrue(badLogin.headers().firstValue("Location").orElse("").contains("loginfailed=true"));

    // Verify open redirect in nextUrl is blocked even with valid credentials
    final HttpResponse<String> openRedirect = postForm("/setupAdminProfile.jsp?nextUrl=https://evil.example/phish",
        Map.of("userID", username, "password", password), Map.of());
    assertEquals(302, openRedirect.statusCode());
    final String location = openRedirect.headers().firstValue("Location").orElse("");
    assertFalse(location.contains("evil.example"), "Open redirect must be rejected, got: " + location);

    // Log back out so the main login test starts clean
    get("/logout.jsp");
  }

  @Test
  @Order(3)
  void loginRotatesSessionCookieAndExposesCsrfToken() throws Exception {
    final HttpResponse<String> loginPage = get("/login.jsp");
    assertEquals(200, loginPage.statusCode());
    final String preLoginSessionId = currentSessionId();
    assertNotNull(preLoginSessionId, "Expected JSESSIONID before login");

    final HttpResponse<String> loginResp = postForm("/setupAdminProfile.jsp",
        Map.of("userID", username, "password", password), Map.of());
    assertEquals(302, loginResp.statusCode(), "Login should redirect to index.jsp");
    assertTrue(loginResp.headers().firstValue("Location").orElse("").contains("index.jsp"));

    final String setCookie = loginResp.headers().allValues("Set-Cookie").toString();
    assertTrue(setCookie.contains("HttpOnly"), "Session cookie must be HttpOnly: " + setCookie);
    assertTrue(setCookie.toLowerCase().contains("samesite=lax"), "Session cookie must set SameSite=Lax: " + setCookie);

    final String postLoginSessionId = currentSessionId();
    assertNotNull(postLoginSessionId);
    assertNotEquals(preLoginSessionId, postLoginSessionId, "Session ID must rotate upon login");

    final HttpResponse<String> indexResp = get("/index.jsp");
    assertEquals(200, indexResp.statusCode());
    final Matcher m = CSRF_META_PATTERN.matcher(indexResp.body());
    assertTrue(m.find(), "index.jsp must expose per-session CSRF meta tag 'mcf-token'");
    csrfToken = m.group(1);
    assertFalse(csrfToken.isBlank());
  }

  @Test
  @Order(4)
  void staticAssetsAndAllAdminViewsRenderWithoutErrors() throws Exception {
    for (final String asset : List.of("/css/style.css", "/javascript/mcf.js", "/ManifoldCF-logo.png")) {
      final HttpResponse<String> resp = get(asset);
      assertEquals(200, resp.statusCode(), "Static asset failed: " + asset);
    }

    final List<String> views = List.of(
        "/listoutputs.jsp",
        "/listtransformations.jsp",
        "/listgroups.jsp",
        "/listauthorities.jsp",
        "/listmappers.jsp",
        "/listconnections.jsp",
        "/listnotifications.jsp",
        "/listjobs.jsp",
        "/showjobstatus.jsp",
        "/documentstatus.jsp",
        "/queuestatus.jsp",
        "/simplereport.jsp");
    for (final String view : views) {
      final HttpResponse<String> resp = get(view);
      assertEquals(200, resp.statusCode(), "Admin view returned non-200: " + view);
    }
  }

  @Test
  @Order(5)
  void csrfAndMethodProtectionsEnforcedOnExecuteJsp() throws Exception {
    // GET on execute.jsp -> 405
    final HttpResponse<String> getExec = get("/execute.jsp?type=connection&op=Delete&connname=foo");
    assertEquals(405, getExec.statusCode(), "GET on execute.jsp must return 405");

    // POST without token -> 403
    final HttpResponse<String> noToken = postForm("/execute.jsp",
        Map.of("type", "connection", "op", "Delete", "connname", "nonexistent"), Map.of());
    assertEquals(403, noToken.statusCode(), "POST without CSRF token must return 403");

    // POST with invalid token -> 403
    final HttpResponse<String> badToken = postForm("/execute.jsp",
        Map.of("type", "connection", "op", "Delete", "connname", "nonexistent"),
        Map.of("X-MCF-Token", "invalid-token"));
    assertEquals(403, badToken.statusCode(), "POST with invalid CSRF token must return 403");

    // POST with valid token but Sec-Fetch-Site: cross-site -> 403
    final HttpResponse<String> crossSite = postForm("/execute.jsp",
        Map.of("type", "connection", "op", "Delete", "connname", "nonexistent"),
        Map.of("X-MCF-Token", csrfToken, "Sec-Fetch-Site", "cross-site"));
    assertEquals(403, crossSite.statusCode(), "Cross-site POST must return 403");
  }

  @Test
  @Order(6)
  void authenticatedCrudForOutputAndRepositoryConnectionsWorks() throws Exception {
    // 1. Create Null Output connection
    final Map<String, String> outFields = new LinkedHashMap<>();
    outFields.put("type", "output");
    outFields.put("op", "Save");
    outFields.put("isnewconnection", "true");
    outFields.put("connname", outputConnName);
    outFields.put("description", "UI E2E Test Output");
    outFields.put("classname", "org.apache.manifoldcf.agents.output.nullconnector.NullConnector");
    outFields.put("maxconnections", "10");
    outFields.put("mcf_token", csrfToken);

    final HttpResponse<String> createOut = postMultipart("/execute.jsp", outFields, Map.of("X-MCF-Token", csrfToken));
    assertEquals(200, createOut.statusCode(), "Creating output connection should succeed");

    final HttpResponse<String> listOut = get("/listoutputs.jsp");
    assertEquals(200, listOut.statusCode());
    assertTrue(listOut.body().contains(outputConnName), "Created output connection must appear in listoutputs.jsp");

    final HttpResponse<String> viewOut = get("/viewoutput.jsp?connname=" + encode(outputConnName));
    assertEquals(200, viewOut.statusCode());
    assertTrue(viewOut.body().contains("Connection working"), "Output connection status should be 'Connection working'");

    // 2. Create FileSystem Repository connection
    final Map<String, String> repoFields = new LinkedHashMap<>();
    repoFields.put("type", "connection");
    repoFields.put("op", "Save");
    repoFields.put("isnewconnection", "true");
    repoFields.put("connname", repoConnName);
    repoFields.put("description", "UI E2E Test Repo");
    repoFields.put("classname", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector");
    repoFields.put("maxconnections", "10");
    repoFields.put("mcf_token", csrfToken);

    final HttpResponse<String> createRepo = postMultipart("/execute.jsp", repoFields, Map.of("X-MCF-Token", csrfToken));
    assertEquals(200, createRepo.statusCode(), "Creating repository connection should succeed");

    final HttpResponse<String> listRepo = get("/listconnections.jsp");
    assertEquals(200, listRepo.statusCode());
    assertTrue(listRepo.body().contains(repoConnName), "Created repo connection must appear in listconnections.jsp");

    // 3. Delete both connections
    final HttpResponse<String> delRepo = postForm("/execute.jsp",
        Map.of("type", "connection", "op", "Delete", "connname", repoConnName, "mcf_token", csrfToken),
        Map.of("X-MCF-Token", csrfToken));
    assertEquals(200, delRepo.statusCode());

    final HttpResponse<String> delOut = postForm("/execute.jsp",
        Map.of("type", "output", "op", "Delete", "connname", outputConnName, "mcf_token", csrfToken),
        Map.of("X-MCF-Token", csrfToken));
    assertEquals(200, delOut.statusCode());

    assertFalse(get("/listconnections.jsp").body().contains(repoConnName), "Deleted repo connection must be gone");
    assertFalse(get("/listoutputs.jsp").body().contains(outputConnName), "Deleted output connection must be gone");
  }

  @Test
  @Order(7)
  void logoutInvalidatesSession() throws Exception {
    final HttpResponse<String> logoutResp = get("/logout.jsp");
    assertEquals(302, logoutResp.statusCode());
    assertTrue(logoutResp.headers().firstValue("Location").orElse("").contains("login.jsp"));

    final HttpResponse<String> afterLogout = get("/index.jsp");
    assertEquals(302, afterLogout.statusCode(), "Session must be invalidated after logout");
    assertTrue(afterLogout.headers().firstValue("Location").orElse("").contains("login.jsp"));
  }

  private static HttpResponse<String> get(final String path) throws Exception {
    final HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .GET()
        .timeout(Duration.ofSeconds(15))
        .build();
    return client.send(req, HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> postForm(
      final String path,
      final Map<String, String> fields,
      final Map<String, String> headers) throws Exception {
    final StringBuilder body = new StringBuilder();
    for (final Map.Entry<String, String> e : fields.entrySet()) {
      if (body.length() > 0) {
        body.append('&');
      }
      body.append(encode(e.getKey())).append('=').append(encode(e.getValue()));
    }
    final HttpRequest.Builder builder = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        .timeout(Duration.ofSeconds(15));
    headers.forEach(builder::header);
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> postMultipart(
      final String path,
      final Map<String, String> fields,
      final Map<String, String> headers) throws Exception {
    final String boundary = "----MCFUiTestBoundary" + UUID.randomUUID().toString().replace("-", "");
    final StringBuilder body = new StringBuilder();
    for (final Map.Entry<String, String> e : fields.entrySet()) {
      body.append("--").append(boundary).append("\r\n");
      body.append("Content-Disposition: form-data; name=\"").append(e.getKey()).append("\"\r\n\r\n");
      body.append(e.getValue()).append("\r\n");
    }
    body.append("--").append(boundary).append("--\r\n");

    final HttpRequest.Builder builder = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        .timeout(Duration.ofSeconds(15));
    headers.forEach(builder::header);
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String currentSessionId() {
    for (final HttpCookie cookie : cookieManager.getCookieStore().getCookies()) {
      if ("JSESSIONID".equalsIgnoreCase(cookie.getName())) {
        return cookie.getValue();
      }
    }
    return null;
  }

  private static String encode(final String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
