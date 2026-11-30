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
package org.apache.manifoldcf.springboot.api.v2.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.manifoldcf.core.interfaces.Configuration;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.core.interfaces.IThreadContext;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.apache.manifoldcf.core.interfaces.ThreadContextFactory;
import org.apache.manifoldcf.crawler.system.ManifoldCF;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Service layer bridging REST API v2 endpoints and Configuration-as-Code operations
 * with ManifoldCF's core API command engine (preserving secret masking and validation).
 */
@Service
public class ManifoldCFApiV2Service {

  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
  private static final Pattern ENV_PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}");

  private final ObjectMapper jsonMapper;
  private final ObjectMapper yamlMapper;

  public ManifoldCFApiV2Service() {
    this.jsonMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    final YAMLFactory yamlFactory = new YAMLFactory()
        .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER);
    this.yamlMapper = new ObjectMapper(yamlFactory);
  }

  public ResourceListResponse listResources(final ResourceType type, final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead(type.v1CollectionPath(), null, authorizer);
    final List<Map<String, Object>> items = extractList(raw, type.v1ElementKey());
    return new ResourceListResponse(type.v2Path(), items.size(), items);
  }

  public ResourceListResponse listRegisteredConnectors(final String connectorType, final IAuthorizer authorizer) {
    final String v1Path;
    final String elementKey;
    switch (connectorType) {
      case "repository", "repository-connections" -> {
        v1Path = "repositoryconnectors";
        elementKey = "repositoryconnector";
      }
      case "output", "output-connections" -> {
        v1Path = "outputconnectors";
        elementKey = "outputconnector";
      }
      case "transformation", "transformation-connections" -> {
        v1Path = "transformationconnectors";
        elementKey = "transformationconnector";
      }
      case "authority", "authority-connections" -> {
        v1Path = "authorityconnectors";
        elementKey = "authorityconnector";
      }
      case "mapping", "mapping-connections" -> {
        v1Path = "mappingconnectors";
        elementKey = "mappingconnector";
      }
      case "notification", "notification-connections" -> {
        v1Path = "notificationconnectors";
        elementKey = "notificationconnector";
      }
      default -> throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unknown Connector Type",
          "Unsupported connector type: " + connectorType);
    }
    final Map<String, Object> raw = executeRead(v1Path, null, authorizer);
    final List<Map<String, Object>> items = extractList(raw, elementKey);
    return new ResourceListResponse("connectors/" + connectorType, items.size(), items);
  }

  public Map<String, Object> getResource(final ResourceType type, final String name, final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead(type.v1CollectionPath() + "/" + encodeSegment(name), null, authorizer);
    return unwrapSingle(raw, type.v1ElementKey());
  }

  public Map<String, Object> createResource(
      final ResourceType type,
      final Map<String, Object> body,
      final IAuthorizer authorizer) {
    final String name = extractRequiredName(body);
    if (resourceExists(type, name, authorizer)) {
      throw new ApiV2Exception(HttpStatus.CONFLICT, "Resource Already Exists",
          type.v2Path() + " '" + name + "' already exists.");
    }
    return upsertResource(type, name, body, authorizer);
  }

  public Map<String, Object> upsertResource(
      final ResourceType type,
      final String name,
      final Map<String, Object> body,
      final IAuthorizer authorizer) {
    final Map<String, Object> payload = new LinkedHashMap<>(body);
    payload.put("name", name);
    final Map<String, Object> wrapped = Collections.singletonMap(type.v1ElementKey(), payload);
    executeWrite(type.v1CollectionPath() + "/" + encodeSegment(name), wrapped, authorizer);
    return getResource(type, name, authorizer);
  }

  public void deleteResource(final ResourceType type, final String name, final IAuthorizer authorizer) {
    executeDelete(type.v1CollectionPath() + "/" + encodeSegment(name), authorizer);
  }

  public ConnectionStatusResponse getConnectionStatus(
      final ResourceType type,
      final String name,
      final IAuthorizer authorizer) {
    if (!type.supportsStatus()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unsupported Operation",
          type.v2Path() + " does not expose a connection status endpoint.");
    }
    final Map<String, Object> raw = executeRead("status/" + type.v1CollectionPath() + "/" + encodeSegment(name), null, authorizer);
    final Object statusVal = raw.get("check_result");
    return new ConnectionStatusResponse(name, type.v2Path(), statusVal != null ? statusVal.toString() : "unknown");
  }

  public ResourceListResponse listJobs(final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead("jobs", null, authorizer);
    final List<Map<String, Object>> items = extractList(raw, "job");
    return new ResourceListResponse("jobs", items.size(), items);
  }

  public Map<String, Object> getJob(final String jobId, final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead("jobs/" + encodeSegment(jobId), null, authorizer);
    return unwrapSingle(raw, "job");
  }

  public Map<String, Object> createJob(final Map<String, Object> body, final IAuthorizer authorizer) {
    final Map<String, Object> wrapped = body.containsKey("job")
        ? body
        : Collections.singletonMap("job", body);
    final Map<String, Object> result = executePost("jobs", wrapped, authorizer);
    final Object jobId = result.get("job_id");
    if (jobId != null) {
      return getJob(jobId.toString(), authorizer);
    }
    return result;
  }

  public Map<String, Object> updateJob(
      final String jobId,
      final Map<String, Object> body,
      final IAuthorizer authorizer) {
    final Map<String, Object> jobBody = new LinkedHashMap<>(body);
    jobBody.put("id", jobId);
    final Map<String, Object> wrapped = Collections.singletonMap("job", jobBody);
    executeWrite("jobs/" + encodeSegment(jobId), wrapped, authorizer);
    return getJob(jobId, authorizer);
  }

  public void deleteJob(final String jobId, final IAuthorizer authorizer) {
    executeDelete("jobs/" + encodeSegment(jobId), authorizer);
  }

  public Map<String, Object> getJobStatus(final String jobId, final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead("jobstatuses/" + encodeSegment(jobId), null, authorizer);
    return unwrapSingle(raw, "jobstatus");
  }

  public ResourceListResponse listJobStatuses(final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead("jobstatuses", null, authorizer);
    final List<Map<String, Object>> items = extractList(raw, "jobstatus");
    return new ResourceListResponse("job-statuses", items.size(), items);
  }

  private static final List<String> DEFAULT_QUEUE_STATES = List.of(
      "neverprocessed", "previouslyprocessed", "outofscope");

  private static final List<String> DEFAULT_QUEUE_STATUSES = List.of(
      "inactive", "processing", "expiring", "deleting",
      "readyforprocessing", "readyforexpiration",
      "waitingforprocessing", "waitingforexpiration",
      "waitingforever", "hopcountexceeded");

  public ResourceListResponse getQueueReport(
      final String connectionName,
      final Map<String, List<String>> queryParams,
      final IAuthorizer authorizer) {
    final Map<String, List<String>> effective = queryParams != null
        ? new LinkedHashMap<>(queryParams)
        : new LinkedHashMap<>();

    // ManifoldCF returns 0 rows if job, statematch, or statusmatch are omitted;
    // match Legacy Crawler-UI behavior by defaulting to all jobs/states/statuses for the connection.
    if (!effective.containsKey("job") || effective.get("job") == null || effective.get("job").isEmpty()) {
      final List<String> jobIds = new ArrayList<>();
      try {
        final Map<String, Object> jobsRaw = executeRead(
            "repositoryconnectionjobs/" + encodeSegment(connectionName), null, authorizer);
        for (final Map<String, Object> job : extractList(jobsRaw, "job")) {
          if (job.get("id") != null) {
            jobIds.add(job.get("id").toString());
          }
        }
      } catch (ApiV2Exception ignored) {
        // Fall through with empty job list if none exist
      }
      if (!jobIds.isEmpty()) {
        effective.put("job", jobIds);
      }
    }
    if (!effective.containsKey("statematch") || effective.get("statematch") == null || effective.get("statematch").isEmpty()) {
      effective.put("statematch", DEFAULT_QUEUE_STATES);
    }
    if (!effective.containsKey("statusmatch") || effective.get("statusmatch") == null || effective.get("statusmatch").isEmpty()) {
      effective.put("statusmatch", DEFAULT_QUEUE_STATUSES);
    }

    final Map<String, Object> raw = executeRead(
        "repositoryconnectionqueue/" + encodeSegment(connectionName), effective, authorizer);
    final List<Map<String, Object>> rows = extractReportRows(raw);
    return new ResourceListResponse("reports/queue/" + connectionName, rows.size(), rows);
  }

  public List<String> listConnectionActivities(final String connectionName, final IAuthorizer authorizer) {
    final List<String> activities = new ArrayList<>();
    try {
      final Map<String, Object> actsRaw = executeRead(
          "repositoryconnectionactivities/" + encodeSegment(connectionName), null, authorizer);
      final Object actObj = actsRaw.get("activity");
      if (actObj instanceof List<?> list) {
        for (final Object item : list) {
          if (item != null) {
            activities.add(item.toString());
          }
        }
      } else if (actObj != null) {
        activities.add(actObj.toString());
      }
    } catch (ApiV2Exception ignored) {
      // Return empty list if none registered
    }
    return activities;
  }

  public ResourceListResponse getHistoryReport(
      final String connectionName,
      final Map<String, List<String>> queryParams,
      final IAuthorizer authorizer) {
    final Map<String, List<String>> effective = queryParams != null
        ? new LinkedHashMap<>(queryParams)
        : new LinkedHashMap<>();

    // ManifoldCF returns 0 rows if activity is omitted; default to all activities registered for this connection.
    if (!effective.containsKey("activity") || effective.get("activity") == null || effective.get("activity").isEmpty()) {
      final List<String> activities = listConnectionActivities(connectionName, authorizer);
      if (!activities.isEmpty()) {
        effective.put("activity", activities);
      }
    }

    final Map<String, Object> raw = executeRead(
        "repositoryconnectionhistory/" + encodeSegment(connectionName), effective, authorizer);
    final List<Map<String, Object>> rows = extractReportRows(raw);
    return new ResourceListResponse("reports/history/" + connectionName, rows.size(), rows);
  }

  public ResourceListResponse listAuthorizationDomains(final IAuthorizer authorizer) {
    final Map<String, Object> raw = executeRead("authorizationdomains", null, authorizer);
    final List<Map<String, Object>> items = extractList(raw, "authorizationdomain");
    return new ResourceListResponse("authorization-domains", items.size(), items);
  }

  public void clearRepositoryHistory(final String connectionName, final IAuthorizer authorizer) {
    executeWrite("clearhistory/" + encodeSegment(connectionName), Collections.emptyMap(), authorizer);
  }

  public void clearOutputVersions(final String connectionName, final IAuthorizer authorizer) {
    executeWrite("clearversions/" + encodeSegment(connectionName), Collections.emptyMap(), authorizer);
  }

  public void clearOutputHistory(final String connectionName, final IAuthorizer authorizer) {
    executeWrite("clearrecords/" + encodeSegment(connectionName), Collections.emptyMap(), authorizer);
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> extractReportRows(final Map<String, Object> raw) {
    final Object rawRows = raw.get("row");
    if (rawRows == null) {
      return Collections.emptyList();
    }
    final List<?> rowList = rawRows instanceof List<?> l ? l : Collections.singletonList(rawRows);
    final List<Map<String, Object>> out = new ArrayList<>(rowList.size());
    for (final Object r : rowList) {
      if (!(r instanceof Map<?, ?> rowMap)) {
        continue;
      }
      final Map<String, Object> flatRow = new LinkedHashMap<>();
      final Map<String, Object> normalized = normalizeMcfNode((Map<String, Object>) rowMap);
      final Object cols = normalized.get("column");
      if (cols instanceof List<?> colList) {
        for (final Object c : colList) {
          if (c instanceof Map<?, ?> cm) {
            final Map<String, Object> fc = normalizeMcfNode((Map<String, Object>) cm);
            if (fc.get("name") != null) {
              flatRow.put(fc.get("name").toString(), fc.get("value") != null ? fc.get("value") : "");
            }
          }
        }
      } else if (cols instanceof Map<?, ?> cm) {
        final Map<String, Object> fc = normalizeMcfNode((Map<String, Object>) cm);
        if (fc.get("name") != null) {
          flatRow.put(fc.get("name").toString(), fc.get("value") != null ? fc.get("value") : "");
        }
      } else {
        flatRow.putAll(normalized);
      }
      out.add(flatRow);
    }
    return out;
  }

  public JobActionResponse executeJobAction(
      final String jobId,
      final String action,
      final IAuthorizer authorizer) {
    final String v1Command = switch (action) {
      case "start" -> "start/" + encodeSegment(jobId);
      case "start-minimal" -> "startminimal/" + encodeSegment(jobId);
      case "stop" -> "abort/" + encodeSegment(jobId);
      case "pause" -> "pause/" + encodeSegment(jobId);
      case "resume" -> "resume/" + encodeSegment(jobId);
      case "restart" -> "restart/" + encodeSegment(jobId);
      case "restart-minimal" -> "restartminimal/" + encodeSegment(jobId);
      case "reseed" -> "reseed/" + encodeSegment(jobId);
      default -> throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unknown Job Action",
          "Unsupported job action: " + action);
    };
    executeWrite(v1Command, Collections.emptyMap(), authorizer);
    return new JobActionResponse(jobId, action, "accepted");
  }

  public ConfigManifest exportConfig(final IAuthorizer authorizer) {
    return new ConfigManifest(
        "v2",
        Instant.now(),
        listResources(ResourceType.AUTHORITY_GROUPS, authorizer).items(),
        listResources(ResourceType.MAPPING_CONNECTIONS, authorizer).items(),
        listResources(ResourceType.AUTHORITY_CONNECTIONS, authorizer).items(),
        listResources(ResourceType.OUTPUT_CONNECTIONS, authorizer).items(),
        listResources(ResourceType.TRANSFORMATION_CONNECTIONS, authorizer).items(),
        listResources(ResourceType.NOTIFICATION_CONNECTIONS, authorizer).items(),
        listResources(ResourceType.REPOSITORY_CONNECTIONS, authorizer).items(),
        listJobs(authorizer).items());
  }

  public String serializeManifest(final ConfigManifest manifest, final boolean yaml) {
    try {
      final Map<String, Object> map = new LinkedHashMap<>();
      map.put("apiVersion", manifest.apiVersion());
      map.put("exportedAt", manifest.exportedAt().toString());
      map.put("authorityGroups", manifest.authorityGroups());
      map.put("mappingConnections", manifest.mappingConnections());
      map.put("authorityConnections", manifest.authorityConnections());
      map.put("outputConnections", manifest.outputConnections());
      map.put("transformationConnections", manifest.transformationConnections());
      map.put("notificationConnections", manifest.notificationConnections());
      map.put("repositoryConnections", manifest.repositoryConnections());
      map.put("jobs", manifest.jobs());
      return yaml ? yamlMapper.writeValueAsString(map) : jsonMapper.writeValueAsString(map);
    } catch (IOException e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Serialization Error", e.getMessage(), e);
    }
  }

  public ConfigImportResult importConfig(
      final String rawManifest,
      final boolean yaml,
      final boolean dryRun,
      final IAuthorizer authorizer) {
    final Map<String, Object> manifest = parseManifest(rawManifest, yaml);
    final List<ConfigImportEntryResult> results = new ArrayList<>();
    boolean allValid = true;

    allValid &= applyResourceGroup(manifest, "authorityGroups", ResourceType.AUTHORITY_GROUPS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "mappingConnections", ResourceType.MAPPING_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "authorityConnections", ResourceType.AUTHORITY_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "outputConnections", ResourceType.OUTPUT_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "transformationConnections", ResourceType.TRANSFORMATION_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "notificationConnections", ResourceType.NOTIFICATION_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyResourceGroup(manifest, "repositoryConnections", ResourceType.REPOSITORY_CONNECTIONS, dryRun, authorizer, results);
    allValid &= applyJobsGroup(manifest, dryRun, authorizer, results);

    return new ConfigImportResult(dryRun, allValid, results.size(), results);
  }

  public MetricsResponse getMetrics(final IAuthorizer authorizer) {
    final Map<String, Integer> counts = new LinkedHashMap<>();
    for (final ResourceType type : ResourceType.values()) {
      counts.put(type.v2Path(), listResources(type, authorizer).count());
    }
    counts.put("jobs", listJobs(authorizer).count());

    final Runtime rt = Runtime.getRuntime();
    final Map<String, Object> jvm = new LinkedHashMap<>();
    jvm.put("availableProcessors", rt.availableProcessors());
    jvm.put("freeMemoryBytes", rt.freeMemory());
    jvm.put("totalMemoryBytes", rt.totalMemory());
    jvm.put("maxMemoryBytes", rt.maxMemory());
    jvm.put("activeThreads", Thread.activeCount());
    jvm.put("javaVersion", System.getProperty("java.version"));

    return new MetricsResponse(Instant.now(), counts, jvm);
  }

  public UserInfoResponse getCurrentUserInfo(final String username, final IAuthorizer authorizer) {
    final IThreadContext tc = ThreadContextFactory.make();
    final Map<String, Boolean> capabilities = new LinkedHashMap<>();
    capabilities.put("viewConnections", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_VIEW_CONNECTIONS));
    capabilities.put("editConnections", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_EDIT_CONNECTIONS));
    capabilities.put("viewJobs", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_VIEW_JOBS));
    capabilities.put("editJobs", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_EDIT_JOBS));
    capabilities.put("runJobs", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_RUN_JOBS));
    capabilities.put("viewReports", checkCapability(tc, authorizer, IAuthorizer.CAPABILITY_VIEW_REPORTS));

    boolean maintenance = false;
    try {
      maintenance = ManifoldCF.checkMaintenanceUnderway();
    } catch (Exception ignored) {
      // Default false when environment is not initialized (e.g., unit tests)
    }
    return new UserInfoResponse(username, capabilities, maintenance);
  }

  private boolean checkCapability(final IThreadContext tc, final IAuthorizer authorizer, final int capability) {
    if (authorizer == null) {
      return false;
    }
    try {
      return authorizer.checkAllowed(tc, capability);
    } catch (ManifoldCFException e) {
      return false;
    }
  }

  @SuppressWarnings("unchecked")
  private boolean applyResourceGroup(
      final Map<String, Object> manifest,
      final String key,
      final ResourceType type,
      final boolean dryRun,
      final IAuthorizer authorizer,
      final List<ConfigImportEntryResult> results) {
    final Object rawList = manifest.get(key);
    if (rawList == null) {
      return true;
    }
    if (!(rawList instanceof List<?> list)) {
      results.add(new ConfigImportEntryResult(type.v2Path(), key, "error", "Expected a list for " + key));
      return false;
    }
    boolean ok = true;
    for (final Object entry : list) {
      if (!(entry instanceof Map<?, ?> rawMap)) {
        results.add(new ConfigImportEntryResult(type.v2Path(), "<unknown>", "error", "Each entry must be an object"));
        ok = false;
        continue;
      }
      final Map<String, Object> resolved = resolvePlaceholders((Map<String, Object>) rawMap);
      final Object nameObj = resolved.get("name");
      if (nameObj == null || nameObj.toString().isBlank()) {
        results.add(new ConfigImportEntryResult(type.v2Path(), "<missing>", "error", "Missing required 'name' field"));
        ok = false;
        continue;
      }
      final String name = nameObj.toString();
      final boolean exists = resourceExists(type, name, authorizer);
      if (dryRun) {
        results.add(new ConfigImportEntryResult(type.v2Path(), name, exists ? "would-update" : "would-create", null));
      } else {
        try {
          upsertResource(type, name, resolved, authorizer);
          results.add(new ConfigImportEntryResult(type.v2Path(), name, exists ? "updated" : "created", null));
        } catch (RuntimeException e) {
          results.add(new ConfigImportEntryResult(type.v2Path(), name, "error", e.getMessage()));
          ok = false;
        }
      }
    }
    return ok;
  }

  @SuppressWarnings("unchecked")
  private boolean applyJobsGroup(
      final Map<String, Object> manifest,
      final boolean dryRun,
      final IAuthorizer authorizer,
      final List<ConfigImportEntryResult> results) {
    final Object rawList = manifest.get("jobs");
    if (rawList == null) {
      return true;
    }
    if (!(rawList instanceof List<?> list)) {
      results.add(new ConfigImportEntryResult("jobs", "jobs", "error", "Expected a list for jobs"));
      return false;
    }
    boolean ok = true;
    for (final Object entry : list) {
      if (!(entry instanceof Map<?, ?> rawMap)) {
        results.add(new ConfigImportEntryResult("jobs", "<unknown>", "error", "Each job entry must be an object"));
        ok = false;
        continue;
      }
      final Map<String, Object> resolved = resolvePlaceholders((Map<String, Object>) rawMap);
      final Object idObj = resolved.get("id");
      final String id = idObj != null ? idObj.toString() : null;
      final boolean exists = id != null && !id.isBlank() && jobExists(id, authorizer);
      if (dryRun) {
        results.add(new ConfigImportEntryResult("jobs", id != null ? id : "<new>",
            exists ? "would-update" : "would-create", null));
      } else {
        try {
          if (exists) {
            updateJob(id, resolved, authorizer);
            results.add(new ConfigImportEntryResult("jobs", id, "updated", null));
          } else {
            final Map<String, Object> created = createJob(resolved, authorizer);
            final String createdId = created.get("id") != null ? created.get("id").toString() : "<created>";
            results.add(new ConfigImportEntryResult("jobs", createdId, "created", null));
          }
        } catch (RuntimeException e) {
          results.add(new ConfigImportEntryResult("jobs", id != null ? id : "<new>", "error", e.getMessage()));
          ok = false;
        }
      }
    }
    return ok;
  }

  private Map<String, Object> parseManifest(final String rawManifest, final boolean yaml) {
    if (rawManifest == null || rawManifest.isBlank()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Empty Manifest", "Import payload must not be empty.");
    }
    try {
      final Map<String, Object> parsed = (yaml ? yamlMapper : jsonMapper).readValue(rawManifest, MAP_TYPE);
      if (parsed == null) {
        throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid Manifest", "Manifest parsed to null.");
      }
      return parsed;
    } catch (IOException e) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid Manifest Syntax", e.getMessage(), e);
    }
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> resolvePlaceholders(final Map<String, Object> input) {
    final Map<String, Object> out = new LinkedHashMap<>();
    for (final Map.Entry<String, Object> entry : input.entrySet()) {
      out.put(entry.getKey(), resolveValue(entry.getValue()));
    }
    return out;
  }

  @SuppressWarnings("unchecked")
  private Object resolveValue(final Object value) {
    if (value instanceof String str) {
      final Matcher matcher = ENV_PLACEHOLDER.matcher(str);
      final StringBuilder sb = new StringBuilder();
      while (matcher.find()) {
        final String envName = matcher.group(1);
        final String envVal = System.getenv(envName);
        if (envVal != null) {
          matcher.appendReplacement(sb, Matcher.quoteReplacement(envVal));
        } else {
          matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
        }
      }
      matcher.appendTail(sb);
      return sb.toString();
    }
    if (value instanceof Map<?, ?> map) {
      return resolvePlaceholders((Map<String, Object>) map);
    }
    if (value instanceof List<?> list) {
      final List<Object> resolved = new ArrayList<>(list.size());
      for (final Object item : list) {
        resolved.add(resolveValue(item));
      }
      return resolved;
    }
    return value;
  }

  protected boolean resourceExists(final ResourceType type, final String name, final IAuthorizer authorizer) {
    try {
      executeRead(type.v1CollectionPath() + "/" + encodeSegment(name), null, authorizer);
      return true;
    } catch (ApiV2Exception e) {
      if (e.getStatus() == HttpStatus.NOT_FOUND) {
        return false;
      }
      throw e;
    }
  }

  protected boolean jobExists(final String jobId, final IAuthorizer authorizer) {
    try {
      executeRead("jobs/" + encodeSegment(jobId), null, authorizer);
      return true;
    } catch (ApiV2Exception e) {
      if (e.getStatus() == HttpStatus.NOT_FOUND) {
        return false;
      }
      throw e;
    }
  }

  protected Map<String, Object> executeRead(
      final String path,
      final Map<String, List<String>> queryParams,
      final IAuthorizer authorizer) {
    try {
      final IThreadContext tc = ThreadContextFactory.make();
      final Configuration output = new Configuration();
      final int result = ManifoldCF.executeReadCommand(tc, output, path, queryParams, authorizer);
      if (result == ManifoldCF.READRESULT_NOTALLOWED) {
        throw new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Not authorized to read " + path);
      }
      if (result == ManifoldCF.READRESULT_NOTFOUND) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Resource not found: " + path);
      }
      return toMapCheckingError(output);
    } catch (ManifoldCFException e) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "ManifoldCF Error", e.getMessage(), e);
    }
  }

  protected Map<String, Object> executeWrite(
      final String path,
      final Map<String, Object> body,
      final IAuthorizer authorizer) {
    try {
      final IThreadContext tc = ThreadContextFactory.make();
      final Configuration input = fromMap(body);
      final Configuration output = new Configuration();
      final int result = ManifoldCF.executeWriteCommand(tc, output, path, input, authorizer);
      if (result == ManifoldCF.WRITERESULT_NOTALLOWED) {
        throw new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Not authorized to write " + path);
      }
      if (result == ManifoldCF.WRITERESULT_NOTFOUND) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Resource not found: " + path);
      }
      return toMapCheckingError(output);
    } catch (ManifoldCFException e) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "ManifoldCF Error", e.getMessage(), e);
    }
  }

  protected Map<String, Object> executePost(
      final String path,
      final Map<String, Object> body,
      final IAuthorizer authorizer) {
    try {
      final IThreadContext tc = ThreadContextFactory.make();
      final Configuration input = fromMap(body);
      final Configuration output = new Configuration();
      final int result = ManifoldCF.executePostCommand(tc, output, path, input, authorizer);
      if (result == ManifoldCF.POSTRESULT_NOTALLOWED) {
        throw new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Not authorized to create " + path);
      }
      if (result == ManifoldCF.POSTRESULT_NOTFOUND) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Resource not found: " + path);
      }
      return toMapCheckingError(output);
    } catch (ManifoldCFException e) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "ManifoldCF Error", e.getMessage(), e);
    }
  }

  protected void executeDelete(final String path, final IAuthorizer authorizer) {
    try {
      final IThreadContext tc = ThreadContextFactory.make();
      final Configuration output = new Configuration();
      final int result = ManifoldCF.executeDeleteCommand(tc, output, path, authorizer);
      if (result == ManifoldCF.DELETERESULT_NOTALLOWED) {
        throw new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Not authorized to delete " + path);
      }
      if (result == ManifoldCF.DELETERESULT_NOTFOUND) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Resource not found: " + path);
      }
      toMapCheckingError(output);
    } catch (ManifoldCFException e) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "ManifoldCF Error", e.getMessage(), e);
    }
  }

  private Configuration fromMap(final Map<String, Object> body) throws ManifoldCFException {
    final Configuration config = new Configuration();
    if (body != null && !body.isEmpty()) {
      try {
        config.fromJSON(jsonMapper.writeValueAsString(body));
      } catch (IOException e) {
        throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid JSON Payload", e.getMessage(), e);
      }
    }
    return config;
  }

  private Map<String, Object> toMapCheckingError(final Configuration output) throws ManifoldCFException {
    final String json = output.toJSON();
    if (json == null || json.isBlank()) {
      return Collections.emptyMap();
    }
    try {
      final Map<String, Object> parsed = jsonMapper.readValue(json, MAP_TYPE);
      if (parsed.containsKey("error")) {
        final String msg = String.valueOf(parsed.get("error"));
        final HttpStatus status = msg.toLowerCase().contains("not found") || msg.toLowerCase().contains("unknown")
            ? HttpStatus.NOT_FOUND
            : HttpStatus.BAD_REQUEST;
        throw new ApiV2Exception(status, status.getReasonPhrase(), msg);
      }
      return parsed;
    } catch (IOException e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Response Parse Error", e.getMessage(), e);
    }
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> extractList(final Map<String, Object> raw, final String key) {
    final Object value = raw.get(key);
    if (value == null) {
      return Collections.emptyList();
    }
    if (value instanceof List<?> list) {
      final List<Map<String, Object>> out = new ArrayList<>(list.size());
      for (final Object item : list) {
        if (item instanceof Map<?, ?> map) {
          out.add(normalizeMcfNode((Map<String, Object>) map));
        }
      }
      return out;
    }
    if (value instanceof Map<?, ?> map) {
      return Collections.singletonList(normalizeMcfNode((Map<String, Object>) map));
    }
    return Collections.emptyList();
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> unwrapSingle(final Map<String, Object> raw, final String key) {
    final Object value = raw.get(key);
    if (value instanceof Map<?, ?> map) {
      return normalizeMcfNode((Map<String, Object>) map);
    }
    return normalizeMcfNode(raw);
  }

  /**
   * Normalizes ManifoldCF Configuration.toJSON() AST nodes ({@code _children_}/{@code _type_}/{@code _value_})
   * into clean RESTful JSON objects while leaving already-flat maps intact.
   */
  @SuppressWarnings("unchecked")
  static Map<String, Object> normalizeMcfNode(final Map<String, Object> node) {
    if (node == null || !node.containsKey("_children_")) {
      return node;
    }
    final Map<String, Object> result = new LinkedHashMap<>();
    for (final Map.Entry<String, Object> entry : node.entrySet()) {
      final String k = entry.getKey();
      if (!"_children_".equals(k) && !"_type_".equals(k) && !"_value_".equals(k)) {
        result.put(k, entry.getValue());
      }
    }
    final Object rawChildren = node.get("_children_");
    if (rawChildren instanceof List<?> children) {
      for (final Object childObj : children) {
        if (!(childObj instanceof Map<?, ?> childRaw)) {
          continue;
        }
        final Map<String, Object> child = (Map<String, Object>) childRaw;
        final Object typeObj = child.get("_type_");
        if (typeObj == null) {
          continue;
        }
        final String childKey = typeObj.toString();
        final Object childVal;
        if (child.containsKey("_children_")) {
          childVal = normalizeMcfNode(child);
        } else if (child.containsKey("_value_")) {
          childVal = child.get("_value_");
        } else {
          final Map<String, Object> attrs = new LinkedHashMap<>();
          for (final Map.Entry<String, Object> ce : child.entrySet()) {
            if (!"_type_".equals(ce.getKey())) {
              attrs.put(ce.getKey(), ce.getValue());
            }
          }
          childVal = attrs;
        }
        if (result.containsKey(childKey)) {
          final Object existing = result.get(childKey);
          if (existing instanceof List<?> list) {
            ((List<Object>) list).add(childVal);
          } else {
            final List<Object> combined = new ArrayList<>();
            combined.add(existing);
            combined.add(childVal);
            result.put(childKey, combined);
          }
        } else {
          result.put(childKey, childVal);
        }
      }
    }
    return result;
  }

  private String extractRequiredName(final Map<String, Object> body) {
    if (body == null || body.get("name") == null || body.get("name").toString().isBlank()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Missing Required Field",
          "Request body must contain a non-empty 'name' field.");
    }
    return body.get("name").toString();
  }

  /**
   * Encodes a path element according to {@link ManifoldCF#decodeAPIPathElement(String)}:
   * {@code '.'} is escaped as {@code ".."} and {@code '/'} is escaped as {@code ".+"}.
   * Spaces and other characters are passed through verbatim because the internal Java API
   * does not perform URL percent-decoding.
   */
  private static String encodeSegment(final String value) {
    final StringBuilder sb = new StringBuilder(value.length());
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      if (c == '.') {
        sb.append("..");
      } else if (c == '/') {
        sb.append(".+");
      } else {
        sb.append(c);
      }
    }
    return sb.toString();
  }
}
