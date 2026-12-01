# Licensed to the Apache Software Foundation (ASF) under one or more
# contributor license agreements.  See the NOTICE file distributed with
# this work for additional information regarding copyright ownership.
# The ASF licenses this file to You under the Apache License, Version 2.0
# (the "License"); you may not use this file except in compliance with
# the License.  You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

FROM eclipse-temurin:25-jre-resolute

ARG MCF_VERSION="2.32-SNAPSHOT"

ARG MCF_USER=manifoldcf
ARG MCF_USER_ID=100001

ARG MCF_GROUP=manifoldcf
ARG MCF_GROUP_ID=100002

ARG MCF_HOME=/usr/share/manifoldcf
ARG MCF_PORT=8345

ARG MCF_DIST=dist

RUN set -ex; \
    apt-get update; \
    apt-get install -y --no-install-recommends curl; \
    rm -rf /var/lib/apt/lists/*; \
    groupadd -r --gid "${MCF_GROUP_ID}" "${MCF_GROUP}"; \
    useradd -r --uid "${MCF_USER_ID}" --gid "${MCF_GROUP_ID}" "${MCF_USER}"; \
    install -d -o "${MCF_USER_ID}" -g "${MCF_GROUP_ID}" "${MCF_HOME}" "${MCF_HOME}/web" "${MCF_HOME}/web/war"

# Copy only the Spring Boot executable WAR, runtime example, and non-proprietary connectors
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/connector-common-lib/ ${MCF_HOME}/connector-common-lib/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/connector-lib/ ${MCF_HOME}/connector-lib/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/connector-lib-proprietary/ ${MCF_HOME}/connector-lib-proprietary/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/example-spring-boot/ ${MCF_HOME}/example-spring-boot/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/file-resources/ ${MCF_HOME}/file-resources/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/web/war/mcf-spring-boot-app.war ${MCF_HOME}/web/war/mcf-spring-boot-app.war
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/connectors.xml ${MCF_HOME}/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/DEPENDENCIES.txt ${MCF_HOME}/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/LICENSE.txt ${MCF_HOME}/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/NOTICE.txt ${MCF_HOME}/
COPY --chown=${MCF_USER_ID}:${MCF_GROUP_ID} ${MCF_DIST}/README.txt ${MCF_HOME}/

RUN set -ex; \
    chmod +x "${MCF_HOME}/example-spring-boot/start.sh"; \
    rm -rf "${MCF_HOME}/example-spring-boot"/dbname.*

LABEL maintainer="Apache ManifoldCF Developers <dev@manifoldcf.apache.org>"
LABEL org.opencontainers.image.title="Apache ManifoldCF (Spring Boot)"
LABEL org.opencontainers.image.ref.name="manifoldcf"
LABEL org.opencontainers.image.description="Apache ManifoldCF Spring Boot distribution with Modern Admin UI, REST API v2 (OpenAPI 3.x), legacy Crawler-UI, REST API v1, and Authority Service."
LABEL org.opencontainers.image.authors="Apache ManifoldCF Developers <dev@manifoldcf.apache.org>"
LABEL org.opencontainers.image.url="https://hub.docker.com/r/apache/manifoldcf"
LABEL org.opencontainers.image.source="https://github.com/apache/manifoldcf/blob/trunk/Dockerfile.spring-boot"
LABEL org.opencontainers.image.documentation="https://hub.docker.com/r/apache/manifoldcf"
LABEL org.opencontainers.image.version="${MCF_VERSION}"
LABEL org.opencontainers.image.licenses="Apache-2.0"
LABEL org.opencontainers.image.vendor="Apache Software Foundation"

ENV MCF_USER="${MCF_USER}" \
    MCF_USER_ID="${MCF_USER_ID}" \
    MCF_GROUP="${MCF_GROUP}" \
    MCF_GROUP_ID="${MCF_GROUP_ID}" \
    MCF_HOME="${MCF_HOME}" \
    MCF_PORT="${MCF_PORT}" \
    MCF_JAVA_OPTS="-Xms256m -Xmx1024m"

USER ${MCF_USER}
EXPOSE ${MCF_PORT}
WORKDIR ${MCF_HOME}/example-spring-boot

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS "http://localhost:${SERVER_PORT:-${MCF_PORT:-8345}}/actuator/health" || exit 1

CMD ["./start.sh"]
