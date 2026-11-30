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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.manifoldcf.springboot.api.v2.model.ApiV2Models.ResourceListResponse;
import org.apache.manifoldcf.springboot.api.v2.service.ManifoldCFApiV2Service;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API v2 Status Reports (Document Status, Queue Status) and History Reports
 * (Simple History, Max Activity, Max Bandwidth, Result Histogram) endpoints.
 */
@RestController
@RequestMapping(path = "/api/v2/reports", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Reports", description = "Status reports (Document/Queue) and History reports (Simple, Max Activity, Max Bandwidth, Result Histogram)")
public class ReportsV2Controller {

  private final ManifoldCFApiV2Service service;

  public ReportsV2Controller(final ManifoldCFApiV2Service service) {
    this.service = service;
  }

  @GetMapping("/activities/{connectionName}")
  @Operation(
      summary = "List registered history activities for a repository connection",
      description = "Returns the list of activity names available for filtering history reports on the given repository connection.")
  public Map<String, Object> connectionActivities(
      @PathVariable final String connectionName,
      final HttpServletRequest req) {
    final List<String> activities = service.listConnectionActivities(connectionName, ConnectionsV2Controller.authorizer(req));
    return Map.of("connectionName", connectionName, "count", activities.size(), "activities", activities);
  }

  @GetMapping("/queue/{connectionName}")
  @Operation(
      summary = "Run a Document Status or Queue Status report",
      description = "Executes a repository connection queue report ('document' or 'status') with strict sortcolumn allowlist validation.")
  public ResourceListResponse queueReport(
      @PathVariable final String connectionName,
      @Parameter(description = "Report type: 'document' or 'status'")
      @RequestParam(name = "report", defaultValue = "document") final String report,
      @RequestParam(name = "startrow", defaultValue = "0") final int startRow,
      @RequestParam(name = "rowcount", defaultValue = "50") final int rowCount,
      @RequestParam(name = "sortcolumn", required = false) final String sortColumn,
      @RequestParam(name = "sortcolumn_direction", required = false) final String sortDirection,
      @RequestParam(name = "job", required = false) final List<String> jobs,
      @RequestParam(name = "idmatch", required = false) final String idMatch,
      @RequestParam(name = "idmatch_insensitive", required = false) final String idMatchInsensitive,
      @RequestParam(name = "statematch", required = false) final List<String> stateMatch,
      @RequestParam(name = "statusmatch", required = false) final List<String> statusMatch,
      @RequestParam(name = "idbucket", required = false) final String idBucket,
      @RequestParam(name = "now", required = false) final Long nowTime,
      final HttpServletRequest req) {

    final Map<String, List<String>> params = new LinkedHashMap<>();
    params.put("report", Collections.singletonList(report));
    params.put("startrow", Collections.singletonList(Integer.toString(startRow)));
    params.put("rowcount", Collections.singletonList(Integer.toString(rowCount)));
    if (sortColumn != null && !sortColumn.isBlank()) {
      params.put("sortcolumn", Collections.singletonList(sortColumn));
      params.put("sortcolumn_direction", Collections.singletonList(
          (sortDirection != null && !sortDirection.isBlank()) ? sortDirection : "ascending"));
    }
    if (jobs != null && !jobs.isEmpty()) {
      params.put("job", jobs);
    }
    if (idMatchInsensitive != null && !idMatchInsensitive.isBlank()) {
      params.put("idmatch_insensitive", Collections.singletonList(idMatchInsensitive));
    } else if (idMatch != null && !idMatch.isBlank()) {
      params.put("idmatch", Collections.singletonList(idMatch));
    }
    if (stateMatch != null && !stateMatch.isEmpty()) {
      params.put("statematch", stateMatch);
    }
    if (statusMatch != null && !statusMatch.isEmpty()) {
      params.put("statusmatch", statusMatch);
    }
    if (idBucket != null && !idBucket.isBlank()) {
      params.put("idbucket", Collections.singletonList(idBucket));
    }
    if (nowTime != null) {
      params.put("now", Collections.singletonList(Long.toString(nowTime)));
    }
    return service.getQueueReport(connectionName, params, ConnectionsV2Controller.authorizer(req));
  }

  @GetMapping("/history/{connectionName}")
  @Operation(
      summary = "Run a History report",
      description = "Executes a repository connection history report ('simple', 'maxactivity', 'maxbandwidth', or 'result') with strict sortcolumn allowlist validation.")
  public ResourceListResponse historyReport(
      @PathVariable final String connectionName,
      @Parameter(description = "Report type: 'simple', 'maxactivity', 'maxbandwidth', or 'result'")
      @RequestParam(name = "report", defaultValue = "simple") final String report,
      @RequestParam(name = "startrow", defaultValue = "0") final int startRow,
      @RequestParam(name = "rowcount", defaultValue = "50") final int rowCount,
      @RequestParam(name = "sortcolumn", required = false) final String sortColumn,
      @RequestParam(name = "sortcolumn_direction", required = false) final String sortDirection,
      @RequestParam(name = "starttime", required = false) final Long startTime,
      @RequestParam(name = "endtime", required = false) final Long endTime,
      @RequestParam(name = "activity", required = false) final List<String> activities,
      @RequestParam(name = "entitymatch", required = false) final String entityMatch,
      @RequestParam(name = "entitymatch_insensitive", required = false) final String entityMatchInsensitive,
      @RequestParam(name = "resultcodematch", required = false) final String resultCodeMatch,
      @RequestParam(name = "resultcodematch_insensitive", required = false) final String resultCodeMatchInsensitive,
      @RequestParam(name = "idbucket", required = false) final String idBucket,
      @RequestParam(name = "resultcodebucket", required = false) final String resultCodeBucket,
      @RequestParam(name = "interval", required = false) final Long interval,
      final HttpServletRequest req) {

    final Map<String, List<String>> params = new LinkedHashMap<>();
    params.put("report", Collections.singletonList(report));
    params.put("startrow", Collections.singletonList(Integer.toString(startRow)));
    params.put("rowcount", Collections.singletonList(Integer.toString(rowCount)));
    if (sortColumn != null && !sortColumn.isBlank()) {
      params.put("sortcolumn", Collections.singletonList(sortColumn));
      params.put("sortcolumn_direction", Collections.singletonList(
          (sortDirection != null && !sortDirection.isBlank()) ? sortDirection : "descending"));
    }
    if (startTime != null) {
      params.put("starttime", Collections.singletonList(Long.toString(startTime)));
    }
    if (endTime != null) {
      params.put("endtime", Collections.singletonList(Long.toString(endTime)));
    }
    if (activities != null && !activities.isEmpty()) {
      params.put("activity", activities);
    }
    if (entityMatchInsensitive != null && !entityMatchInsensitive.isBlank()) {
      params.put("entitymatch_insensitive", Collections.singletonList(entityMatchInsensitive));
    } else if (entityMatch != null && !entityMatch.isBlank()) {
      params.put("entitymatch", Collections.singletonList(entityMatch));
    }
    if (resultCodeMatchInsensitive != null && !resultCodeMatchInsensitive.isBlank()) {
      params.put("resultcodematch_insensitive", Collections.singletonList(resultCodeMatchInsensitive));
    } else if (resultCodeMatch != null && !resultCodeMatch.isBlank()) {
      params.put("resultcodematch", Collections.singletonList(resultCodeMatch));
    }
    if (idBucket != null && !idBucket.isBlank()) {
      params.put("idbucket", Collections.singletonList(idBucket));
    }
    if (resultCodeBucket != null && !resultCodeBucket.isBlank()) {
      params.put("resultcodebucket", Collections.singletonList(resultCodeBucket));
    }
    if (interval != null) {
      params.put("interval", Collections.singletonList(Long.toString(interval)));
    }
    return service.getHistoryReport(connectionName, params, ConnectionsV2Controller.authorizer(req));
  }
}
