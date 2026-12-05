# Health checks
Beluga exposes a health endpoint for Docker health checks, Kubernetes probes and uptime monitors. It is provided by
Spring Boot Actuator. Only the health endpoint is enabled; every other Actuator endpoint (such as `env`, `metrics` or
`info`) is disabled and returns 404.

# Contents
* [Endpoints](#endpoints)
* [What is checked](#what-is-checked)
* [Responses](#responses)
* [Docker](#docker)
* [Docker Compose](#docker-compose)
* [Kubernetes](#kubernetes)

# Endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/actuator/health` | Overall health, including the database and disk space. Use it for Docker health checks and uptime monitors. |
| GET | `/actuator/health/liveness` | Whether the application is running. Use it for a Kubernetes liveness probe. |
| GET | `/actuator/health/readiness` | Whether the application is ready to accept requests. Use it for a Kubernetes readiness probe. |

The health endpoints don't require authentication.

# What is checked

| Check | Included in |
| --- | --- |
| Database (SQLite or PostgreSQL, whichever is configured) | `/actuator/health` |
| Free disk space in the working directory (`/app` in Docker), DOWN below 10MB | `/actuator/health` |
| Liveness state of the application | `/actuator/health/liveness` |
| Readiness state of the application | `/actuator/health/readiness` |

The liveness and readiness endpoints don't check the database, so a database outage doesn't make an orchestrator
restart Beluga. Result storage isn't checked: neither the file system nor S3 storage adds a health check, so the
health endpoints never make network calls to S3.

# Responses
- **200 OK** with status `UP` when every check passes.
- **503 Service Unavailable** with status `DOWN` when a check fails.

`/actuator/health` also lists the available probe groups:
```json
{"groups":["liveness","readiness"],"status":"UP"}
```

`/actuator/health/liveness` and `/actuator/health/readiness` only return the status:
```json
{"status":"UP"}
```

The response only contains the overall status. It doesn't say which check failed and doesn't contain any details about
the database or the host, so the endpoint doesn't leak information about your infrastructure. When the status is DOWN,
the Beluga logs show why.

# Docker
The Docker image has a built-in health check that calls `/actuator/health` every 30 seconds, after a start period of
60 seconds. The container is marked `unhealthy` after 3 failed checks in a row. `docker ps` shows the health status.

The health check calls port 8080 inside the container. If you change the port with `server.port`, override the health
check with `--health-cmd`, for example:
```shell
docker run -p 9090:9090 -e SERVER_PORT=9090 \
--health-cmd "curl -fs http://localhost:9090/actuator/health || exit 1" spookybuster/beluga:v1.0
```

# Docker Compose
The built-in health check also works in Docker Compose, so another service can wait until Beluga is healthy:
```yaml
services:
  beluga:
    image: spookybuster/beluga:v1.0
    ports:
      - "8080:8080"
  my-service:
    image: my-service
    depends_on:
      beluga:
        condition: service_healthy
```

To use different timings, define a `healthcheck` on the Beluga service:
```yaml
services:
  beluga:
    image: spookybuster/beluga:v1.0
    healthcheck:
      test: ["CMD", "curl", "-fs", "http://localhost:8080/actuator/health"]
      interval: 10s
      timeout: 10s
      start_period: 60s
      retries: 3
```

# Kubernetes
```yaml
containers:
  - name: beluga
    image: spookybuster/beluga:v1.0
    ports:
      - containerPort: 8080
    livenessProbe:
      httpGet:
        path: /actuator/health/liveness
        port: 8080
      initialDelaySeconds: 60
      periodSeconds: 10
    readinessProbe:
      httpGet:
        path: /actuator/health/readiness
        port: 8080
      initialDelaySeconds: 30
      periodSeconds: 10
```

Beluga keeps its job execution state in memory and only supports a single instance, so run it with one replica.
