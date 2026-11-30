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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.springboot.ManifoldCFHealthIndicator;
import org.apache.manifoldcf.springboot.ManifoldCFLifecycle;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportEntryResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigManifest;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.JobActionResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2Authenticator;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Dedicated tests for Jobs v2, Configuration-as-Code v2, and {@link ManifoldCFHealthIndicator}.
 */
@SpringBootTest(properties = "manifoldcf.bootstrap.enabled=false")
@AutoConfigureMockMvc
class JobsAndConfigV2ControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private ApiV2Authenticator authenticator;

  @MockitoBean
  private ManifoldCFApiV2Service service;

  private String authHeader;

  @BeforeEach
  void setUp() throws Exception {
    authHeader = "Basic " + Base64.getEncoder().encodeToString("admin:secret".getBytes(StandardCharsets.UTF_8));
    when(authenticator.authenticate("admin", "secret")).thenReturn((tc, cap) -> true);
  }

  @Test
  void allJobCrudAndLifecycleEndpointsRespondCorrectly() throws Exception {
    final Map<String, Object> job = Map.of("id", "7", "description", "Daily Crawl");
    when(service.listJobs(any())).thenReturn(new ResourceListResponse("jobs", 1, List.of(job)));
    when(service.getJob(eq("7"), any())).thenReturn(job);
    when(service.updateJob(eq("7"), anyMap(), any())).thenReturn(job);
    doNothing().when(service).deleteJob(eq("7"), any());

    mockMvc.perform(get("/api/v2/jobs").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1));

    mockMvc.perform(get("/api/v2/jobs/7").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.description").value("Daily Crawl"));

    mockMvc.perform(put("/api/v2/jobs/7")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"description\":\"Daily Crawl\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value("7"));

    for (final String action : List.of(
        "start", "start-minimal", "stop", "pause", "resume", "restart", "restart-minimal", "reseed")) {
      when(service.executeJobAction(eq("7"), eq(action), any()))
          .thenReturn(new JobActionResponse("7", action, "accepted"));
      mockMvc.perform(post("/api/v2/jobs/7/" + action).header(HttpHeaders.AUTHORIZATION, authHeader))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.action").value(action));
    }

    mockMvc.perform(delete("/api/v2/jobs/7").header(HttpHeaders.AUTHORIZATION, authHeader))
        .andExpect(status().isNoContent());
  }

  @Test
  void configExportSupportsAcceptHeaderAndJsonFormat() throws Exception {
    final ConfigManifest manifest = new ConfigManifest(
        "v2", Instant.now(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    when(service.exportConfig(any())).thenReturn(manifest);
    when(service.serializeManifest(eq(manifest), eq(false))).thenReturn("{\"apiVersion\":\"v2\"}");
    when(service.serializeManifest(eq(manifest), eq(true))).thenReturn("apiVersion: \"v2\"\n");

    mockMvc.perform(get("/api/v2/config/export")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(content().string(containsString("\"apiVersion\":\"v2\"")));

    mockMvc.perform(get("/api/v2/config/export")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .accept("application/yaml"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("application/yaml"))
        .andExpect(content().string(containsString("apiVersion")));
  }

  @Test
  void configImportReturns400WhenValidationFails() throws Exception {
    when(service.importConfig(anyString(), eq(false), eq(false), any()))
        .thenReturn(new ConfigImportResult(false, false, 1,
            List.of(new ConfigImportEntryResult("repository-connections", "<missing>", "error", "Missing name"))));

    mockMvc.perform(post("/api/v2/config/import")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"repositoryConnections\":[{}]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.valid").value(false))
        .andExpect(jsonPath("$.results[0].action").value("error"));
  }

  @Test
  void reportsEndpointsForwardExtendedLegacyFilters() throws Exception {
    when(service.getQueueReport(eq("FS"), anyMap(), any()))
        .thenReturn(new ResourceListResponse("document-report", 1, List.of(Map.of("identifier", "file:/a.txt"))));
    when(service.getHistoryReport(eq("FS"), anyMap(), any()))
        .thenReturn(new ResourceListResponse("history-report", 1, List.of(Map.of("activity", "fetch"))));

    mockMvc.perform(get("/api/v2/reports/queue/FS")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .param("report", "status")
            .param("job", "7")
            .param("statematch", "active")
            .param("statusmatch", "pending")
            .param("idbucket", "(.*)")
            .param("sortcolumn", "idbucket")
            .param("sortcolumn_direction", "ascending")
            .param("startrow", "10")
            .param("rowcount", "25"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1));

    mockMvc.perform(get("/api/v2/reports/history/FS")
            .header(HttpHeaders.AUTHORIZATION, authHeader)
            .param("report", "result")
            .param("starttime", "1700000000000")
            .param("endtime", "1700003600000")
            .param("activity", "fetch")
            .param("entitymatch", ".*\\.pdf")
            .param("resultcodematch", "OK")
            .param("idbucket", "(.*)")
            .param("resultcodebucket", "(.*)")
            .param("interval", "300000")
            .param("sortcolumn", "eventcount")
            .param("sortcolumn_direction", "descending")
            .param("startrow", "0")
            .param("rowcount", "50"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1));
  }

  @Test
  void healthIndicatorReflectsLifecycleStates() {
    final ManifoldCFLifecycle lifecycle = mock(ManifoldCFLifecycle.class);
    final ManifoldCFHealthIndicator indicator = new ManifoldCFHealthIndicator(lifecycle);

    when(lifecycle.isBootstrapEnabled()).thenReturn(false);
    assertEquals(Status.UP, indicator.health().getStatus());

    when(lifecycle.isBootstrapEnabled()).thenReturn(true);
    when(lifecycle.isRunning()).thenReturn(true);
    when(lifecycle.isDaemonAlive()).thenReturn(true);
    assertEquals(Status.UP, indicator.health().getStatus());

    when(lifecycle.isDaemonAlive()).thenReturn(false);
    assertEquals(Status.DOWN, indicator.health().getStatus());
  }
}
