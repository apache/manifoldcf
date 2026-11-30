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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigImportResult;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ConfigManifest;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Declarative Configuration-as-Code (GitOps) export and import endpoints for REST API v2.
 */
@RestController
@RequestMapping("/api/v2/config")
@Tag(name = "Configuration-as-Code", description = "Declarative YAML/JSON topology export and idempotent import with dry-run validation")
public class ConfigV2Controller {

  public static final String APPLICATION_YAML_VALUE = "application/yaml";

  private final ManifoldCFApiV2Service service;

  public ConfigV2Controller(final ManifoldCFApiV2Service service) {
    this.service = service;
  }

  @GetMapping(
      path = "/export",
      produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE, "text/yaml"})
  @Operation(
      summary = "Export complete ManifoldCF topology",
      description = "Exports authority groups, connections, and jobs as a declarative JSON or YAML manifest with obfuscated secrets masked.")
  public ResponseEntity<String> exportConfig(
      @Parameter(description = "Output format ('json' or 'yaml'); overrides Accept header when specified")
      @RequestParam(name = "format", required = false) final String format,
      @RequestHeader(name = HttpHeaders.ACCEPT, required = false) final String acceptHeader,
      final HttpServletRequest req) {

    final boolean yaml = "yaml".equalsIgnoreCase(format)
        || "yml".equalsIgnoreCase(format)
        || (format == null && acceptHeader != null && acceptHeader.toLowerCase().contains("yaml"));

    final ConfigManifest manifest = service.exportConfig(ConnectionsV2Controller.authorizer(req));
    final String body = service.serializeManifest(manifest, yaml);
    final MediaType mediaType = yaml ? MediaType.parseMediaType(APPLICATION_YAML_VALUE) : MediaType.APPLICATION_JSON;
    return ResponseEntity.ok().contentType(mediaType).body(body);
  }

  @PostMapping(
      path = "/import",
      consumes = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE, "text/yaml", MediaType.TEXT_PLAIN_VALUE},
      produces = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary = "Import declarative ManifoldCF topology",
      description = "Applies a JSON or YAML manifest idempotently in dependency order. Supports ${ENV_VAR} placeholders and dryRun validation.")
  public ResponseEntity<ConfigImportResult> importConfig(
      @Parameter(description = "When true, validates the manifest and reports planned changes without mutating state")
      @RequestParam(name = "dryRun", defaultValue = "false") final boolean dryRun,
      @RequestHeader(name = HttpHeaders.CONTENT_TYPE, required = false) final String contentType,
      @RequestBody final String rawManifest,
      final HttpServletRequest req) {

    final boolean yaml = (contentType != null && contentType.toLowerCase().contains("yaml"))
        || (rawManifest != null && !rawManifest.trim().startsWith("{"));

    final ConfigImportResult result = service.importConfig(
        rawManifest, yaml, dryRun, ConnectionsV2Controller.authorizer(req));
    return result.valid()
        ? ResponseEntity.ok(result)
        : ResponseEntity.badRequest().body(result);
  }
}
