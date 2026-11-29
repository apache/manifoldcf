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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.springboot.api.v2.exception.ApiV2Exception;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigManifest;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConnectionStatusResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.JobActionResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceType;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Dedicated unit tests for {@link ManifoldCFApiV2Service} covering resource mapping,
 * job lifecycle translation, YAML/JSON Config-as-Code serialization, dry-run validation,
 * and error handling.
 */
class ManifoldCFApiV2ServiceTest {

  private static final IAuthorizer ALLOW_ALL = (tc, capability) -> true;

  private InMemoryStubService service;

  @BeforeEach
  void setUp() {
    service = new InMemoryStubService();
  }

  @Test
  void listAndGetResourcesUnwrapSingleAndMultipleItems() {
    service.readResponses.put("repositoryconnections", Map.of(
        "repositoryconnection", List.of(
            Map.of("name", "RepoA"),
            Map.of("name", "RepoB"))));
    service.readResponses.put("repositoryconnections/RepoA", Map.of(
        "repositoryconnection", Map.of("name", "RepoA", "description", "Primary")));

    final ResourceListResponse list = service.listResources(ResourceType.REPOSITORY_CONNECTIONS, ALLOW_ALL);
    assertEquals("repository-connections", list.resourceType());
    assertEquals(2, list.count());
    assertEquals("RepoA", list.items().get(0).get("name"));

    final Map<String, Object> single = service.getResource(ResourceType.REPOSITORY_CONNECTIONS, "RepoA", ALLOW_ALL);
    assertEquals("Primary", single.get("description"));
  }

  @Test
  void listResourcesNormalizesManifoldCfChildrenAst() {
    service.readResponses.put("repositoryconnections", Map.of(
        "repositoryconnection", List.of(Map.of(
            "_children_", List.of(
                Map.of("_type_", "name", "_value_", "FS"),
                Map.of("_type_", "class_name", "_value_", "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector"),
                Map.of("_type_", "max_connections", "_value_", "10"),
                Map.of("_type_", "description", "_value_", "File System Repo"))))));

    final ResourceListResponse list = service.listResources(ResourceType.REPOSITORY_CONNECTIONS, ALLOW_ALL);
    assertEquals(1, list.count());
    assertEquals("FS", list.items().get(0).get("name"));
    assertEquals("File System Repo", list.items().get(0).get("description"));
    assertEquals("10", list.items().get(0).get("max_connections"));
  }

  @Test
  void createResourceRejectsMissingName() {
    final ApiV2Exception ex = assertThrows(ApiV2Exception.class,
        () -> service.createResource(ResourceType.OUTPUT_CONNECTIONS, Map.of("description", "No name"), ALLOW_ALL));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void upsertResourceEncodesNamesMatchingManifoldCfApiPathRules() {
    final String name = "My CMIS v1.1/Repo";
    final String encoded = "My CMIS v1..1.+Repo";
    service.readResponses.put("repositoryconnections/" + encoded, Map.of(
        "repositoryconnection", Map.of("name", name)));

    final Map<String, Object> saved = service.upsertResource(
        ResourceType.REPOSITORY_CONNECTIONS, name, Map.of("name", name), ALLOW_ALL);
    assertEquals(name, saved.get("name"));
    assertEquals(List.of("repositoryconnections/" + encoded), service.writePaths);
  }

  @Test
  void authorityGroupStatusThrowsBadRequest() {
    final ApiV2Exception ex = assertThrows(ApiV2Exception.class,
        () -> service.getConnectionStatus(ResourceType.AUTHORITY_GROUPS, "GroupA", ALLOW_ALL));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void connectionStatusReturnsConnectorResult() {
    service.readResponses.put("status/outputconnections/SolrOut", Map.of("check_result", "Connection working"));
    final ConnectionStatusResponse status = service.getConnectionStatus(ResourceType.OUTPUT_CONNECTIONS, "SolrOut", ALLOW_ALL);
    assertEquals("SolrOut", status.name());
    assertEquals("output-connections", status.resourceType());
    assertEquals("Connection working", status.status());
  }

  @Test
  void jobActionsMapToCorrectV1Commands() {
    for (final String action : List.of(
        "start", "start-minimal", "stop", "pause", "resume", "restart", "restart-minimal", "reseed")) {
      final JobActionResponse res = service.executeJobAction("99", action, ALLOW_ALL);
      assertEquals("99", res.jobId());
      assertEquals(action, res.action());
      assertEquals("accepted", res.status());
    }
    assertEquals(
        List.of(
            "start/99", "startminimal/99", "abort/99", "pause/99",
            "resume/99", "restart/99", "restartminimal/99", "reseed/99"),
        service.writePaths);

    final ApiV2Exception ex = assertThrows(ApiV2Exception.class,
        () -> service.executeJobAction("99", "explode", ALLOW_ALL));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void serializeManifestSupportsJsonAndYaml() {
    final ConfigManifest manifest = new ConfigManifest(
        "v2",
        Instant.parse("2026-11-25T15:00:00Z"),
        List.of(Map.of("name", "DefaultGroup")),
        List.of(),
        List.of(),
        List.of(Map.of("name", "NullOut")),
        List.of(),
        List.of(),
        List.of(Map.of("name", "FileRepo")),
        List.of(Map.of("id", "10", "description", "Crawl")));

    final String json = service.serializeManifest(manifest, false);
    assertTrue(json.contains("\"apiVersion\" : \"v2\""));
    assertTrue(json.contains("\"FileRepo\""));

    final String yaml = service.serializeManifest(manifest, true);
    assertTrue(yaml.contains("apiVersion: \"v2\""));
    assertTrue(yaml.contains("DefaultGroup"));
    assertTrue(yaml.contains("FileRepo"));
  }

  @Test
  void importConfigDryRunValidatesAndPreservesDependencyOrder() {
    final String yaml = """
        apiVersion: v2
        authorityGroups:
          - name: Group1
        outputConnections:
          - name: Out1
        repositoryConnections:
          - name: Repo1
            password: ${NON_EXISTENT_ENV_VAR_FOR_TEST}
        jobs:
          - description: CrawlJob
        """;

    final ConfigImportResult dryRun = service.importConfig(yaml, true, true, ALLOW_ALL);
    assertTrue(dryRun.dryRun());
    assertTrue(dryRun.valid());
    assertEquals(4, dryRun.totalProcessed());
    assertEquals("authority-groups", dryRun.results().get(0).resourceType());
    assertEquals("output-connections", dryRun.results().get(1).resourceType());
    assertEquals("repository-connections", dryRun.results().get(2).resourceType());
    assertEquals("jobs", dryRun.results().get(3).resourceType());
    assertTrue(service.writePaths.isEmpty(), "Dry-run must not perform any writes");
  }

  @Test
  void importConfigReportsValidationErrorsForInvalidEntries() {
    final String invalidYaml = """
        apiVersion: v2
        repositoryConnections:
          - description: MissingName
        """;

    final ConfigImportResult res = service.importConfig(invalidYaml, true, true, ALLOW_ALL);
    assertFalse(res.valid());
    assertEquals(1, res.totalProcessed());
    assertEquals("error", res.results().get(0).action());
  }

  @Test
  void reportsPopulateDefaultJobsStatesStatusesAndActivitiesWhenOmitted() {
    service.readResponses.put("repositoryconnectionjobs/FS", Map.of(
        "job", List.of(Map.of("id", "101"))));
    service.readResponses.put("repositoryconnectionqueue/FS", Map.of(
        "row", List.of(Map.of("column", List.of(Map.of("name", "identifier", "value", "/tmp/a.txt"))))));
    service.readResponses.put("repositoryconnectionactivities/FS", Map.of(
        "activity", List.of("job start", "read document")));
    service.readResponses.put("repositoryconnectionhistory/FS", Map.of(
        "row", List.of(Map.of("column", List.of(Map.of("name", "activity", "value", "read document"))))));

    final ResourceListResponse queue = service.getQueueReport("FS", Map.of("report", List.of("document")), ALLOW_ALL);
    assertEquals(1, queue.count());
    assertEquals(List.of("101"), service.lastReadParams.get("job"));
    assertTrue(service.lastReadParams.get("statematch").contains("previouslyprocessed"));
    assertTrue(service.lastReadParams.get("statusmatch").contains("inactive"));

    final ResourceListResponse history = service.getHistoryReport("FS", Map.of("report", List.of("simple")), ALLOW_ALL);
    assertEquals(1, history.count());
    assertEquals(List.of("job start", "read document"), service.lastReadParams.get("activity"));
  }

  @Test
  void importConfigRejectsEmptyOrMalformedManifest() {
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiV2Exception.class, () -> service.importConfig("   ", false, true, ALLOW_ALL)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST,
        assertThrows(ApiV2Exception.class, () -> service.importConfig("{not-valid-json", false, true, ALLOW_ALL)).getStatus());
  }

  private static class InMemoryStubService extends ManifoldCFApiV2Service {
    final Map<String, Map<String, Object>> readResponses = new LinkedHashMap<>();
    final List<String> writePaths = new ArrayList<>();
    Map<String, List<String>> lastReadParams = Map.of();

    @Override
    protected Map<String, Object> executeRead(
        final String path,
        final Map<String, List<String>> queryParams,
        final IAuthorizer authorizer) {
      if (queryParams != null) {
        lastReadParams = queryParams;
      }
      final Map<String, Object> res = readResponses.get(path);
      if (res == null) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Not found: " + path);
      }
      return res;
    }

    @Override
    protected Map<String, Object> executeWrite(
        final String path,
        final Map<String, Object> body,
        final IAuthorizer authorizer) {
      writePaths.add(path);
      return body;
    }

    @Override
    protected Map<String, Object> executePost(
        final String path,
        final Map<String, Object> body,
        final IAuthorizer authorizer) {
      writePaths.add("POST:" + path);
      return Map.of("job_id", "100");
    }

    @Override
    protected void executeDelete(final String path, final IAuthorizer authorizer) {
      writePaths.add("DELETE:" + path);
    }
  }
}
