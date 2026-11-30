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
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.apache.manifoldcf.core.system.ManifoldCF;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.HealthResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.MetricsResponse;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.UserInfoResponse;
import org.apache.manifoldcf.springboot.api.v2.security.ApiV2AuthenticationFilter;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * System health and operational metrics endpoints for REST API v2.
 */
@RestController
@RequestMapping(path = "/api/v2", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "System", description = "System health and operational metrics")
public class SystemV2Controller {

  private final ManifoldCFApiV2Service service;

  public SystemV2Controller(final ManifoldCFApiV2Service service) {
    this.service = service;
  }

  @GetMapping("/health")
  @SecurityRequirements
  @Operation(
      summary = "System health check",
      description = "Lightweight liveness/readiness endpoint returning service status and ManifoldCF version.")
  public HealthResponse health() {
    return new HealthResponse(
        "UP",
        resolveVersion(),
        Thread.currentThread().isVirtual(),
        Instant.now());
  }

  public static String resolveVersion() {
    final String mcfVersion = ManifoldCF.getMcfVersion();
    if (mcfVersion != null && !mcfVersion.isBlank() && !"unknown version".equalsIgnoreCase(mcfVersion.trim())) {
      return mcfVersion;
    }
    final Package pkg = SystemV2Controller.class.getPackage();
    if (pkg != null && pkg.getImplementationVersion() != null && !pkg.getImplementationVersion().isBlank()) {
      return pkg.getImplementationVersion();
    }
    return "2.32-SNAPSHOT";
  }

  @GetMapping("/metrics")
  @Operation(
      summary = "System metrics snapshot",
      description = "Returns counts of configured ManifoldCF connections and jobs alongside JVM runtime metrics.")
  public MetricsResponse metrics(final HttpServletRequest req) {
    return service.getMetrics(ConnectionsV2Controller.authorizer(req));
  }

  @GetMapping("/auth/me")
  @Operation(
      summary = "Authenticated user capabilities and maintenance state",
      description = "Returns the authenticated username, ManifoldCF RBAC capability flags, and whether system maintenance is underway.")
  public UserInfoResponse currentUser(final HttpServletRequest req) {
    final Object attr = req.getAttribute(ApiV2AuthenticationFilter.USERNAME_ATTR);
    final String username = attr != null ? attr.toString() : "anonymous";
    return service.getCurrentUserInfo(username, ConnectionsV2Controller.authorizer(req));
  }
}
