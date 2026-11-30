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
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.manifoldcf.agents.interfaces.IOutputConnection;
import org.apache.manifoldcf.agents.interfaces.IOutputConnectionManager;
import org.apache.manifoldcf.agents.interfaces.IOutputConnector;
import org.apache.manifoldcf.agents.interfaces.IOutputConnectorPool;
import org.apache.manifoldcf.agents.interfaces.ITransformationConnection;
import org.apache.manifoldcf.agents.interfaces.ITransformationConnectionManager;
import org.apache.manifoldcf.agents.interfaces.ITransformationConnector;
import org.apache.manifoldcf.agents.interfaces.ITransformationConnectorPool;
import org.apache.manifoldcf.agents.interfaces.OutputConnectionManagerFactory;
import org.apache.manifoldcf.agents.interfaces.OutputConnectorFactory;
import org.apache.manifoldcf.agents.interfaces.OutputConnectorPoolFactory;
import org.apache.manifoldcf.agents.interfaces.TransformationConnectionManagerFactory;
import org.apache.manifoldcf.agents.interfaces.TransformationConnectorFactory;
import org.apache.manifoldcf.agents.interfaces.TransformationConnectorPoolFactory;
import org.apache.manifoldcf.authorities.interfaces.AuthorityConnectionManagerFactory;
import org.apache.manifoldcf.authorities.interfaces.AuthorityConnectorFactory;
import org.apache.manifoldcf.authorities.interfaces.AuthorityConnectorPoolFactory;
import org.apache.manifoldcf.authorities.interfaces.IAuthorityConnection;
import org.apache.manifoldcf.authorities.interfaces.IAuthorityConnectionManager;
import org.apache.manifoldcf.authorities.interfaces.IAuthorityConnector;
import org.apache.manifoldcf.authorities.interfaces.IAuthorityConnectorPool;
import org.apache.manifoldcf.authorities.interfaces.IMappingConnection;
import org.apache.manifoldcf.authorities.interfaces.IMappingConnectionManager;
import org.apache.manifoldcf.authorities.interfaces.IMappingConnector;
import org.apache.manifoldcf.authorities.interfaces.IMappingConnectorPool;
import org.apache.manifoldcf.authorities.interfaces.MappingConnectionManagerFactory;
import org.apache.manifoldcf.authorities.interfaces.MappingConnectorFactory;
import org.apache.manifoldcf.authorities.interfaces.MappingConnectorPoolFactory;
import org.apache.manifoldcf.core.interfaces.BinaryInput;
import org.apache.manifoldcf.core.interfaces.ConfigParams;
import org.apache.manifoldcf.core.interfaces.IAuthorizer;
import org.apache.manifoldcf.core.interfaces.IHTTPOutput;
import org.apache.manifoldcf.core.interfaces.IPostParameters;
import org.apache.manifoldcf.core.interfaces.IThreadContext;
import org.apache.manifoldcf.core.interfaces.ManifoldCFException;
import org.apache.manifoldcf.core.interfaces.Specification;
import org.apache.manifoldcf.core.interfaces.TempFileInput;
import org.apache.manifoldcf.core.interfaces.ThreadContextFactory;
import org.apache.manifoldcf.crawler.interfaces.IJobDescription;
import org.apache.manifoldcf.crawler.interfaces.IJobManager;
import org.apache.manifoldcf.crawler.interfaces.INotificationConnection;
import org.apache.manifoldcf.crawler.interfaces.INotificationConnectionManager;
import org.apache.manifoldcf.crawler.interfaces.INotificationConnector;
import org.apache.manifoldcf.crawler.interfaces.INotificationConnectorPool;
import org.apache.manifoldcf.crawler.interfaces.IRepositoryConnection;
import org.apache.manifoldcf.crawler.interfaces.IRepositoryConnectionManager;
import org.apache.manifoldcf.crawler.interfaces.IRepositoryConnector;
import org.apache.manifoldcf.crawler.interfaces.IRepositoryConnectorPool;
import org.apache.manifoldcf.crawler.interfaces.JobManagerFactory;
import org.apache.manifoldcf.crawler.interfaces.NotificationConnectionManagerFactory;
import org.apache.manifoldcf.crawler.interfaces.NotificationConnectorFactory;
import org.apache.manifoldcf.crawler.interfaces.NotificationConnectorPoolFactory;
import org.apache.manifoldcf.crawler.interfaces.RepositoryConnectionManagerFactory;
import org.apache.manifoldcf.crawler.interfaces.RepositoryConnectorFactory;
import org.apache.manifoldcf.crawler.interfaces.RepositoryConnectorPoolFactory;
import org.apache.manifoldcf.springboot.api.v2.exception.ApiV2Exception;
import org.apache.manifoldcf.ui.passwords.PasswordMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Renders and processes connector-specific UI configuration tabs (for connections) and
 * specification tabs (for jobs) by invoking each connector's native
 * {@code outputConfigurationHeader}/{@code outputConfigurationBody}/{@code processConfigurationPost}
 * and {@code outputSpecificationHeader}/{@code outputSpecificationBody}/{@code processSpecificationPost}
 * methods.
 */
@Service
public class ConnectorUiV2Service {

  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private final ObjectMapper jsonMapper = new ObjectMapper();

  public record ConnectionUiResponse(
      String resourceType,
      String className,
      List<String> tabs,
      String activeTab,
      String headerHtml,
      String bodyHtml,
      Map<String, Object> configuration,
      String error) {}

  public record JobStageSpecRequest(
      String stageType,
      String connectionName,
      Map<String, Object> specification) {}

  public record JobTabDescriptor(
      String tabName,
      int sequenceNumber,
      String stageType,
      String connectionName) {}

  public record JobUiResponse(
      List<JobTabDescriptor> tabs,
      String activeTab,
      int activeSequenceNumber,
      String headerHtml,
      String bodyHtml,
      Map<String, Object> documentSpecification,
      List<Map<String, Object>> stageSpecifications,
      List<String> relationshipTypes,
      String error) {}

  public record ConnectionViewResponse(
      String resourceType,
      String name,
      String status,
      String configurationHtml) {}

  public record JobStageView(
      int sequenceNumber,
      String stageType,
      String connectionName,
      String specificationHtml) {}

  public record JobViewResponse(
      String jobId,
      List<JobStageView> stageViews) {}

  public ConnectionUiResponse renderConnectionUi(
      final String resourceType,
      final String className,
      final String connectionName,
      final Map<String, Object> configuration,
      final String requestedTab,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_EDIT_CONNECTIONS);
    if (className == null || className.isBlank()) {
      return new ConnectionUiResponse(
          resourceType, "", List.of(), "", "", "", configuration != null ? configuration : Map.of(), null);
    }
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      final ConfigParams params = resolveConfigParams(tc, resourceType, connectionName, configuration);
      return buildConnectionUiResponse(tc, resourceType, className, params, requestedTab, locale, passwordMapper, null);
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Connector UI Render Error", e.getMessage(), e);
    }
  }

  public ConnectionUiResponse processConnectionUi(
      final String resourceType,
      final String className,
      final String connectionName,
      final Map<String, Object> configuration,
      final Map<String, List<String>> formFields,
      final Map<String, String> binaryFieldsBase64,
      final String nextTab,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_EDIT_CONNECTIONS);
    if (className == null || className.isBlank()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid Request", "className is required.");
    }
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      final ConfigParams params = resolveConfigParams(tc, resourceType, connectionName, configuration);
      final MapPostParameters postParams = new MapPostParameters(formFields, binaryFieldsBase64, passwordMapper);
      final String error = invokeProcessConfigurationPost(tc, resourceType, className, postParams, locale, params);
      return buildConnectionUiResponse(tc, resourceType, className, params, nextTab, locale, passwordMapper, error);
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Connector UI Process Error", e.getMessage(), e);
    }
  }

  public JobUiResponse renderJobUi(
      final String jobId,
      final String repositoryConnectionName,
      final Map<String, Object> documentSpecMap,
      final List<JobStageSpecRequest> stages,
      final String requestedTab,
      final Integer requestedSeq,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_EDIT_JOBS);
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      final List<JobStageSpecRequest> safeStages = stages != null ? stages : List.of();
      final Specification docSpec = resolveJobDocSpec(tc, jobId, documentSpecMap);
      final List<Specification> stageSpecs = resolveStageSpecs(tc, jobId, safeStages);
      return buildJobUiResponse(
          tc, repositoryConnectionName, docSpec, safeStages, stageSpecs,
          requestedTab, requestedSeq, locale, passwordMapper, null);
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Job Connector UI Render Error", e.getMessage(), e);
    }
  }

  public JobUiResponse processJobUi(
      final String jobId,
      final String repositoryConnectionName,
      final Map<String, Object> documentSpecMap,
      final List<JobStageSpecRequest> stages,
      final Map<String, List<String>> formFields,
      final Map<String, String> binaryFieldsBase64,
      final String nextTab,
      final Integer nextSeq,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_EDIT_JOBS);
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      final List<JobStageSpecRequest> safeStages = stages != null ? stages : List.of();
      final Specification docSpec = resolveJobDocSpec(tc, jobId, documentSpecMap);
      final List<Specification> stageSpecs = resolveStageSpecs(tc, jobId, safeStages);
      final MapPostParameters postParams = new MapPostParameters(formFields, binaryFieldsBase64, passwordMapper);

      String error = null;
      if (repositoryConnectionName != null && !repositoryConnectionName.isBlank()) {
        final IRepositoryConnectionManager repoMgr = RepositoryConnectionManagerFactory.make(tc);
        final IRepositoryConnection repoConn = repoMgr.load(repositoryConnectionName);
        if (repoConn != null) {
          final IRepositoryConnectorPool pool = RepositoryConnectorPoolFactory.make(tc);
          final IRepositoryConnector connector = pool.grab(repoConn);
          if (connector != null) {
            try {
              error = connector.processSpecificationPost(postParams, locale, docSpec, 0);
            } finally {
              pool.release(repoConn, connector);
            }
          }
        }
      }

      if (error == null) {
        for (int i = 0; i < safeStages.size(); i++) {
          final JobStageSpecRequest stage = safeStages.get(i);
          if (stage.connectionName() == null || stage.connectionName().isBlank()) {
            continue;
          }
          final int seq = 1 + i;
          final Specification spec = stageSpecs.get(i);
          error = processStageSpecificationPost(tc, stage.stageType(), stage.connectionName(), postParams, locale, spec, seq);
          if (error != null) {
            break;
          }
        }
      }

      return buildJobUiResponse(
          tc, repositoryConnectionName, docSpec, safeStages, stageSpecs,
          nextTab, nextSeq, locale, passwordMapper, error);
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Job Connector UI Process Error", e.getMessage(), e);
    }
  }

  private ConnectionUiResponse buildConnectionUiResponse(
      final IThreadContext tc,
      final String resourceType,
      final String className,
      final ConfigParams params,
      final String requestedTab,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final String error) throws Exception {
    final ArrayList<String> tabs = new ArrayList<>();
    final StringHttpOutput headerOut = new StringHttpOutput(passwordMapper);
    invokeOutputConfigurationHeader(tc, resourceType, className, headerOut, locale, params, tabs);

    String activeTab = requestedTab;
    if (activeTab == null || activeTab.isBlank() || !tabs.contains(activeTab)) {
      activeTab = tabs.isEmpty() ? "" : tabs.get(0);
    }

    final StringHttpOutput bodyOut = new StringHttpOutput(passwordMapper);
    invokeOutputConfigurationBody(tc, resourceType, className, bodyOut, locale, params, activeTab);

    return new ConnectionUiResponse(
        resourceType,
        className,
        tabs,
        activeTab,
        headerOut.toString(),
        bodyOut.toString(),
        configToMap(params),
        error);
  }

  private JobUiResponse buildJobUiResponse(
      final IThreadContext tc,
      final String repositoryConnectionName,
      final Specification docSpec,
      final List<JobStageSpecRequest> stages,
      final List<Specification> stageSpecs,
      final String requestedTab,
      final Integer requestedSeq,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final String error) throws Exception {
    final List<JobTabDescriptor> tabs = new ArrayList<>();
    final StringHttpOutput headerOut = new StringHttpOutput(passwordMapper);

    final IRepositoryConnectionManager repoMgr = RepositoryConnectionManagerFactory.make(tc);
    final IRepositoryConnection repoConn = (repositoryConnectionName != null && !repositoryConnectionName.isBlank())
        ? repoMgr.load(repositoryConnectionName)
        : null;

    if (repoConn != null) {
      final List<String> repoTabs = new ArrayList<>();
      final IRepositoryConnectorPool pool = RepositoryConnectorPoolFactory.make(tc);
      final IRepositoryConnector connector = pool.grab(repoConn);
      if (connector != null) {
        try {
          connector.outputSpecificationHeader(headerOut, locale, docSpec, 0, repoTabs);
        } finally {
          pool.release(repoConn, connector);
        }
      }
      for (final String tabName : repoTabs) {
        tabs.add(new JobTabDescriptor(tabName, 0, "repository", repositoryConnectionName));
      }
    }

    for (int i = 0; i < stages.size(); i++) {
      final JobStageSpecRequest stage = stages.get(i);
      if (stage.connectionName() == null || stage.connectionName().isBlank()) {
        continue;
      }
      final int seq = 1 + i;
      final List<String> stageTabs = new ArrayList<>();
      outputStageSpecificationHeader(tc, stage.stageType(), stage.connectionName(), headerOut, locale, stageSpecs.get(i), seq, stageTabs);
      for (final String tabName : stageTabs) {
        tabs.add(new JobTabDescriptor(tabName, seq, stage.stageType(), stage.connectionName()));
      }
    }

    String activeTab = requestedTab != null ? requestedTab : "";
    int activeSeq = requestedSeq != null ? requestedSeq : -1;
    boolean matched = false;
    for (final JobTabDescriptor td : tabs) {
      if (td.tabName().equals(activeTab) && (activeSeq < 0 || td.sequenceNumber() == activeSeq)) {
        activeSeq = td.sequenceNumber();
        matched = true;
        break;
      }
    }
    if (!matched && !tabs.isEmpty()) {
      activeTab = tabs.get(0).tabName();
      activeSeq = tabs.get(0).sequenceNumber();
    }

    final StringHttpOutput bodyOut = new StringHttpOutput(passwordMapper);
    if (repoConn != null) {
      final IRepositoryConnectorPool pool = RepositoryConnectorPoolFactory.make(tc);
      final IRepositoryConnector connector = pool.grab(repoConn);
      if (connector != null) {
        try {
          connector.outputSpecificationBody(bodyOut, locale, docSpec, 0, activeSeq, activeTab);
        } finally {
          pool.release(repoConn, connector);
        }
      }
    }
    for (int i = 0; i < stages.size(); i++) {
      final JobStageSpecRequest stage = stages.get(i);
      if (stage.connectionName() == null || stage.connectionName().isBlank()) {
        continue;
      }
      final int seq = 1 + i;
      outputStageSpecificationBody(tc, stage.stageType(), stage.connectionName(), bodyOut, locale, stageSpecs.get(i), seq, activeSeq, activeTab);
    }

    final List<String> relationshipTypes = new ArrayList<>();
    if (repoConn != null && repoConn.getClassName() != null && !repoConn.getClassName().isBlank()) {
      final String[] rels = RepositoryConnectorFactory.getRelationshipTypes(tc, repoConn.getClassName());
      if (rels != null) {
        relationshipTypes.addAll(Arrays.asList(rels));
      }
    }

    final List<Map<String, Object>> stageSpecMaps = new ArrayList<>();
    for (final Specification spec : stageSpecs) {
      stageSpecMaps.add(specToMap(spec));
    }

    return new JobUiResponse(
        tabs,
        activeTab,
        activeSeq,
        headerOut.toString(),
        bodyOut.toString(),
        specToMap(docSpec),
        stageSpecMaps,
        relationshipTypes,
        error);
  }

  public ConnectionViewResponse viewConnectionUi(
      final String resourceType,
      final String connectionName,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_VIEW_CONNECTIONS);
    if (connectionName == null || connectionName.isBlank()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid Request", "connectionName is required.");
    }
    final IThreadContext tc = ThreadContextFactory.make();
    final StringHttpOutput out = new StringHttpOutput(passwordMapper);
    try {
      return switch (resourceType) {
        case "repository-connections" -> {
          final IRepositoryConnection conn = RepositoryConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          RepositoryConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final IRepositoryConnectorPool pool = RepositoryConnectorPoolFactory.make(tc);
            final IRepositoryConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        case "output-connections" -> {
          final IOutputConnection conn = OutputConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          OutputConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final IOutputConnectorPool pool = OutputConnectorPoolFactory.make(tc);
            final IOutputConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        case "transformation-connections" -> {
          final ITransformationConnection conn = TransformationConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          TransformationConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final ITransformationConnectorPool pool = TransformationConnectorPoolFactory.make(tc);
            final ITransformationConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        case "authority-connections" -> {
          final IAuthorityConnection conn = AuthorityConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          AuthorityConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final IAuthorityConnectorPool pool = AuthorityConnectorPoolFactory.make(tc);
            final IAuthorityConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        case "mapping-connections" -> {
          final IMappingConnection conn = MappingConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          MappingConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final IMappingConnectorPool pool = MappingConnectorPoolFactory.make(tc);
            final IMappingConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        case "notification-connections" -> {
          final INotificationConnection conn = NotificationConnectionManagerFactory.make(tc).load(connectionName);
          if (conn == null) {
            throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Connection not found: " + connectionName);
          }
          NotificationConnectorFactory.viewConfiguration(tc, conn.getClassName(), out, locale, conn.getConfigParams());
          String status;
          try {
            final INotificationConnectorPool pool = NotificationConnectorPoolFactory.make(tc);
            final INotificationConnector c = pool.grab(conn);
            if (c == null) {
              status = "Connector is not installed";
            } else {
              try {
                status = c.check();
              } finally {
                pool.release(conn, c);
              }
            }
          } catch (Exception e) {
            status = "Threw exception: " + e.getMessage();
          }
          yield new ConnectionViewResponse(resourceType, connectionName, status, out.toString());
        }
        default -> new ConnectionViewResponse(resourceType, connectionName, "N/A", "");
      };
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Connection View Error", e.getMessage(), e);
    }
  }

  public JobViewResponse viewJobUi(
      final String jobId,
      final Locale locale,
      final PasswordMapper passwordMapper,
      final IAuthorizer authorizer) {
    requireCapability(authorizer, IAuthorizer.CAPABILITY_VIEW_JOBS);
    if (jobId == null || jobId.isBlank()) {
      throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Invalid Request", "jobId is required.");
    }
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      final IJobDescription job = JobManagerFactory.make(tc).load(Long.valueOf(jobId), true);
      if (job == null) {
        throw new ApiV2Exception(HttpStatus.NOT_FOUND, "Not Found", "Job not found: " + jobId);
      }
      final List<JobStageView> views = new ArrayList<>();

      final IRepositoryConnection repoConn = RepositoryConnectionManagerFactory.make(tc).load(job.getConnectionName());
      if (repoConn != null) {
        final StringHttpOutput out = new StringHttpOutput(passwordMapper);
        final IRepositoryConnectorPool pool = RepositoryConnectorPoolFactory.make(tc);
        final IRepositoryConnector c = pool.grab(repoConn);
        if (c != null) {
          try {
            c.viewSpecification(out, locale, job.getSpecification(), 0);
          } finally {
            pool.release(repoConn, c);
          }
        }
        views.add(new JobStageView(0, "repository", job.getConnectionName(), out.toString()));
      }

      for (int j = 0; j < job.countPipelineStages(); j++) {
        final String stageConnName = job.getPipelineStageConnectionName(j);
        final Specification spec = job.getPipelineStageSpecification(j);
        final StringHttpOutput out = new StringHttpOutput(passwordMapper);
        if (job.getPipelineStageIsOutputConnection(j)) {
          final IOutputConnection oc = OutputConnectionManagerFactory.make(tc).load(stageConnName);
          if (oc != null) {
            final IOutputConnectorPool pool = OutputConnectorPoolFactory.make(tc);
            final IOutputConnector c = pool.grab(oc);
            if (c != null) {
              try {
                c.viewSpecification(out, locale, spec, 1 + j);
              } finally {
                pool.release(oc, c);
              }
            }
          }
          views.add(new JobStageView(1 + j, "output", stageConnName, out.toString()));
        } else {
          final ITransformationConnection tcConn = TransformationConnectionManagerFactory.make(tc).load(stageConnName);
          if (tcConn != null) {
            final ITransformationConnectorPool pool = TransformationConnectorPoolFactory.make(tc);
            final ITransformationConnector c = pool.grab(tcConn);
            if (c != null) {
              try {
                c.viewSpecification(out, locale, spec, 1 + j);
              } finally {
                pool.release(tcConn, c);
              }
            }
          }
          views.add(new JobStageView(1 + j, "transformation", stageConnName, out.toString()));
        }
      }

      for (int j = 0; j < job.countNotifications(); j++) {
        final String notifConnName = job.getNotificationConnectionName(j);
        final Specification spec = job.getNotificationSpecification(j);
        final StringHttpOutput out = new StringHttpOutput(passwordMapper);
        final INotificationConnection nc = NotificationConnectionManagerFactory.make(tc).load(notifConnName);
        if (nc != null) {
          final INotificationConnectorPool pool = NotificationConnectorPoolFactory.make(tc);
          final INotificationConnector c = pool.grab(nc);
          if (c != null) {
            try {
              c.viewSpecification(out, locale, spec, 1 + job.countPipelineStages() + j);
            } finally {
              pool.release(nc, c);
            }
          }
        }
        views.add(new JobStageView(1 + job.countPipelineStages() + j, "notification", notifConnName, out.toString()));
      }

      return new JobViewResponse(jobId, views);
    } catch (ApiV2Exception e) {
      throw e;
    } catch (Exception e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Job View Error", e.getMessage(), e);
    }
  }

  private void outputStageSpecificationHeader(
      final IThreadContext tc,
      final String stageType,
      final String connectionName,
      final IHTTPOutput out,
      final Locale locale,
      final Specification spec,
      final int seq,
      final List<String> tabs) throws Exception {
    switch (normalizeStageType(stageType)) {
      case "output" -> {
        final IOutputConnectionManager mgr = OutputConnectionManagerFactory.make(tc);
        final IOutputConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final IOutputConnectorPool pool = OutputConnectorPoolFactory.make(tc);
          final IOutputConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationHeader(out, locale, spec, seq, tabs);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      case "transformation" -> {
        final ITransformationConnectionManager mgr = TransformationConnectionManagerFactory.make(tc);
        final ITransformationConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final ITransformationConnectorPool pool = TransformationConnectorPoolFactory.make(tc);
          final ITransformationConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationHeader(out, locale, spec, seq, tabs);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      case "notification" -> {
        final INotificationConnectionManager mgr = NotificationConnectionManagerFactory.make(tc);
        final INotificationConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final INotificationConnectorPool pool = NotificationConnectorPoolFactory.make(tc);
          final INotificationConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationHeader(out, locale, spec, seq, tabs);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      default -> {}
    }
  }

  private void outputStageSpecificationBody(
      final IThreadContext tc,
      final String stageType,
      final String connectionName,
      final IHTTPOutput out,
      final Locale locale,
      final Specification spec,
      final int seq,
      final int activeSeq,
      final String activeTab) throws Exception {
    switch (normalizeStageType(stageType)) {
      case "output" -> {
        final IOutputConnectionManager mgr = OutputConnectionManagerFactory.make(tc);
        final IOutputConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final IOutputConnectorPool pool = OutputConnectorPoolFactory.make(tc);
          final IOutputConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationBody(out, locale, spec, seq, activeSeq, activeTab);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      case "transformation" -> {
        final ITransformationConnectionManager mgr = TransformationConnectionManagerFactory.make(tc);
        final ITransformationConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final ITransformationConnectorPool pool = TransformationConnectorPoolFactory.make(tc);
          final ITransformationConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationBody(out, locale, spec, seq, activeSeq, activeTab);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      case "notification" -> {
        final INotificationConnectionManager mgr = NotificationConnectionManagerFactory.make(tc);
        final INotificationConnection conn = mgr.load(connectionName);
        if (conn != null) {
          final INotificationConnectorPool pool = NotificationConnectorPoolFactory.make(tc);
          final INotificationConnector connector = pool.grab(conn);
          if (connector != null) {
            try {
              connector.outputSpecificationBody(out, locale, spec, seq, activeSeq, activeTab);
            } finally {
              pool.release(conn, connector);
            }
          }
        }
      }
      default -> {}
    }
  }

  private String processStageSpecificationPost(
      final IThreadContext tc,
      final String stageType,
      final String connectionName,
      final IPostParameters postParams,
      final Locale locale,
      final Specification spec,
      final int seq) throws Exception {
    return switch (normalizeStageType(stageType)) {
      case "output" -> {
        final IOutputConnectionManager mgr = OutputConnectionManagerFactory.make(tc);
        final IOutputConnection conn = mgr.load(connectionName);
        if (conn == null) {
          yield null;
        }
        final IOutputConnectorPool pool = OutputConnectorPoolFactory.make(tc);
        final IOutputConnector connector = pool.grab(conn);
        if (connector == null) {
          yield null;
        }
        try {
          yield connector.processSpecificationPost(postParams, locale, spec, seq);
        } finally {
          pool.release(conn, connector);
        }
      }
      case "transformation" -> {
        final ITransformationConnectionManager mgr = TransformationConnectionManagerFactory.make(tc);
        final ITransformationConnection conn = mgr.load(connectionName);
        if (conn == null) {
          yield null;
        }
        final ITransformationConnectorPool pool = TransformationConnectorPoolFactory.make(tc);
        final ITransformationConnector connector = pool.grab(conn);
        if (connector == null) {
          yield null;
        }
        try {
          yield connector.processSpecificationPost(postParams, locale, spec, seq);
        } finally {
          pool.release(conn, connector);
        }
      }
      case "notification" -> {
        final INotificationConnectionManager mgr = NotificationConnectionManagerFactory.make(tc);
        final INotificationConnection conn = mgr.load(connectionName);
        if (conn == null) {
          yield null;
        }
        final INotificationConnectorPool pool = NotificationConnectorPoolFactory.make(tc);
        final INotificationConnector connector = pool.grab(conn);
        if (connector == null) {
          yield null;
        }
        try {
          yield connector.processSpecificationPost(postParams, locale, spec, seq);
        } finally {
          pool.release(conn, connector);
        }
      }
      default -> null;
    };
  }

  private void invokeOutputConfigurationHeader(
      final IThreadContext tc,
      final String resourceType,
      final String className,
      final IHTTPOutput out,
      final Locale locale,
      final ConfigParams params,
      final ArrayList<String> tabs) throws Exception {
    switch (resourceType) {
      case "repository-connections" -> RepositoryConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      case "output-connections" -> OutputConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      case "transformation-connections" -> TransformationConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      case "authority-connections" -> AuthorityConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      case "mapping-connections" -> MappingConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      case "notification-connections" -> NotificationConnectorFactory.outputConfigurationHeader(tc, className, out, locale, params, tabs);
      default -> throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unsupported Resource Type",
          "Connector UI is not supported for: " + resourceType);
    }
  }

  private void invokeOutputConfigurationBody(
      final IThreadContext tc,
      final String resourceType,
      final String className,
      final IHTTPOutput out,
      final Locale locale,
      final ConfigParams params,
      final String tabName) throws Exception {
    switch (resourceType) {
      case "repository-connections" -> RepositoryConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      case "output-connections" -> OutputConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      case "transformation-connections" -> TransformationConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      case "authority-connections" -> AuthorityConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      case "mapping-connections" -> MappingConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      case "notification-connections" -> NotificationConnectorFactory.outputConfigurationBody(tc, className, out, locale, params, tabName);
      default -> throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unsupported Resource Type",
          "Connector UI is not supported for: " + resourceType);
    }
  }

  private String invokeProcessConfigurationPost(
      final IThreadContext tc,
      final String resourceType,
      final String className,
      final IPostParameters postParams,
      final Locale locale,
      final ConfigParams params) throws Exception {
    return switch (resourceType) {
      case "repository-connections" -> RepositoryConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      case "output-connections" -> OutputConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      case "transformation-connections" -> TransformationConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      case "authority-connections" -> AuthorityConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      case "mapping-connections" -> MappingConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      case "notification-connections" -> NotificationConnectorFactory.processConfigurationPost(tc, className, postParams, locale, params);
      default -> throw new ApiV2Exception(HttpStatus.BAD_REQUEST, "Unsupported Resource Type",
          "Connector UI is not supported for: " + resourceType);
    };
  }

  private ConfigParams resolveConfigParams(
      final IThreadContext tc,
      final String resourceType,
      final String connectionName,
      final Map<String, Object> configuration) throws Exception {
    if (configuration != null && !configuration.isEmpty()) {
      final ConfigParams params = new ConfigParams();
      params.fromJSON(jsonMapper.writeValueAsString(configuration));
      return params;
    }
    if (connectionName != null && !connectionName.isBlank()) {
      final ConfigParams loaded = loadExistingConfigParams(tc, resourceType, connectionName);
      if (loaded != null) {
        return loaded;
      }
    }
    return new ConfigParams();
  }

  private ConfigParams loadExistingConfigParams(
      final IThreadContext tc, final String resourceType, final String connectionName) throws Exception {
    return switch (resourceType) {
      case "repository-connections" -> {
        final IRepositoryConnection c = RepositoryConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      case "output-connections" -> {
        final IOutputConnection c = OutputConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      case "transformation-connections" -> {
        final ITransformationConnection c = TransformationConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      case "authority-connections" -> {
        final IAuthorityConnection c = AuthorityConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      case "mapping-connections" -> {
        final IMappingConnection c = MappingConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      case "notification-connections" -> {
        final INotificationConnection c = NotificationConnectionManagerFactory.make(tc).load(connectionName);
        yield c != null ? c.getConfigParams() : null;
      }
      default -> null;
    };
  }

  private Specification resolveJobDocSpec(
      final IThreadContext tc, final String jobId, final Map<String, Object> specMap) throws Exception {
    if (specMap != null && !specMap.isEmpty()) {
      final Specification spec = new Specification();
      spec.fromJSON(jsonMapper.writeValueAsString(specMap));
      return spec;
    }
    if (jobId != null && !jobId.isBlank()) {
      try {
        final IJobManager mgr = JobManagerFactory.make(tc);
        final IJobDescription job = mgr.load(Long.valueOf(jobId), true);
        if (job != null && job.getSpecification() != null) {
          return job.getSpecification();
        }
      } catch (NumberFormatException ignored) {
        // Ignore non-numeric jobId
      }
    }
    return new Specification();
  }

  private List<Specification> resolveStageSpecs(
      final IThreadContext tc, final String jobId, final List<JobStageSpecRequest> stages) throws Exception {
    IJobDescription existingJob = null;
    if (jobId != null && !jobId.isBlank()) {
      try {
        existingJob = JobManagerFactory.make(tc).load(Long.valueOf(jobId), true);
      } catch (NumberFormatException ignored) {
        // Ignore
      }
    }
    final List<Specification> result = new ArrayList<>();
    for (int i = 0; i < stages.size(); i++) {
      final JobStageSpecRequest stage = stages.get(i);
      if (stage.specification() != null && !stage.specification().isEmpty()) {
        final Specification spec = new Specification();
        spec.fromJSON(jsonMapper.writeValueAsString(stage.specification()));
        result.add(spec);
      } else if (existingJob != null) {
        if ("notification".equals(normalizeStageType(stage.stageType()))) {
          Specification loaded = null;
          for (int n = 0; n < existingJob.countNotifications(); n++) {
            if (stage.connectionName() != null && stage.connectionName().equals(existingJob.getNotificationConnectionName(n))) {
              loaded = existingJob.getNotificationSpecification(n);
              break;
            }
          }
          result.add(loaded != null ? loaded : new Specification());
        } else if (i < existingJob.countPipelineStages() && existingJob.getPipelineStageSpecification(i) != null) {
          result.add(existingJob.getPipelineStageSpecification(i));
        } else {
          result.add(new Specification());
        }
      } else {
        result.add(new Specification());
      }
    }
    return result;
  }

  private Map<String, Object> configToMap(final ConfigParams params) throws Exception {
    final String json = params.toJSON();
    if (json == null || json.isBlank()) {
      return new LinkedHashMap<>();
    }
    return jsonMapper.readValue(json, MAP_TYPE);
  }

  private Map<String, Object> specToMap(final Specification spec) throws Exception {
    final String json = spec.toJSON();
    if (json == null || json.isBlank()) {
      return new LinkedHashMap<>();
    }
    return jsonMapper.readValue(json, MAP_TYPE);
  }

  private static String normalizeStageType(final String stageType) {
    if (stageType == null) {
      return "";
    }
    return stageType.trim().toLowerCase(Locale.ROOT);
  }

  private static void requireCapability(final IAuthorizer authorizer, final int capability) {
    if (authorizer == null) {
      throw new ApiV2Exception(HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication required.");
    }
    try {
      final IThreadContext tc = ThreadContextFactory.make();
      if (!authorizer.checkAllowed(tc, capability)) {
        throw new ApiV2Exception(HttpStatus.FORBIDDEN, "Forbidden", "Insufficient permissions for this operation.");
      }
    } catch (ManifoldCFException e) {
      throw new ApiV2Exception(HttpStatus.INTERNAL_SERVER_ERROR, "Authorization Error", e.getMessage(), e);
    }
  }

  /**
   * Captures connector-rendered HTML/JS into a StringBuilder with PasswordMapper support.
   */
  static final class StringHttpOutput implements IHTTPOutput {
    private final StringBuilder sb = new StringBuilder();
    private final PasswordMapper passwordMapper;

    StringHttpOutput(final PasswordMapper passwordMapper) {
      this.passwordMapper = passwordMapper != null ? passwordMapper : new PasswordMapper();
    }

    @Override public void flush() {}
    @Override public void newLine() { sb.append('\n'); }
    @Override public void print(final boolean b) { sb.append(b); }
    @Override public void print(final char c) { sb.append(c); }
    @Override public void print(final char[] c) { sb.append(c); }
    @Override public void print(final double d) { sb.append(d); }
    @Override public void print(final float f) { sb.append(f); }
    @Override public void print(final int i) { sb.append(i); }
    @Override public void print(final long l) { sb.append(l); }
    @Override public void print(final Object o) { sb.append(o); }
    @Override public void print(final String s) { sb.append(s); }
    @Override public void println(final boolean b) { sb.append(b).append('\n'); }
    @Override public void println(final char c) { sb.append(c).append('\n'); }
    @Override public void println(final char[] c) { sb.append(c).append('\n'); }
    @Override public void println(final double d) { sb.append(d).append('\n'); }
    @Override public void println(final float f) { sb.append(f).append('\n'); }
    @Override public void println(final int i) { sb.append(i).append('\n'); }
    @Override public void println(final long l) { sb.append(l).append('\n'); }
    @Override public void println(final Object o) { sb.append(o).append('\n'); }
    @Override public void println(final String s) { sb.append(s).append('\n'); }

    @Override
    public String mapPasswordToKey(final String password) {
      return passwordMapper.mapPasswordToKey(password);
    }

    @Override
    public String mapKeyToPassword(final String key) {
      return passwordMapper.mapKeyToPassword(key);
    }

    @Override
    public String toString() {
      return sb.toString();
    }
  }

  /**
   * Map-backed {@link IPostParameters} implementation for REST API v2 connector form posts.
   */
  static final class MapPostParameters implements IPostParameters {
    private final Map<String, String[]> params = new LinkedHashMap<>();
    private final Map<String, byte[]> binaries = new LinkedHashMap<>();
    private final PasswordMapper passwordMapper;

    MapPostParameters(
        final Map<String, List<String>> formFields,
        final Map<String, String> binaryFieldsBase64,
        final PasswordMapper passwordMapper) {
      this.passwordMapper = passwordMapper != null ? passwordMapper : new PasswordMapper();
      if (formFields != null) {
        for (final Map.Entry<String, List<String>> entry : formFields.entrySet()) {
          final List<String> vals = entry.getValue();
          if (vals != null) {
            params.put(entry.getKey(), vals.toArray(new String[0]));
          }
        }
      }
      if (binaryFieldsBase64 != null) {
        for (final Map.Entry<String, String> entry : binaryFieldsBase64.entrySet()) {
          if (entry.getValue() != null && !entry.getValue().isEmpty()) {
            binaries.put(entry.getKey(), Base64.getDecoder().decode(entry.getValue()));
          }
        }
      }
    }

    @Override
    public String[] getParameterValues(final String name) {
      return params.get(name);
    }

    @Override
    public String getParameter(final String name) {
      final String[] vals = params.get(name);
      return (vals != null && vals.length > 0) ? vals[0] : null;
    }

    @Override
    public BinaryInput getBinaryStream(final String name) throws ManifoldCFException {
      final byte[] bytes = binaries.get(name);
      if (bytes == null) {
        return null;
      }
      try {
        return new TempFileInput(new ByteArrayInputStream(bytes));
      } catch (IOException e) {
        throw new ManifoldCFException("Failed to read uploaded binary field: " + name, e);
      }
    }

    @Override
    public byte[] getBinaryBytes(final String name) {
      return binaries.get(name);
    }

    @Override
    public void setParameter(final String name, final String value) {
      if (value == null) {
        params.remove(name);
      } else {
        params.put(name, new String[] { value });
      }
    }

    @Override
    public void setParameterValues(final String name, final String[] values) {
      if (values == null) {
        params.remove(name);
      } else {
        params.put(name, values);
      }
    }

    @Override
    public String mapPasswordToKey(final String password) {
      return passwordMapper.mapPasswordToKey(password);
    }

    @Override
    public String mapKeyToPassword(final String key) {
      return passwordMapper.mapKeyToPassword(key);
    }
  }
}
