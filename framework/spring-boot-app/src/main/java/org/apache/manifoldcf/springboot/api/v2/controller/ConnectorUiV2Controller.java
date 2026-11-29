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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.ConnectionUiResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.ConnectionViewResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobStageSpecRequest;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobUiResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ConnectorUiV2Service.JobViewResponse;
import org.apache.manifoldcf.ui.passwords.PasswordMapper;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dynamic Connector UI endpoints exposing each installed connector's native configuration
 * and job specification panels to the modern Admin Console.
 */
@RestController
@RequestMapping(path = "/api/v2/connector-ui", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Connector UI", description = "Dynamic connector-specific configuration and job specification panels")
public class ConnectorUiV2Controller {

  private static final String SESSION_PW_MAPPER = "mcf.api.v2.passwordMapper";

  private final ConnectorUiV2Service service;

  public ConnectorUiV2Controller(final ConnectorUiV2Service service) {
    this.service = service;
  }

  public record ConnectionRenderRequest(
      String resourceType,
      String className,
      String connectionName,
      Map<String, Object> configuration,
      String activeTab) {}

  public record ConnectionProcessRequest(
      String resourceType,
      String className,
      String connectionName,
      Map<String, Object> configuration,
      Map<String, List<String>> formFields,
      Map<String, String> binaryFieldsBase64,
      String nextTab) {}

  public record JobRenderRequest(
      String jobId,
      String repositoryConnectionName,
      Map<String, Object> documentSpecification,
      List<JobStageSpecRequest> stages,
      String activeTab,
      Integer activeSequenceNumber) {}

  public record JobProcessRequest(
      String jobId,
      String repositoryConnectionName,
      Map<String, Object> documentSpecification,
      List<JobStageSpecRequest> stages,
      Map<String, List<String>> formFields,
      Map<String, String> binaryFieldsBase64,
      String nextTab,
      Integer nextSequenceNumber) {}

  @PostMapping(path = "/connection/render", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Render connector-specific configuration tabs for a connection")
  public ConnectionUiResponse renderConnection(
      @RequestBody final ConnectionRenderRequest body,
      final HttpServletRequest req) {
    return service.renderConnectionUi(
        body.resourceType(),
        body.className(),
        body.connectionName(),
        body.configuration(),
        body.activeTab(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping(path = "/connection/process", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Process submitted connector configuration form fields and re-render")
  public ConnectionUiResponse processConnection(
      @RequestBody final ConnectionProcessRequest body,
      final HttpServletRequest req) {
    return service.processConnectionUi(
        body.resourceType(),
        body.className(),
        body.connectionName(),
        body.configuration(),
        body.formFields(),
        body.binaryFieldsBase64(),
        body.nextTab(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping(path = "/job/render", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Render connector-specific specification tabs for a job and its pipeline")
  public JobUiResponse renderJob(
      @RequestBody final JobRenderRequest body,
      final HttpServletRequest req) {
    return service.renderJobUi(
        body.jobId(),
        body.repositoryConnectionName(),
        body.documentSpecification(),
        body.stages(),
        body.activeTab(),
        body.activeSequenceNumber(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping(path = "/job/process", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Process submitted job specification form fields and re-render")
  public JobUiResponse processJob(
      @RequestBody final JobProcessRequest body,
      final HttpServletRequest req) {
    return service.processJobUi(
        body.jobId(),
        body.repositoryConnectionName(),
        body.documentSpecification(),
        body.stages(),
        body.formFields(),
        body.binaryFieldsBase64(),
        body.nextTab(),
        body.nextSequenceNumber(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  public record ConnectionViewRequest(
      String resourceType,
      String connectionName) {}

  public record JobViewRequest(
      String jobId) {}

  @PostMapping(path = "/connection/view", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Render connector-native read-only configuration view and live status for a connection")
  public ConnectionViewResponse viewConnection(
      @RequestBody final ConnectionViewRequest body,
      final HttpServletRequest req) {
    return service.viewConnectionUi(
        body.resourceType(),
        body.connectionName(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  @PostMapping(path = "/job/view", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(summary = "Render connector-native read-only specification views for a job and its pipeline")
  public JobViewResponse viewJob(
      @RequestBody final JobViewRequest body,
      final HttpServletRequest req) {
    return service.viewJobUi(
        body.jobId(),
        resolveLocale(req),
        passwordMapper(req),
        ConnectionsV2Controller.authorizer(req));
  }

  private static Locale resolveLocale(final HttpServletRequest req) {
    final Locale locale = req.getLocale();
    return locale != null ? locale : Locale.ENGLISH;
  }

  private static PasswordMapper passwordMapper(final HttpServletRequest req) {
    final HttpSession session = req.getSession(true);
    synchronized (session) {
      Object existing = session.getAttribute(SESSION_PW_MAPPER);
      if (existing instanceof PasswordMapper pm) {
        return pm;
      }
      final PasswordMapper created = new PasswordMapper();
      session.setAttribute(SESSION_PW_MAPPER, created);
      return created;
    }
  }
}
