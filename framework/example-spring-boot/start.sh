#!/usr/bin/env bash
#
# Licensed to the Apache Software Foundation (ASF) under one or more
# contributor license agreements. See the NOTICE file distributed with
# this work for additional information regarding copyright ownership.
# The ASF licenses this file to You under the Apache License, Version 2.0
# (the "License"); you may not use this file except in compliance with
# the License. You may obtain a copy of the License at
#
# http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA_CMD="$JAVA_HOME/bin/java"
else
  JAVA_CMD="java"
fi

WAR_FILE="$SCRIPT_DIR/../spring-boot-app/mcf-spring-boot-app.war"
if [ ! -f "$WAR_FILE" ]; then
  WAR_FILE="$SCRIPT_DIR/../web/war/mcf-spring-boot-app.war"
fi

if [ ! -f "$WAR_FILE" ]; then
  echo "Error: mcf-spring-boot-app.war not found in ../spring-boot-app or ../web/war." >&2
  exit 1
fi

echo "Starting Apache ManifoldCF (Spring Boot) from $SCRIPT_DIR ..."
exec "$JAVA_CMD" \
  --enable-preview \
  ${MCF_JAVA_OPTS:--Xms256m -Xmx1024m} \
  "-Dorg.apache.manifoldcf.configfile=$SCRIPT_DIR/properties.xml" \
  "-Dorg.apache.manifoldcf.logconfigfile=$SCRIPT_DIR/logging.xml" \
  -jar "$WAR_FILE" \
  "--manifoldcf.home=$SCRIPT_DIR" \
  "--spring.config.additional-location=optional:file:$SCRIPT_DIR/application.properties" \
  "$@"
