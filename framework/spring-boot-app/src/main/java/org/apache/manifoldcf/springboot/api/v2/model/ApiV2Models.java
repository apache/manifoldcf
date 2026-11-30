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
package org.apache.manifoldcf.springboot.api.v2.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Data transfer records for Apache ManifoldCF REST API v2.
 */
public final class ApiV2Models {

  private ApiV2Models() {
  }

  /**
   * Supported ManifoldCF connection and group resource types in REST API v2.
   */
  public enum ResourceType {
    AUTHORITY_GROUPS("authority-groups", "authoritygroups", "authoritygroup", false),
    AUTHORITY_CONNECTIONS("authority-connections", "authorityconnections", "authorityconnection", true),
    MAPPING_CONNECTIONS("mapping-connections", "mappingconnections", "mappingconnection", true),
    REPOSITORY_CONNECTIONS("repository-connections", "repositoryconnections", "repositoryconnection", true),
    TRANSFORMATION_CONNECTIONS("transformation-connections", "transformationconnections", "transformationconnection", true),
    NOTIFICATION_CONNECTIONS("notification-connections", "notificationconnections", "notificationconnection", true),
    OUTPUT_CONNECTIONS("output-connections", "outputconnections", "outputconnection", true);

    private final String v2Path;
    private final String v1CollectionPath;
    private final String v1ElementKey;
    private final boolean supportsStatus;

    ResourceType(
        final String v2Path,
        final String v1CollectionPath,
        final String v1ElementKey,
        final boolean supportsStatus) {
      this.v2Path = v2Path;
      this.v1CollectionPath = v1CollectionPath;
      this.v1ElementKey = v1ElementKey;
      this.supportsStatus = supportsStatus;
    }

    public String v2Path() {
      return v2Path;
    }

    public String v1CollectionPath() {
      return v1CollectionPath;
    }

    public String v1ElementKey() {
      return v1ElementKey;
    }

    public boolean supportsStatus() {
      return supportsStatus;
    }
  }

  @Schema(description = "System health check response")
  public record HealthResponse(
      @Schema(description = "Overall service status", example = "UP") String status,
      @Schema(description = "Apache ManifoldCF version", example = "2.32-SNAPSHOT") String version,
      @Schema(description = "Whether Java virtual threads are active", example = "true") boolean virtualThreadsEnabled,
      @Schema(description = "Timestamp of the health check") Instant timestamp) {}

  @Schema(description = "Authenticated user profile, capabilities, and maintenance status")
  public record UserInfoResponse(
      @Schema(description = "Authenticated username", example = "admin") String username,
      @Schema(description = "RBAC capability flags for the authenticated user") Map<String, Boolean> capabilities,
      @Schema(description = "Whether ManifoldCF system maintenance is currently underway", example = "false") boolean maintenanceUnderway) {}

  @Schema(description = "System metrics summary")
  public record MetricsResponse(
      @Schema(description = "Timestamp of the snapshot") Instant timestamp,
      @Schema(description = "Resource counts keyed by entity type") Map<String, Integer> resources,
      @Schema(description = "JVM runtime metrics") Map<String, Object> jvm) {}

  @Schema(description = "Standardized collection response envelope")
  public record ResourceListResponse(
      @Schema(description = "Resource type identifier", example = "repository-connections") String resourceType,
      @Schema(description = "Number of returned items", example = "2") int count,
      @Schema(description = "Collection items") List<Map<String, Object>> items) {}

  @Schema(description = "Connection status response")
  public record ConnectionStatusResponse(
      @Schema(description = "Connection name", example = "FileSystemRepo") String name,
      @Schema(description = "Resource type", example = "repository-connections") String resourceType,
      @Schema(description = "Connection status reported by the connector", example = "Connection working") String status) {}

  @Schema(description = "Result of a job lifecycle action (start, stop, pause, resume, restart)")
  public record JobActionResponse(
      @Schema(description = "Job identifier", example = "1700000000000") String jobId,
      @Schema(description = "Action executed", example = "start") String action,
      @Schema(description = "Outcome status", example = "accepted") String status) {}

  @Schema(description = "Declarative Configuration-as-Code manifest for ManifoldCF topologies")
  public record ConfigManifest(
      @Schema(description = "Manifest schema version", example = "v2") String apiVersion,
      @Schema(description = "Export timestamp") Instant exportedAt,
      @Schema(description = "Authority groups") List<Map<String, Object>> authorityGroups,
      @Schema(description = "Mapping connections") List<Map<String, Object>> mappingConnections,
      @Schema(description = "Authority connections") List<Map<String, Object>> authorityConnections,
      @Schema(description = "Output connections") List<Map<String, Object>> outputConnections,
      @Schema(description = "Transformation connections") List<Map<String, Object>> transformationConnections,
      @Schema(description = "Notification connections") List<Map<String, Object>> notificationConnections,
      @Schema(description = "Repository connections") List<Map<String, Object>> repositoryConnections,
      @Schema(description = "Job definitions") List<Map<String, Object>> jobs) {}

  @Schema(description = "Result of applying or validating a single resource in a Config-as-Code import")
  public record ConfigImportEntryResult(
      @Schema(description = "Resource type", example = "repository-connections") String resourceType,
      @Schema(description = "Resource name or identifier", example = "FileSystemRepo") String identifier,
      @Schema(description = "Planned or executed action", example = "created") String action,
      @Schema(description = "Optional error or diagnostic message") String message) {}

  @Schema(description = "Result of a declarative Configuration-as-Code import")
  public record ConfigImportResult(
      @Schema(description = "Whether the request ran in dry-run validation mode", example = "true") boolean dryRun,
      @Schema(description = "Whether all resources succeeded or passed validation", example = "true") boolean valid,
      @Schema(description = "Total number of resources processed", example = "3") int totalProcessed,
      @Schema(description = "Per-resource outcomes") List<ConfigImportEntryResult> results) {}
}
