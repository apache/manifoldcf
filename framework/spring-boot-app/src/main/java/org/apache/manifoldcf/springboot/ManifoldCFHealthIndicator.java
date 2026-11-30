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

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Spring Boot Actuator {@link HealthIndicator} reporting ManifoldCF AgentsDaemon lifecycle status.
 */
@Component("manifoldcf")
public class ManifoldCFHealthIndicator implements HealthIndicator {

  private final ManifoldCFLifecycle lifecycle;

  public ManifoldCFHealthIndicator(final ManifoldCFLifecycle lifecycle) {
    this.lifecycle = lifecycle;
  }

  @Override
  public Health health() {
    if (!lifecycle.isBootstrapEnabled()) {
      return Health.up()
          .withDetail("bootstrap", "disabled")
          .build();
    }
    if (lifecycle.isRunning() && lifecycle.isDaemonAlive()) {
      return Health.up()
          .withDetail("agentsDaemon", "running")
          .build();
    }
    return Health.down()
        .withDetail("agentsDaemon", lifecycle.isRunning() ? "stopped" : "not-started")
        .build();
  }
}
