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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Comprehensive live end-to-end parity test suite for the Modern Admin Console ({@code /ui/})
 * and its backing REST API v2 + Dynamic Connector UI endpoints.
 *
 * <p>Verifies complete legacy Crawler-UI feature parity against a live Spring Boot WAR:
 * static UI shell &amp; assets, auth enforcement, all 6 connector categories (including
 * notification connectors), CRUD + status + maintenance + native connector configuration UI
 * across all resource types (including connection names with spaces/dots), multi-stage job
 * lifecycle &amp; native job specification UI, actual file-system crawl execution, all 6
 * Status &amp; History reports with filters/sorting/SQLi rejection, and Configuration-as-Code.
 *
 * <p>Run with:
 * <pre>
 * mvn -pl framework/spring-boot-app test -Dtest=ModernAdminUiEndToEndTest -Dmcf.ui.baseUrl=http://localhost:8345
 * </pre>
 */
@EnabledIfSystemProperty(named = "mcf.ui.baseUrl", matches = "https?://.+")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ModernAdminUiEndToEndTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private static String baseUrl;
  private static String authHeader;
  private static HttpClient client;
  private static Path crawlDir;

  private static String suffix;
  private static String authGroupName;
  private static String mappingName;
  private static String authorityName;
  private static String transformName;
  private static String outputName;
  private static String notificationName;
  private static String repoName;
  private static String jobId;

  @BeforeAll
  static void setUp() throws Exception {
    baseUrl = System.getProperty("mcf.ui.baseUrl").replaceAll("/+$", "");
    final String username = System.getProperty("mcf.ui.username", "admin");
    final String password = System.getProperty("mcf.ui.password", "admin");
    authHeader = "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    client = HttpClient.newBuilder()
        .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
        .followRedirects(HttpClient.Redirect.NEVER)
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    suffix = UUID.randomUUID().toString().substring(0, 8);
    authGroupName = "E2E Group " + suffix;
    mappingName = "E2E Mapping " + suffix;
    authorityName = "E2E Auth " + suffix;
    transformName = "E2E Transform " + suffix;
    outputName = "E2E Out " + suffix;
    notificationName = "E2E Notify " + suffix;
    // Deliberately include both space and dot to verify ManifoldCF path encoding
    repoName = "E2E FS v1.0 " + suffix;

    crawlDir = Files.createTempDirectory("mcf-modern-ui-e2e-");
    Files.writeString(crawlDir.resolve("alpha.txt"), "Apache ManifoldCF Modern UI Test Document Alpha");
    Files.writeString(crawlDir.resolve("beta.md"), "# Document Beta\nCrawled via Spring Boot Admin Console");
  }

  @AfterAll
  static void tearDown() throws Exception {
    // Best-effort cleanup of any remaining test artifacts
    if (jobId != null) {
      try {
        delete("/api/v2/jobs/" + encode(jobId));
      } catch (Exception ignored) {
        // Ignore
      }
    }
    for (final String path : List.of(
        "/api/v2/repository-connections/" + encode(repoName),
        "/api/v2/output-connections/" + encode(outputName),
        "/api/v2/transformation-connections/" + encode(transformName),
        "/api/v2/notification-connections/" + encode(notificationName),
        "/api/v2/authority-connections/" + encode(authorityName),
        "/api/v2/mapping-connections/" + encode(mappingName),
        "/api/v2/authority-groups/" + encode(authGroupName))) {
      try {
        delete(path);
      } catch (Exception ignored) {
        // Ignore
      }
    }
    if (crawlDir != null && Files.exists(crawlDir)) {
      Files.deleteIfExists(crawlDir.resolve("alpha.txt"));
      Files.deleteIfExists(crawlDir.resolve("beta.md"));
      Files.deleteIfExists(crawlDir);
    }
  }

  @Test
  @Order(1)
  void modernUiShellStaticAssetsAndRedirectsWork() throws Exception {
    final HttpResponse<String> redirect = get("/ui", false);
    assertEquals(302, redirect.statusCode(), "/ui should redirect to /ui/index.html");

    final HttpResponse<String> loginRedirect = get("/ui/login", false);
    assertEquals(302, loginRedirect.statusCode(), "/ui/login should redirect to /ui/login.html");

    final HttpResponse<String> loginHtml = get("/ui/login.html", false);
    assertEquals(200, loginHtml.statusCode());
    assertTrue(loginHtml.body().contains("/ui/brand-mark.svg"), "Login page should include brand mark SVG");
    assertTrue(loginHtml.body().contains("autocomplete=\"current-password\""), "Login page should support password autofill");

    final HttpResponse<String> loginJs = get("/ui/login.js", false);
    assertEquals(200, loginJs.statusCode());

    final HttpResponse<String> html = get("/ui/index.html", false);
    assertEquals(200, html.statusCode());
    for (final String expectedView : List.of(
        "data-view=\"dashboard\"",
        "data-view=\"transformation-connections\"",
        "data-view=\"output-connections\"",
        "data-view=\"authority-groups\"",
        "data-view=\"mapping-connections\"",
        "data-view=\"authority-connections\"",
        "data-view=\"repository-connections\"",
        "data-view=\"notification-connections\"",
        "data-view=\"jobs\"",
        "data-view=\"job-statuses\"",
        "data-view=\"report-document\"",
        "data-view=\"report-queue\"",
        "data-view=\"report-simple\"",
        "data-view=\"report-maxactivity\"",
        "data-view=\"report-maxbandwidth\"",
        "data-view=\"report-result\"",
        "data-view=\"config\"")) {
      assertTrue(html.body().contains(expectedView), "Missing navigation view in /ui/index.html: " + expectedView);
    }

    final HttpResponse<String> css = get("/ui/styles.css", false);
    assertEquals(200, css.statusCode());
    assertTrue(css.body().contains("[hidden]"), "styles.css must enforce [hidden] visibility rule");

    final HttpResponse<String> js = get("/ui/app.js", false);
    assertEquals(200, js.statusCode());
    assertTrue(js.body().contains("/api/v2/connector-ui/connection/render"));
    assertTrue(js.body().contains("/api/v2/connector-ui/connection/view"));
    assertTrue(js.body().contains("/api/v2/connector-ui/job/view"));

    assertEquals(200, get("/ui/i18n.js", false).statusCode());
    assertEquals(200, get("/ui/visuals.js", false).statusCode());
  }

  @Test
  @Order(2)
  void authenticationAndHealthEnforcementWork() throws Exception {
    final HttpResponse<String> health = get("/api/v2/health", false);
    assertEquals(200, health.statusCode());
    assertTrue(health.body().contains("\"UP\""));

    for (final String protectedPath : List.of(
        "/api/v2/metrics",
        "/api/v2/repository-connections",
        "/api/v2/jobs",
        "/api/v2/authorization-domains",
        "/api/v2/openapi",
        "/api/v2/openapi.yaml",
        "/mcf-api-service/swagger-ui")) {
      assertEquals(401, get(protectedPath, false).statusCode(),
          "Unauthenticated GET must return 401: " + protectedPath);
    }

    final HttpResponse<String> metrics = get("/api/v2/metrics", true);
    assertEquals(200, metrics.statusCode());
    assertTrue(metrics.body().contains("\"resources\""));

    final HttpResponse<String> me = get("/api/v2/auth/me", true);
    assertEquals(200, me.statusCode());
    assertTrue(me.body().contains("\"capabilities\""));

    // Verify OpenAPI 3 JSON & YAML specs and Swagger UI
    final HttpResponse<String> openApiJson = get("/api/v2/openapi", true);
    assertEquals(200, openApiJson.statusCode());
    final Map<String, Object> spec = JSON.readValue(openApiJson.body(), MAP_TYPE);
    assertTrue(String.valueOf(spec.get("openapi")).startsWith("3."), "Expected OpenAPI 3.x spec");
    @SuppressWarnings("unchecked")
    final Map<String, Object> info = (Map<String, Object>) spec.get("info");
    assertEquals("Apache ManifoldCF REST API v2", info.get("title"));
    assertFalse("unknown version".equalsIgnoreCase(String.valueOf(info.get("version"))));
    @SuppressWarnings("unchecked")
    final Map<String, Object> paths = (Map<String, Object>) spec.get("paths");
    assertTrue(paths.containsKey("/api/v2/jobs"), "OpenAPI paths missing /api/v2/jobs");
    assertTrue(paths.containsKey("/api/v2/connector-ui/connection/render"), "OpenAPI paths missing connector-ui");
    assertTrue(paths.containsKey("/api/v2/reports/queue/{connectionName}"), "OpenAPI paths missing queue reports");

    final HttpResponse<String> openApiYaml = get("/api/v2/openapi.yaml", true);
    assertEquals(200, openApiYaml.statusCode());
    assertTrue(openApiYaml.body().contains("Apache ManifoldCF REST API v2"));

    final HttpResponse<String> swaggerRedirect = get("/mcf-api-service/swagger-ui", true);
    assertEquals(302, swaggerRedirect.statusCode(), "/mcf-api-service/swagger-ui should redirect to index.html");
    final HttpResponse<String> swaggerUi = get("/mcf-api-service/swagger-ui/index.html", true);
    assertEquals(200, swaggerUi.statusCode());
    assertTrue(swaggerUi.body().contains("Swagger UI"));
  }

  @Test
  @Order(3)
  void registeredConnectorsAndAuthorizationDomainsWork() throws Exception {
    for (final String cat : List.of("repository", "output", "transformation", "authority", "mapping", "notification")) {
      final HttpResponse<String> resp = get("/api/v2/connectors/" + cat, true);
      assertEquals(200, resp.statusCode(), "Connectors list failed for " + cat);
    }

    // Verify notification connectors list returns actual notification connectors, not repository connectors
    final HttpResponse<String> notifResp = get("/api/v2/connectors/notification", true);
    assertEquals(200, notifResp.statusCode());
    assertFalse(notifResp.body().contains("FileConnector"),
        "Notification connectors must not return Repository FileConnector: " + notifResp.body());

    final HttpResponse<String> domains = get("/api/v2/authorization-domains", true);
    assertEquals(200, domains.statusCode());
  }

  @Test
  @Order(4)
  void fullCrudConnectorNativeUiViewStatusAndMaintenanceWork() throws Exception {
    // 1. Authority Group
    final HttpResponse<String> agResp = postJson("/api/v2/authority-groups", Map.of(
        "name", authGroupName,
        "description", "E2E Authority Group"));
    assertEquals(201, agResp.statusCode(), "Create authority group failed: " + agResp.body());

    // 2. User Mapping Connection (RegexpMapper)
    final HttpResponse<String> mapResp = postJson("/api/v2/mapping-connections", Map.of(
        "name", mappingName,
        "description", "E2E Regexp User Mapping",
        "class_name", "org.apache.manifoldcf.authorities.mappers.regexp.RegexpMapper",
        "max_connections", "10"));
    assertEquals(201, mapResp.statusCode(), "Create mapping connection failed: " + mapResp.body());

    // 3. Authority Connection (NullAuthority) linked to Authority Group + Prerequisite Mapping
    final HttpResponse<String> authResp = postJson("/api/v2/authority-connections", Map.of(
        "name", authorityName,
        "description", "E2E Authority",
        "class_name", "org.apache.manifoldcf.authorities.authorities.nullauthority.NullAuthority",
        "max_connections", "10",
        "authgroup", authGroupName,
        "prerequisite", mappingName));
    assertEquals(201, authResp.statusCode(), "Create authority connection failed: " + authResp.body());

    // 4. Transformation Connection (NullConnector)
    final HttpResponse<String> trResp = postJson("/api/v2/transformation-connections", Map.of(
        "name", transformName,
        "description", "E2E Transform",
        "class_name", "org.apache.manifoldcf.agents.transformation.nullconnector.NullConnector",
        "max_connections", "10"));
    assertEquals(201, trResp.statusCode(), "Create transformation connection failed: " + trResp.body());

    // 5. Output Connection (NullConnector)
    final HttpResponse<String> outResp = postJson("/api/v2/output-connections", Map.of(
        "name", outputName,
        "description", "E2E Output",
        "class_name", "org.apache.manifoldcf.agents.output.nullconnector.NullConnector",
        "max_connections", "10"));
    assertEquals(201, outResp.statusCode(), "Create output connection failed: " + outResp.body());

    // 6. Notification Connection (EmailConnector)
    final HttpResponse<String> notifCreateResp = postJson("/api/v2/notification-connections", Map.of(
        "name", notificationName,
        "description", "E2E Email Notification",
        "class_name", "org.apache.manifoldcf.crawler.notifications.email.EmailConnector",
        "max_connections", "10"));
    assertEquals(201, notifCreateResp.statusCode(), "Create notification connection failed: " + notifCreateResp.body());

    // 7. Repository Connection (FileConnector) with space + dot in name
    final HttpResponse<String> repoResp = postJson("/api/v2/repository-connections", Map.of(
        "name", repoName,
        "description", "E2E File System Repo",
        "class_name", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector",
        "max_connections", "10",
        "acl_authority", authGroupName));
    assertEquals(201, repoResp.statusCode(), "Create repository connection failed: " + repoResp.body());

    // Verify status & native read-only views across connection types
    final HttpResponse<String> statusResp = get("/api/v2/repository-connections/" + encode(repoName) + "/status", true);
    assertEquals(200, statusResp.statusCode());
    assertTrue(statusResp.body().contains("Connection working"));

    assertEquals(200, get("/api/v2/mapping-connections/" + encode(mappingName) + "/status", true).statusCode());
    assertEquals(200, get("/api/v2/authority-connections/" + encode(authorityName) + "/status", true).statusCode());
    assertEquals(200, get("/api/v2/transformation-connections/" + encode(transformName) + "/status", true).statusCode());
    assertEquals(200, get("/api/v2/output-connections/" + encode(outputName) + "/status", true).statusCode());
    assertEquals(200, get("/api/v2/notification-connections/" + encode(notificationName) + "/status", true).statusCode());

    final HttpResponse<String> viewResp = postJson("/api/v2/connector-ui/connection/view", Map.of(
        "resourceType", "repository-connections",
        "connectionName", repoName));
    assertEquals(200, viewResp.statusCode(), "Connection native view failed: " + viewResp.body());
    assertTrue(viewResp.body().contains("Connection working"));

    final HttpResponse<String> notifRenderResp = postJson("/api/v2/connector-ui/connection/render", Map.of(
        "resourceType", "notification-connections",
        "className", "org.apache.manifoldcf.crawler.notifications.email.EmailConnector",
        "connectionName", notificationName));
    assertEquals(200, notifRenderResp.statusCode(), "Notification native render failed: " + notifRenderResp.body());

    final HttpResponse<String> mapRenderResp = postJson("/api/v2/connector-ui/connection/render", Map.of(
        "resourceType", "mapping-connections",
        "className", "org.apache.manifoldcf.authorities.mappers.regexp.RegexpMapper",
        "connectionName", mappingName));
    assertEquals(200, mapRenderResp.statusCode(), "Mapping native render failed: " + mapRenderResp.body());

    // Verify dynamic connector UI render on FileConnector (and Solr/Web if installed)
    final HttpResponse<String> renderResp = postJson("/api/v2/connector-ui/connection/render", Map.of(
        "resourceType", "repository-connections",
        "className", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector",
        "connectionName", repoName));
    assertEquals(200, renderResp.statusCode(), "Connection native render failed: " + renderResp.body());

    // Verify maintenance actions (Re-ingest All / Remove All / Clear History)
    assertEquals(204, postEmpty("/api/v2/output-connections/" + encode(outputName) + "/clear-versions").statusCode());
    assertEquals(204, postEmpty("/api/v2/output-connections/" + encode(outputName) + "/remove-all").statusCode());
    assertEquals(204, postEmpty("/api/v2/repository-connections/" + encode(repoName) + "/clear-history").statusCode());
  }

  @Test
  @Order(5)
  void multiStageJobNativeSpecUiCrawlExecutionAndReseedWork() throws Exception {
    final Map<String, Object> jobPayload = new LinkedHashMap<>();
    jobPayload.put("description", "E2E Multi-Stage Crawl " + suffix);
    jobPayload.put("repository_connection", repoName);
    jobPayload.put("document_specification", Map.of(
        "startpoint", Map.of(
            "_attribute_path", crawlDir.toAbsolutePath().toString(),
            "_attribute_converttouri", "false",
            "_value_", "",
            "include", List.of(
                Map.of("_attribute_type", "file", "_attribute_match", "*", "_value_", ""),
                Map.of("_attribute_type", "directory", "_attribute_match", "*", "_value_", "")))));
    jobPayload.put("pipelinestage", List.of(
        Map.of(
            "stage_id", "0",
            "stage_isoutput", "false",
            "stage_connectionname", transformName,
            "stage_description", "Null Transform Stage",
            "stage_specification", Map.of()),
        Map.of(
            "stage_id", "1",
            "stage_isoutput", "true",
            "stage_prerequisite", "0",
            "stage_connectionname", outputName,
            "stage_description", "Null Output Stage",
            "stage_specification", Map.of())));
    jobPayload.put("start_mode", "manual");
    jobPayload.put("run_mode", "scan once");
    jobPayload.put("hopcount_mode", "accurate");
    jobPayload.put("priority", "5");
    jobPayload.put("recrawl_interval", "86400000");
    jobPayload.put("max_recrawl_interval", "infinite");
    jobPayload.put("expiration_interval", "infinite");
    jobPayload.put("reseed_interval", "3600000");

    final HttpResponse<String> createJob = postJson("/api/v2/jobs", jobPayload);
    assertEquals(201, createJob.statusCode(), "Create job failed: " + createJob.body());
    final Map<String, Object> jobMap = JSON.readValue(createJob.body(), MAP_TYPE);
    jobId = String.valueOf(jobMap.get("id"));
    assertNotNull(jobId);

    // Verify native job specification render & view endpoints
    final HttpResponse<String> jobRender = postJson("/api/v2/connector-ui/job/render", Map.of(
        "jobId", jobId,
        "repositoryConnectionName", repoName,
        "stages", List.of(
            Map.of("stageType", "transformation", "connectionName", transformName),
            Map.of("stageType", "output", "connectionName", outputName))));
    assertEquals(200, jobRender.statusCode(), "Job native render failed: " + jobRender.body());
    assertTrue(jobRender.body().contains("Paths"), "FileConnector job must render Paths tab: " + jobRender.body());

    final HttpResponse<String> jobView = postJson("/api/v2/connector-ui/job/view", Map.of("jobId", jobId));
    assertEquals(200, jobView.statusCode(), "Job native view failed: " + jobView.body());
    assertTrue(jobView.body().contains(crawlDir.toAbsolutePath().toString()),
        "Job view must show configured crawl path");

    // Start the job and wait for completion (up to 45s)
    final HttpResponse<String> startResp = postEmpty("/api/v2/jobs/" + encode(jobId) + "/start");
    assertEquals(200, startResp.statusCode(), "Start job failed: " + startResp.body());

    Map<String, Object> status = Map.of();
    final long deadline = System.currentTimeMillis() + 45_000L;
    while (System.currentTimeMillis() < deadline) {
      final HttpResponse<String> stResp = get("/api/v2/jobs/" + encode(jobId) + "/status", true);
      assertEquals(200, stResp.statusCode());
      status = JSON.readValue(stResp.body(), MAP_TYPE);
      if ("done".equals(status.get("status"))) {
        break;
      }
      Thread.sleep(1000L);
    }
    assertEquals("done", status.get("status"), "Job did not complete in time; last status: " + status);
    assertTrue(Integer.parseInt(String.valueOf(status.get("documents_processed"))) >= 2,
        "Expected at least 2 processed documents, got: " + status);

    // Verify Reset Seeding action
    assertEquals(200, postEmpty("/api/v2/jobs/" + encode(jobId) + "/reseed").statusCode());
  }

  @Test
  @Order(6)
  void allSixReportsFiltersActivitiesAndSqlInjectionProtectionWork() throws Exception {
    final String encRepo = encode(repoName);

    // Activities endpoint
    final HttpResponse<String> acts = get("/api/v2/reports/activities/" + encRepo, true);
    assertEquals(200, acts.statusCode());
    assertTrue(acts.body().contains("read document"), "Activities should include 'read document': " + acts.body());

    // 1. Document Status (default + regex + state + status filters)
    final HttpResponse<String> docDefault = get("/api/v2/reports/queue/" + encRepo + "?report=document&rowcount=20", true);
    assertEquals(200, docDefault.statusCode(), docDefault.body());
    assertTrue(docDefault.body().contains("alpha.txt"), "Document Status should list alpha.txt");

    final HttpResponse<String> docFiltered = get(
        "/api/v2/reports/queue/" + encRepo + "?report=document&idmatch_insensitive=" + encode(".*ALPHA\\.TXT")
            + "&statematch=previouslyprocessed&statematch=neverprocessed&statusmatch=inactive&now="
            + (System.currentTimeMillis() + 60_000L), true);
    assertEquals(200, docFiltered.statusCode());
    assertEquals(1, ((Number) JSON.readValue(docFiltered.body(), MAP_TYPE).get("count")).intValue());

    // 2. Queue Status
    final HttpResponse<String> queueStatus = get("/api/v2/reports/queue/" + encRepo + "?report=status&idbucket=()", true);
    assertEquals(200, queueStatus.statusCode(), queueStatus.body());
    assertTrue(((Number) JSON.readValue(queueStatus.body(), MAP_TYPE).get("count")).intValue() >= 1);

    // 3. Simple History (default + activity filter)
    final HttpResponse<String> simple = get("/api/v2/reports/history/" + encRepo + "?report=simple&activity=" + encode("read document"), true);
    assertEquals(200, simple.statusCode(), simple.body());
    assertTrue(((Number) JSON.readValue(simple.body(), MAP_TYPE).get("count")).intValue() >= 2);

    // 4. Maximum Activity (verifies HSQLDB 2.7.3 LATERAL fix!)
    final HttpResponse<String> maxAct = get("/api/v2/reports/history/" + encRepo + "?report=maxactivity&idbucket=()&interval=300000", true);
    assertEquals(200, maxAct.statusCode(), "Maximum Activity failed: " + maxAct.body());
    assertTrue(((Number) JSON.readValue(maxAct.body(), MAP_TYPE).get("count")).intValue() >= 1);

    // 5. Maximum Bandwidth (verifies HSQLDB 2.7.3 LATERAL fix!)
    final HttpResponse<String> maxBw = get("/api/v2/reports/history/" + encRepo + "?report=maxbandwidth&idbucket=()&interval=300000", true);
    assertEquals(200, maxBw.statusCode(), "Maximum Bandwidth failed: " + maxBw.body());
    assertTrue(((Number) JSON.readValue(maxBw.body(), MAP_TYPE).get("count")).intValue() >= 1);

    // 6. Result Histogram
    final HttpResponse<String> hist = get("/api/v2/reports/history/" + encRepo + "?report=result&idbucket=()&resultcodebucket=(.*)", true);
    assertEquals(200, hist.statusCode(), hist.body());
    assertTrue(((Number) JSON.readValue(hist.body(), MAP_TYPE).get("count")).intValue() >= 1);

    // Verify SQLi sortcolumn allowlist rejection
    final HttpResponse<String> sqli = get(
        "/api/v2/reports/history/" + encRepo + "?report=simple&sortcolumn=" + encode("starttime;DROP TABLE jobs--") + "&sortcolumn_direction=ascending",
        true);
    assertEquals(400, sqli.statusCode(), "SQLi payload in sortcolumn must be rejected with 400");
  }

  @Test
  @Order(7)
  void configAsCodeExportDryRunAndCleanupWork() throws Exception {
    final HttpResponse<String> yamlExport = get("/api/v2/config/export?format=yaml", true);
    assertEquals(200, yamlExport.statusCode());
    assertTrue(yamlExport.body().contains(repoName));
    assertTrue(yamlExport.body().contains(outputName));
    assertTrue(yamlExport.body().contains(mappingName));
    assertTrue(yamlExport.body().contains(notificationName));

    final HttpResponse<String> dryRun = postRaw(
        "/api/v2/config/import?dryRun=true", "application/yaml", yamlExport.body());
    assertEquals(200, dryRun.statusCode(), "Config dry-run import failed: " + dryRun.body());
    assertTrue(dryRun.body().contains("\"valid\":true"));

    // Clean up in dependency order (wait briefly for async AgentsDaemon job deletion to finish)
    final String deletedJobId = jobId;
    assertEquals(204, delete("/api/v2/jobs/" + encode(deletedJobId)).statusCode());
    jobId = null;
    final long deleteDeadline = System.currentTimeMillis() + 30_000L;
    while (System.currentTimeMillis() < deleteDeadline) {
      if (get("/api/v2/jobs/" + encode(deletedJobId), true).statusCode() == 404) {
        break;
      }
      Thread.sleep(1000L);
    }
    assertEquals(204, delete("/api/v2/repository-connections/" + encode(repoName)).statusCode());
    assertEquals(204, delete("/api/v2/output-connections/" + encode(outputName)).statusCode());
    assertEquals(204, delete("/api/v2/transformation-connections/" + encode(transformName)).statusCode());
    assertEquals(204, delete("/api/v2/notification-connections/" + encode(notificationName)).statusCode());
    assertEquals(204, delete("/api/v2/authority-connections/" + encode(authorityName)).statusCode());
    assertEquals(204, delete("/api/v2/mapping-connections/" + encode(mappingName)).statusCode());
    assertEquals(204, delete("/api/v2/authority-groups/" + encode(authGroupName)).statusCode());
  }

  private static HttpResponse<String> get(final String path, final boolean authenticated) throws Exception {
    final HttpRequest.Builder builder = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .GET()
        .timeout(Duration.ofSeconds(20));
    if (authenticated) {
      builder.header("Authorization", authHeader);
    }
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> postJson(final String path, final Object body) throws Exception {
    return postRaw(path, "application/json", JSON.writeValueAsString(body));
  }

  private static HttpResponse<String> postRaw(final String path, final String contentType, final String body) throws Exception {
    final HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .header("Authorization", authHeader)
        .header("Content-Type", contentType)
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .timeout(Duration.ofSeconds(20))
        .build();
    return client.send(req, HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> postEmpty(final String path) throws Exception {
    final HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .header("Authorization", authHeader)
        .POST(HttpRequest.BodyPublishers.noBody())
        .timeout(Duration.ofSeconds(20))
        .build();
    return client.send(req, HttpResponse.BodyHandlers.ofString());
  }

  private static HttpResponse<String> delete(final String path) throws Exception {
    final HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create(baseUrl + path))
        .header("Authorization", authHeader)
        .DELETE()
        .timeout(Duration.ofSeconds(20))
        .build();
    return client.send(req, HttpResponse.BodyHandlers.ofString());
  }

  private static String encode(final String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }
}
