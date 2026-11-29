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
package org.apache.manifoldcf.springboot;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.manifoldcf.agents.system.AgentsDaemon;
import org.apache.manifoldcf.core.interfaces.IThreadContext;
import org.apache.manifoldcf.core.interfaces.ThreadContextFactory;
import org.apache.manifoldcf.crawler.system.ManifoldCF;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Manages the ManifoldCF environment and {@link AgentsDaemon} lifecycle via Spring's {@link SmartLifecycle},
 * ensuring startup runs after bean initialization and shutdown completes gracefully on SIGTERM.
 */
@Component
public class ManifoldCFLifecycle implements SmartLifecycle {

  private static final Logger LOG = LoggerFactory.getLogger(ManifoldCFLifecycle.class);

  private final boolean bootstrapEnabled;
  private final File homeDir;
  private final AtomicBoolean running = new AtomicBoolean(false);

  private AgentsDaemon agentsDaemon;
  private Thread agentsDaemonThread;

  public ManifoldCFLifecycle(
      @Value("${manifoldcf.bootstrap.enabled:true}") final boolean bootstrapEnabled,
      @Value("${manifoldcf.home:.}") final String homePath) {
    this.bootstrapEnabled = bootstrapEnabled;
    this.homeDir = new File(homePath);
  }

  @Override
  public void start() {
    if (!bootstrapEnabled || !running.compareAndSet(false, true)) {
      return;
    }
    try {
      if (!homeDir.exists() && !homeDir.mkdirs()) {
        LOG.warn("Could not create manifoldcf.home directory: {}", homeDir.getAbsolutePath());
      }

      String configFile = System.getProperty(ManifoldCF.lcfConfigFileProperty);
      if (configFile == null) {
        final File propsFile = new File(homeDir, "properties.xml");
        configFile = propsFile.getPath();
        System.setProperty(ManifoldCF.lcfConfigFileProperty, configFile);
      }
      ensureResourceCopied("/properties.xml", new File(configFile));
      ensureResourceCopied("/connectors.xml", new File(homeDir, "connectors.xml"));

      if (System.getProperty("org.apache.manifoldcf.logconfigfile") == null) {
        final File logFile = new File(homeDir, "logging.xml");
        System.setProperty("org.apache.manifoldcf.logconfigfile", logFile.getPath());
      }
      ensureResourceCopied("/logging.xml", new File(System.getProperty("org.apache.manifoldcf.logconfigfile")));

      final IThreadContext tc = ThreadContextFactory.make();
      ManifoldCF.initializeEnvironment(tc);
      ManifoldCF.createSystemDatabase(tc);
      ManifoldCF.installTables(tc);
      ManifoldCF.installSystemTables(tc);
      ManifoldCF.registerThisAgent(tc);
      ManifoldCF.reregisterAllConnectors(tc);

      AgentsDaemon.clearAgentsShutdownSignal(tc);
      agentsDaemon = new AgentsDaemon(ManifoldCF.getProcessID());
      agentsDaemonThread = new Thread(() -> {
        try {
          final IThreadContext daemonTc = ThreadContextFactory.make();
          agentsDaemon.runAgents(daemonTc);
          agentsDaemon.stopAgents(daemonTc);
        } catch (Exception e) {
          LOG.error("ManifoldCF AgentsDaemon terminated with error", e);
        }
      }, "AgentsDaemonThread");
      agentsDaemonThread.start();
      LOG.info("ManifoldCF AgentsDaemon started (home={})", homeDir.getAbsolutePath());
    } catch (Exception e) {
      running.set(false);
      throw new IllegalStateException("Failed to bootstrap ManifoldCF environment", e);
    }
  }

  @Override
  public void stop() {
    if (!running.compareAndSet(true, false)) {
      return;
    }
    final IThreadContext tc = ThreadContextFactory.make();
    try {
      if (agentsDaemonThread != null) {
        AgentsDaemon.assertAgentsShutdownSignal(tc);
        agentsDaemonThread.join(30_000L);
        agentsDaemonThread = null;
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (Exception e) {
      LOG.warn("Error while stopping ManifoldCF AgentsDaemon", e);
    } finally {
      ManifoldCF.cleanUpEnvironment(tc);
      LOG.info("ManifoldCF environment stopped cleanly");
    }
  }

  @Override
  public boolean isRunning() {
    return running.get();
  }

  public boolean isBootstrapEnabled() {
    return bootstrapEnabled;
  }

  public boolean isDaemonAlive() {
    return agentsDaemonThread != null && agentsDaemonThread.isAlive();
  }

  private void ensureResourceCopied(final String resourceName, final File targetFile) throws Exception {
    if (targetFile.exists()) {
      return;
    }
    final File parent = targetFile.getParentFile();
    if (parent != null && !parent.exists()) {
      parent.mkdirs();
    }
    try (InputStream is = getClass().getResourceAsStream(resourceName);
         FileOutputStream os = new FileOutputStream(targetFile)) {
      if (is != null) {
        is.transferTo(os);
      }
    }
  }
}
