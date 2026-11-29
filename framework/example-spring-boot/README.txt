Apache ManifoldCF — Spring Boot Example
=======================================

This example runs the unified Apache ManifoldCF Spring Boot executable WAR
(mcf-spring-boot-app.war), providing:
  - Crawler-UI Admin Console (JSP/JSTL)
  - REST API v2 with OpenAPI 3.x & Swagger UI
  - Declarative Configuration-as-Code (YAML/JSON export & import)
  - Legacy REST API v1 (/mcf-api-service/json/* and /api/json/*)
  - Authority Service (/UserACLs and /mcf-authority-service/UserACLs)
  - Embedded AgentsDaemon & HSQLDB

Quick Start
-----------
Unix / macOS:
  ./start.sh

Windows:
  start.bat

Custom port or JVM options:
  MCF_JAVA_OPTS="-Xms512m -Xmx2g" ./start.sh --server.port=9090

Key Endpoints (default port 8345, default credentials: admin / admin)
---------------------------------------------------------------------
  Modern UI (API v2):  http://localhost:8345/ui/
  Legacy Crawler-UI:   http://localhost:8345/index.jsp
  Swagger UI:          http://localhost:8345/mcf-api-service/swagger-ui
  OpenAPI 3.x (JSON):  http://localhost:8345/api/v2/openapi
  OpenAPI 3.x (YAML):  http://localhost:8345/api/v2/openapi.yaml
  REST API v2:         http://localhost:8345/api/v2/repository-connections
  Config-as-Code:      http://localhost:8345/api/v2/config/export?format=yaml
  Health Check:        http://localhost:8345/api/v2/health
  Actuator Health:     http://localhost:8345/actuator/health
  Legacy REST API v1:  http://localhost:8345/mcf-api-service/json/jobs
  Authority Service:   http://localhost:8345/UserACLs

Security Note
-------------
Before deploying outside a local test environment, change the default
admin/admin credentials in properties.xml (org.apache.manifoldcf.login.name
and org.apache.manifoldcf.login.password, or apilogin.*), deploy behind TLS,
and configure deployment-specific obfuscation keys. See SECURITY.md.
