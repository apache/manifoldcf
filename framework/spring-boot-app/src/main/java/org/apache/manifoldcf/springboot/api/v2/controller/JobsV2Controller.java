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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.JobActionResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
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
 * REST API v2 CRUD and lifecycle operations for ManifoldCF crawl jobs.
 */
@RestController
@RequestMapping(path = "/api/v2/jobs", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Jobs", description = "CRUD and lifecycle management for ManifoldCF crawl jobs")
public class JobsV2Controller {

  private final ManifoldCFApiV2Service service;

  public JobsV2Controller(final ManifoldCFApiV2Service service) {
    this.service = service;
  }

  @GetMapping
  @Operation(summary = "List all jobs")
  public ResourceListResponse listJobs(final HttpServletRequest req) {
    return service.listJobs(ConnectionsV2Controller.authorizer(req));
  }

  @GetMapping("/statuses")
  @Operation(summary = "List runtime status of all jobs", description = "Returns live status and document counts for all configured jobs.")
  public ResourceListResponse listJobStatuses(final HttpServletRequest req) {
    return service.listJobStatuses(ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Create a new job")
  @ApiResponse(responseCode = "201", description = "Job created")
  public ResponseEntity<Map<String, Object>> createJob(
      @RequestBody final Map<String, Object> body,
      final HttpServletRequest req) {
    final Map<String, Object> created = service.createJob(body, ConnectionsV2Controller.authorizer(req));
    final Object id = created.get("id");
    final URI location = URI.create("/api/v2/jobs/" + (id != null ? id.toString() : ""));
    return ResponseEntity.created(location).body(created);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Get a job by ID")
  public Map<String, Object> getJob(
      @Parameter(description = "Job identifier") @PathVariable final String id,
      final HttpServletRequest req) {
    return service.getJob(id, ConnectionsV2Controller.authorizer(req));
  }

  @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Update an existing job")
  public Map<String, Object> updateJob(
      @PathVariable final String id,
      @RequestBody final Map<String, Object> body,
      final HttpServletRequest req) {
    return service.updateJob(id, body, ConnectionsV2Controller.authorizer(req));
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Delete a job")
  @ApiResponse(responseCode = "204", description = "Job deleted")
  public ResponseEntity<Void> deleteJob(@PathVariable final String id, final HttpServletRequest req) {
    service.deleteJob(id, ConnectionsV2Controller.authorizer(req));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{id}/status")
  @Operation(summary = "Get runtime status of a job")
  public Map<String, Object> getJobStatus(@PathVariable final String id, final HttpServletRequest req) {
    return service.getJobStatus(id, ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/start")
  @Operation(summary = "Start a job")
  public JobActionResponse startJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "start", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/start-minimal")
  @Operation(summary = "Start a job in minimal mode")
  public JobActionResponse startMinimalJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "start-minimal", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/stop")
  @Operation(summary = "Stop (abort) a running job")
  public JobActionResponse stopJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "stop", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/pause")
  @Operation(summary = "Pause a running job")
  public JobActionResponse pauseJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "pause", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/resume")
  @Operation(summary = "Resume a paused job")
  public JobActionResponse resumeJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "resume", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/restart")
  @Operation(summary = "Restart a job")
  public JobActionResponse restartJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "restart", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/restart-minimal")
  @Operation(summary = "Restart a job in minimal mode")
  public JobActionResponse restartMinimalJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "restart-minimal", ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping("/{id}/reseed")
  @Operation(summary = "Reset seeding for a job")
  public JobActionResponse reseedJob(@PathVariable final String id, final HttpServletRequest req) {
    return service.executeJobAction(id, "reseed", ConnectionsV2Controller.authorizer(req));
  }
}
