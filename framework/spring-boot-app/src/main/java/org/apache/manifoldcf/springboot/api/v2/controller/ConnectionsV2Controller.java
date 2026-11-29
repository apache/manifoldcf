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
package org.apache.manifoldcf.springboot.api.v2.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.springboot.api.v2.exception.ApiV2Exception;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConnectionStatusResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceType;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2AuthenticationFilter;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API v2 CRUD and status endpoints for all ManifoldCF connection and authority group types.
 */
@RestController
@RequestMapping(path = "/api/v2", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Connections & Authority Groups", description = "CRUD and status operations for ManifoldCF connections and authority groups")
public class ConnectionsV2Controller {

  private final ManifoldCFApiV2Service service;

  public ConnectionsV2Controller(final ManifoldCFApiV2Service service) {
    this.service = service;
  }

  // ---- Registered Connectors Metadata ----

  @GetMapping("/connectors/{connectorType}")
  @Operation(
      summary = "List registered connector implementations",
      description = "Returns installed connector classes for a given type (repository, output, transformation, authority, mapping, notification).")
  public ResourceListResponse listRegisteredConnectors(
      @Parameter(description = "Connector category (repository, output, transformation, authority, mapping, notification)")
      @PathVariable final String connectorType,
      final HttpServletRequest req) {
    return service.listRegisteredConnectors(connectorType, authorizer(req));
  }

  @GetMapping("/authorization-domains")
  @Operation(
      summary = "List registered authorization domains",
      description = "Returns installed authorization domains available when configuring authority connections.")
  public ResourceListResponse listAuthorizationDomains(final HttpServletRequest req) {
    return service.listAuthorizationDomains(authorizer(req));
  }

  // ---- Repository Connections ----

  @GetMapping("/repository-connections")
  @Operation(summary = "List repository connections", description = "Returns all repository connections with obfuscated secrets masked.")
  public ResourceListResponse listRepositoryConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.REPOSITORY_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/repository-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create a repository connection")
  @ApiResponses({@ApiResponse(responseCode = "201", description = "Created"), @ApiResponse(responseCode = "409", description = "Already exists")})
  public ResponseEntity<Map<String, Object>> createRepositoryConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.REPOSITORY_CONNECTIONS, service.createResource(ResourceType.REPOSITORY_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/repository-connections/{name}")
  @Operation(summary = "Get a repository connection by name")
  public Map<String, Object> getRepositoryConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.REPOSITORY_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/repository-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update a repository connection")
  public Map<String, Object> upsertRepositoryConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.REPOSITORY_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/repository-connections/{name}")
  @Operation(summary = "Delete a repository connection")
  @ApiResponse(responseCode = "204", description = "Deleted")
  public ResponseEntity<Void> deleteRepositoryConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.REPOSITORY_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/repository-connections/{name}/status")
  @Operation(summary = "Check repository connection status")
  public ConnectionStatusResponse statusRepositoryConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.REPOSITORY_CONNECTIONS, name, authorizer(req));
  }

  @PostMapping("/repository-connections/{name}/clear-history")
  @Operation(summary = "Clear repository connection history")
  public ResponseEntity<Void> clearRepositoryHistory(@PathVariable final String name, final HttpServletRequest req) {
    service.clearRepositoryHistory(name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  // ---- Output Connections ----

  @GetMapping("/output-connections")
  @Operation(summary = "List output connections")
  public ResourceListResponse listOutputConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.OUTPUT_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/output-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create an output connection")
  public ResponseEntity<Map<String, Object>> createOutputConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.OUTPUT_CONNECTIONS, service.createResource(ResourceType.OUTPUT_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/output-connections/{name}")
  @Operation(summary = "Get an output connection by name")
  public Map<String, Object> getOutputConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.OUTPUT_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/output-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update an output connection")
  public Map<String, Object> upsertOutputConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.OUTPUT_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/output-connections/{name}")
  @Operation(summary = "Delete an output connection")
  public ResponseEntity<Void> deleteOutputConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.OUTPUT_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/output-connections/{name}/status")
  @Operation(summary = "Check output connection status")
  public ConnectionStatusResponse statusOutputConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.OUTPUT_CONNECTIONS, name, authorizer(req));
  }

  @PostMapping("/output-connections/{name}/clear-versions")
  @Operation(summary = "Re-ingest all documents for an output connection (clear versions)")
  public ResponseEntity<Void> clearOutputVersions(@PathVariable final String name, final HttpServletRequest req) {
    service.clearOutputVersions(name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @PostMapping({"/output-connections/{name}/clear-history", "/output-connections/{name}/remove-all"})
  @Operation(summary = "Remove all document records for an output connection")
  public ResponseEntity<Void> clearOutputHistory(@PathVariable final String name, final HttpServletRequest req) {
    service.clearOutputHistory(name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  // ---- Transformation Connections ----

  @GetMapping("/transformation-connections")
  @Operation(summary = "List transformation connections")
  public ResourceListResponse listTransformationConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.TRANSFORMATION_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/transformation-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create a transformation connection")
  public ResponseEntity<Map<String, Object>> createTransformationConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.TRANSFORMATION_CONNECTIONS, service.createResource(ResourceType.TRANSFORMATION_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/transformation-connections/{name}")
  @Operation(summary = "Get a transformation connection by name")
  public Map<String, Object> getTransformationConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.TRANSFORMATION_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/transformation-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update a transformation connection")
  public Map<String, Object> upsertTransformationConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.TRANSFORMATION_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/transformation-connections/{name}")
  @Operation(summary = "Delete a transformation connection")
  public ResponseEntity<Void> deleteTransformationConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.TRANSFORMATION_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/transformation-connections/{name}/status")
  @Operation(summary = "Check transformation connection status")
  public ConnectionStatusResponse statusTransformationConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.TRANSFORMATION_CONNECTIONS, name, authorizer(req));
  }

  // ---- Authority Connections ----

  @GetMapping("/authority-connections")
  @Operation(summary = "List authority connections")
  public ResourceListResponse listAuthorityConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.AUTHORITY_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/authority-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create an authority connection")
  public ResponseEntity<Map<String, Object>> createAuthorityConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.AUTHORITY_CONNECTIONS, service.createResource(ResourceType.AUTHORITY_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/authority-connections/{name}")
  @Operation(summary = "Get an authority connection by name")
  public Map<String, Object> getAuthorityConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.AUTHORITY_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/authority-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update an authority connection")
  public Map<String, Object> upsertAuthorityConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.AUTHORITY_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/authority-connections/{name}")
  @Operation(summary = "Delete an authority connection")
  public ResponseEntity<Void> deleteAuthorityConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.AUTHORITY_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/authority-connections/{name}/status")
  @Operation(summary = "Check authority connection status")
  public ConnectionStatusResponse statusAuthorityConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.AUTHORITY_CONNECTIONS, name, authorizer(req));
  }

  // ---- Authority Groups ----

  @GetMapping("/authority-groups")
  @Operation(summary = "List authority groups")
  public ResourceListResponse listAuthorityGroups(final HttpServletRequest req) {
    return service.listResources(ResourceType.AUTHORITY_GROUPS, authorizer(req));
  }

  @PostMapping(path = "/authority-groups", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create an authority group")
  public ResponseEntity<Map<String, Object>> createAuthorityGroup(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.AUTHORITY_GROUPS, service.createResource(ResourceType.AUTHORITY_GROUPS, body, authorizer(req)));
  }

  @GetMapping("/authority-groups/{name}")
  @Operation(summary = "Get an authority group by name")
  public Map<String, Object> getAuthorityGroup(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.AUTHORITY_GROUPS, name, authorizer(req));
  }

  @PutMapping(path = "/authority-groups/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update an authority group")
  public Map<String, Object> upsertAuthorityGroup(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.AUTHORITY_GROUPS, name, body, authorizer(req));
  }

  @DeleteMapping("/authority-groups/{name}")
  @Operation(summary = "Delete an authority group")
  public ResponseEntity<Void> deleteAuthorityGroup(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.AUTHORITY_GROUPS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  // ---- Mapping Connections ----

  @GetMapping("/mapping-connections")
  @Operation(summary = "List user mapping connections")
  public ResourceListResponse listMappingConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.MAPPING_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/mapping-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create a user mapping connection")
  public ResponseEntity<Map<String, Object>> createMappingConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.MAPPING_CONNECTIONS, service.createResource(ResourceType.MAPPING_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/mapping-connections/{name}")
  @Operation(summary = "Get a user mapping connection by name")
  public Map<String, Object> getMappingConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.MAPPING_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/mapping-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update a user mapping connection")
  public Map<String, Object> upsertMappingConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.MAPPING_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/mapping-connections/{name}")
  @Operation(summary = "Delete a user mapping connection")
  public ResponseEntity<Void> deleteMappingConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.MAPPING_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/mapping-connections/{name}/status")
  @Operation(summary = "Check user mapping connection status")
  public ConnectionStatusResponse statusMappingConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.MAPPING_CONNECTIONS, name, authorizer(req));
  }

  // ---- Notification Connections ----

  @GetMapping("/notification-connections")
  @Operation(summary = "List notification connections")
  public ResourceListResponse listNotificationConnections(final HttpServletRequest req) {
    return service.listResources(ResourceType.NOTIFICATION_CONNECTIONS, authorizer(req));
  }

  @PostMapping(path = "/notification-connections", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create a notification connection")
  public ResponseEntity<Map<String, Object>> createNotificationConnection(
      @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return created(ResourceType.NOTIFICATION_CONNECTIONS, service.createResource(ResourceType.NOTIFICATION_CONNECTIONS, body, authorizer(req)));
  }

  @GetMapping("/notification-connections/{name}")
  @Operation(summary = "Get a notification connection by name")
  public Map<String, Object> getNotificationConnection(@PathVariable final String name, final HttpServletRequest req) {
    return service.getResource(ResourceType.NOTIFICATION_CONNECTIONS, name, authorizer(req));
  }

  @PutMapping(path = "/notification-connections/{name}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create or update a notification connection")
  public Map<String, Object> upsertNotificationConnection(
      @PathVariable final String name, @RequestBody final Map<String, Object> body, final HttpServletRequest req) {
    return service.upsertResource(ResourceType.NOTIFICATION_CONNECTIONS, name, body, authorizer(req));
  }

  @DeleteMapping("/notification-connections/{name}")
  @Operation(summary = "Delete a notification connection")
  public ResponseEntity<Void> deleteNotificationConnection(@PathVariable final String name, final HttpServletRequest req) {
    service.deleteResource(ResourceType.NOTIFICATION_CONNECTIONS, name, authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/notification-connections/{name}/status")
  @Operation(summary = "Check notification connection status")
  public ConnectionStatusResponse statusNotificationConnection(
      @Parameter(description = "Connection name") @PathVariable final String name, final HttpServletRequest req) {
    return service.getConnectionStatus(ResourceType.NOTIFICATION_CONNECTIONS, name, authorizer(req));
  }

  private ResponseEntity<Map<String, Object>> created(final ResourceType type, final Map<String, Object> resource) {
    final Object name = resource.get("name");
    final String encoded = name != null ? URLEncoder.encode(name.toString(), StandardCharsets.UTF_8).replace("+", "%20") : "";
    return ResponseEntity.created(URI.create("/api/v2/" + type.v2Path() + "/" + encoded)).body(resource);
  }

  static IAuthorizer authorizer(final HttpServletRequest req) {
    final Object attr = req.getAttribute(ApiV2AuthenticationFilter.AUTHORIZER_ATTR);
    if (attr instanceof IAuthorizer auth) {
      return auth;
    }
    throw new ApiV2Exception(HttpStatus.UNAUTHORIZED, "Unauthorized", "Missing authenticated API context.");
  }
}
