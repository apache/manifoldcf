# Building Apache ManifoldCF Spring Boot Docker Image (OpenJDK 25)

This image packages the unified Apache ManifoldCF Spring Boot executable WAR (`mcf-spring-boot-app.war`) together with the non-proprietary connectors, without the legacy Jetty libraries or classic WARs.

## Prerequisites

1. Download or build ManifoldCF 2.32+ so that the `dist/` directory is present in the build context (containing `web/war/mcf-spring-boot-app.war`, `example-spring-boot/`, `connector-lib/`, `connector-common-lib/`, `connector-lib-proprietary/`, `file-resources/`, and `connectors.xml`).

## Build

From the repository root:

```bash
docker build -f Dockerfile.spring-boot --build-arg="MCF_VERSION=2.32" -t apache/manifoldcf:2.32-spring-boot .
```

## Run

```bash
docker run -d -p 8345:8345 --name manifoldcf-spring-boot apache/manifoldcf:2.32-spring-boot
```

Custom JVM memory or port:

```bash
docker run -d -p 9090:9090 \
  -e MCF_PORT=9090 \
  -e MCF_JAVA_OPTS="-Xms512m -Xmx2g" \
  --name manifoldcf-spring-boot \
  apache/manifoldcf:2.32-spring-boot
```

Custom external configuration (for example, PostgreSQL via a mounted `properties.xml`):

```bash
docker run -d -p 8345:8345 \
  -v /path/to/properties.xml:/usr/share/manifoldcf/example-spring-boot/properties.xml:ro \
  --name manifoldcf-spring-boot \
  apache/manifoldcf:2.32-spring-boot
```

## Key Endpoints (default port `8345`)

- **Modern Admin Console UI:** `http://localhost:8345/ui/`
- **Legacy Crawler-UI:** `http://localhost:8345/index.jsp`
- **Swagger UI:** `http://localhost:8345/mcf-api-service/swagger-ui`
- **REST API v2:** `http://localhost:8345/api/v2/repository-connections`
- **OpenAPI 3.x (JSON / YAML):** `http://localhost:8345/api/v2/openapi` / `/api/v2/openapi.yaml`
- **Actuator Health (Docker `HEALTHCHECK`):** `http://localhost:8345/actuator/health`
- **Legacy REST API v1:** `http://localhost:8345/mcf-api-service/json/jobs`
- **Authority Service:** `http://localhost:8345/mcf-authority-service/UserACLs`
