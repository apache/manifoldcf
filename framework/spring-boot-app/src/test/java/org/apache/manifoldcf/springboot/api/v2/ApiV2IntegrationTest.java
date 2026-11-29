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
package org.apache.manifoldcf.springboot.api.v2;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.springboot.api.v2.exception.ApiV2Exception;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportEntryResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigManifest;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConnectionStatusResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.JobActionResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.MetricsResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceType;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.UserInfoResponse;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2Authenticator;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "manifoldcf.bootstrap.enabled=false")
@AutoConfigureMockMvc
class ApiV2IntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ApiV2Authenticator authenticator;

  @MockitoBean
  private ManifoldCFApiV2Service service;

  private String validAuthHeader;
  private String invalidAuthHeader;

  @BeforeEach
  void setUp() throws Exception {
    validAuthHeader = "Basic " + Base64.getEncoder().encodeToString("admin:secret".getBytes(StandardCharsets.UTF_8));
    invalidAuthHeader = "Basic " + Base64.getEncoder().encodeToString("admin:wrong".getBytes(StandardCharsets.UTF_8));
    final IAuthorizer allowAll = (tc, capability) -> true;
    when(authenticator.authenticate("admin", "secret")).thenReturn(allowAll);
    when(authenticator.authenticate("admin", "wrong")).thenReturn(null);
  }

  @Test
  void healthEndpointIsAccessibleWithoutAuthentication() throws Exception {
    mockMvc.perform(get("/api/v2/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.version").isNotEmpty());
  }

  @Test
  void unauthenticatedRequestsReceive401ProblemDetail() throws Exception {
    mockMvc.perform(get("/api/v2/repository-connections"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Basic")))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(401));

    mockMvc.perform(get("/api/v2/repository-connections").header(HttpHeaders.AUTHORIZATION, invalidAuthHeader))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/api/v2/openapi"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void repositoryConnectionsCrudAndStatus() throws Exception {
    final Map<String, Object> repo = Map.of("name", "FileRepo", "class_name", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector");
    when(service.listResources(eq(ResourceType.REPOSITORY_CONNECTIONS), any()))
        .thenReturn(new ResourceListResponse("repository-connections", 1, List.of(repo)));
    when(service.createResource(eq(ResourceType.REPOSITORY_CONNECTIONS), anyMap(), any())).thenReturn(repo);
    when(service.upsertResource(eq(ResourceType.REPOSITORY_CONNECTIONS), eq("FileRepo"), anyMap(), any())).thenReturn(repo);
    when(service.getConnectionStatus(eq(ResourceType.REPOSITORY_CONNECTIONS), eq("FileRepo"), any()))
        .thenReturn(new ConnectionStatusResponse("FileRepo", "repository-connections", "Connection working"));
    when(service.getResource(eq(ResourceType.REPOSITORY_CONNECTIONS), eq("Missing"), any()))
        .thenThrow(new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Resource not found: Missing"));
    doNothing().when(service).deleteResource(eq(ResourceType.REPOSITORY_CONNECTIONS), eq("FileRepo"), any());

    mockMvc.perform(get("/api/v2/repository-connections").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1))
        .andExpect(jsonPath("$.items[0].name").value("FileRepo"));

    mockMvc.perform(post("/api/v2/repository-connections")
            .header(HttpHeaders.AUTHORIZATION, validAuthHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"FileRepo\"}"))
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.LOCATION, "/api/v2/repository-connections/FileRepo"))
        .andExpect(jsonPath("$.name").value("FileRepo"));

    mockMvc.perform(put("/api/v2/repository-connections/FileRepo")
            .header(HttpHeaders.AUTHORIZATION, validAuthHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"description\":\"Updated\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("FileRepo"));

    mockMvc.perform(get("/api/v2/repository-connections/FileRepo/status").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Connection working"));

    mockMvc.perform(delete("/api/v2/repository-connections/FileRepo").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isNoContent());

    mockMvc.perform(get("/api/v2/repository-connections/Missing").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Not Found"));
  }

  @Test
  void jobsCrudAndLifecycleActions() throws Exception {
    final Map<String, Object> job = Map.of("id", "42", "description", "Nightly Crawl");
    when(service.createJob(anyMap(), any())).thenReturn(job);
    when(service.getJobStatus(eq("42"), any())).thenReturn(Map.of("job_id", "42", "status", "running"));
    when(service.executeJobAction(eq("42"), eq("start"), any()))
        .thenReturn(new JobActionResponse("42", "start", "accepted"));
    when(service.executeJobAction(eq("42"), eq("stop"), any()))
        .thenReturn(new JobActionResponse("42", "stop", "accepted"));

    mockMvc.perform(post("/api/v2/jobs")
            .header(HttpHeaders.AUTHORIZATION, validAuthHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"description\":\"Nightly Crawl\"}"))
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.LOCATION, "/api/v2/jobs/42"));

    mockMvc.perform(get("/api/v2/jobs/42/status").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("running"));

    mockMvc.perform(post("/api/v2/jobs/42/start").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("start"));

    mockMvc.perform(post("/api/v2/jobs/42/stop").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.action").value("stop"));
  }

  @Test
  void configAsCodeExportAndDryRunImport() throws Exception {
    final ConfigManifest manifest = new ConfigManifest(
        "v2", Instant.now(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    when(service.exportConfig(any())).thenReturn(manifest);
    when(service.serializeManifest(eq(manifest), eq(true))).thenReturn("apiVersion: \"v2\"\n");
    when(service.importConfig(anyString(), eq(true), eq(true), any()))
        .thenReturn(new ConfigImportResult(true, true, 1,
            List.of(new ConfigImportEntryResult("repository-connections", "FileRepo", "would-create", null))));

    mockMvc.perform(get("/api/v2/config/export?format=yaml").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("application/yaml"))
        .andExpect(content().string(containsString("apiVersion")));

    mockMvc.perform(post("/api/v2/config/import?dryRun=true")
            .header(HttpHeaders.AUTHORIZATION, validAuthHeader)
            .contentType("application/yaml")
            .content("apiVersion: v2\nrepositoryConnections:\n  - name: FileRepo\n"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dryRun").value(true))
        .andExpect(jsonPath("$.valid").value(true))
        .andExpect(jsonPath("$.results[0].action").value("would-create"));
  }

  @Test
  void metricsEndpointReturnsSnapshot() throws Exception {
    when(service.getMetrics(any())).thenReturn(new MetricsResponse(
        Instant.now(), Map.of("jobs", 2), Map.of("javaVersion", "25")));

    mockMvc.perform(get("/api/v2/metrics").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.resources.jobs").value(2));
  }

  @Test
  void authMeEndpointReturnsUserCapabilitiesAndMaintenanceState() throws Exception {
    when(service.getCurrentUserInfo(eq("admin"), any())).thenReturn(new UserInfoResponse(
        "admin",
        Map.of("viewConnections", true, "editConnections", true, "viewJobs", true, "editJobs", true, "runJobs", true, "viewReports", true),
        false));

    mockMvc.perform(get("/api/v2/auth/me"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/api/v2/auth/me").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("admin"))
        .andExpect(jsonPath("$.capabilities.editJobs").value(true))
        .andExpect(jsonPath("$.maintenanceUnderway").value(false));
  }

  @Test
  void openApi3SpecEndpointsExposeDocumentedPathsAndSecurityScheme() throws Exception {
    mockMvc.perform(get("/api/v2/openapi").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.openapi").value(startsWith("3.")))
        .andExpect(jsonPath("$.info.title").value("Apache ManifoldCF REST API v2"))
        .andExpect(jsonPath("$.info.version").isNotEmpty())
        .andExpect(jsonPath("$.info.version").value(not("unknown version")))
        .andExpect(jsonPath("$.info.license.name").value("Apache License, Version 2.0"))
        .andExpect(jsonPath("$.info.contact.url").value("https://manifoldcf.apache.org/"))
        .andExpect(jsonPath("$.security[0].basicAuth").exists())
        .andExpect(jsonPath("$.components.securitySchemes.basicAuth.type").value("http"))
        .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"))
        // System & discovery endpoints (health explicitly overrides security as public)
        .andExpect(jsonPath("$.paths['/api/v2/health'].get.security").value(empty()))
        .andExpect(jsonPath("$.paths['/api/v2/metrics'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/auth/me'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connectors/{connectorType}'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/authorization-domains'].get").exists())
        // All 7 connection/authority resource collections + maintenance actions
        .andExpect(jsonPath("$.paths['/api/v2/repository-connections']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/repository-connections/{name}/clear-history'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/output-connections']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/output-connections/{name}/clear-versions'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/output-connections/{name}/remove-all'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/transformation-connections']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/authority-connections']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/authority-groups']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/mapping-connections']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/notification-connections']").exists())
        // Jobs & lifecycle endpoints
        .andExpect(jsonPath("$.paths['/api/v2/jobs']").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/statuses'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/start'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/start-minimal'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/stop'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/pause'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/resume'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/restart'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/restart-minimal'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/jobs/{id}/reseed'].post").exists())
        // Reports endpoints
        .andExpect(jsonPath("$.paths['/api/v2/reports/activities/{connectionName}'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/reports/queue/{connectionName}'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/reports/history/{connectionName}'].get").exists())
        // Dynamic native connector UI bridge endpoints
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/connection/render'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/connection/process'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/connection/view'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/job/render'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/job/process'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v2/connector-ui/job/view'].post").exists())
        // GitOps Config-as-Code endpoints
        .andExpect(jsonPath("$.paths['/api/v2/config/export'].get").exists())
        .andExpect(jsonPath("$.paths['/api/v2/config/import'].post").exists());

    mockMvc.perform(get("/api/v2/openapi.yaml").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("openapi:")))
        .andExpect(content().string(containsString("Apache ManifoldCF REST API v2")))
        .andExpect(content().string(containsString("/api/v2/config/import")))
        .andExpect(content().string(containsString("/api/v2/connector-ui/connection/render")))
        .andExpect(content().string(containsString("/api/v2/reports/queue/{connectionName}")));
  }

  @Test
  void swaggerUiEndpointsRequireAuthAndServeUiWhenAuthenticated() throws Exception {
    mockMvc.perform(get("/api/v2/openapi.yaml"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/mcf-api-service/swagger-ui"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/mcf-api-service/swagger-ui/index.html"))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/mcf-api-service/swagger-ui").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isFound())
        .andExpect(header().string(HttpHeaders.LOCATION, containsString("/mcf-api-service/swagger-ui/index.html")));

    mockMvc.perform(get("/mcf-api-service/swagger-ui/index.html").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Swagger UI")));

    mockMvc.perform(get("/api/v2/openapi/swagger-config").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.url").value("/api/v2/openapi"));
  }

  @Test
  void modernUiAssetsAndConnectorsRegistryEndpointWork() throws Exception {
    when(service.listRegisteredConnectors(eq("repository"), any()))
        .thenReturn(new ResourceListResponse("connectors/repository", 1,
            List.of(Map.of("description", "File System", "class_name", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector"))));

    mockMvc.perform(get("/ui/index.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Apache ManifoldCF")))
        .andExpect(content().string(containsString("/ui/brand-mark.svg")));

    mockMvc.perform(get("/ui/login.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("/ui/brand-mark.svg")))
        .andExpect(content().string(containsString("autocomplete=\"current-password\"")));

    mockMvc.perform(get("/ui/brand-mark.svg"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<svg")));

    mockMvc.perform(get("/ui/login.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("/api/v2/metrics")));

    mockMvc.perform(get("/ui/styles.css"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("color-scheme")));

    mockMvc.perform(get("/ui/app.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("/api/v2/health")));

    mockMvc.perform(get("/ui/i18n.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("applyDomTranslations")));

    mockMvc.perform(get("/ui/visuals.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("renderPipelineDiagram")));

    mockMvc.perform(get("/api/v2/connectors/repository").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1))
        .andExpect(jsonPath("$.items[0].description").value("File System"));
  }

  @Test
  void jobStatusesAndReportsEndpointsWork() throws Exception {
    when(service.listJobStatuses(any()))
        .thenReturn(new ResourceListResponse("job-statuses", 1, List.of(Map.of("job_id", "7", "status", "done"))));
    when(service.getQueueReport(eq("FS"), anyMap(), any()))
        .thenReturn(new ResourceListResponse("reports/queue/FS", 1, List.of(Map.of("identifier", "/doc1", "state", "active"))));
    when(service.getHistoryReport(eq("FS"), anyMap(), any()))
        .thenReturn(new ResourceListResponse("reports/history/FS", 1, List.of(Map.of("activity", "fetch", "resultcode", "OK"))));

    mockMvc.perform(get("/api/v2/jobs/statuses").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].status").value("done"));

    mockMvc.perform(get("/api/v2/reports/queue/FS?report=document").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].identifier").value("/doc1"));

    mockMvc.perform(get("/api/v2/reports/history/FS?report=simple").header(HttpHeaders.AUTHORIZATION, validAuthHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].activity").value("fetch"));
  }
}
