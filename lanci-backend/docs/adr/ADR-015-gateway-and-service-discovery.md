# ADR-015: nginx stays the gateway; Consul adds service discovery and health checks

Status: accepted (Sprint 4). Relates to: architecture v1.3 sections 3.2 and 4.4 (the one public door); ADR-014.

## Context

The platform now has four services (identity, marketplace, ai, and the proxy in front). Until now the proxy
and the services found each other through fixed names in `docker-compose.yml`. That works for one copy of each
service, but it has no notion of "healthy": a stopped service still receives traffic until nginx gives up, and a
second copy cannot be added without editing the proxy. The team asked for a gateway and service discovery.
Architecture v1.3 deliberately keeps one simple door (nginx), so the decision was to keep it and add discovery
underneath instead of replacing it with a second gateway product.

## Decision

- **Gateway: nginx, unchanged in role.** It still does HTTPS (in production), routing by path, rate limits,
  request id and security headers, and still does not decide permissions (each service checks the token).
- **Discovery: Consul.** One Consul agent runs in Compose at a fixed address (`10.250.0.10`, DNS on port 53).
- **Services register themselves** at start-up and remove themselves at shutdown, with an HTTP health check
  every 10 seconds (`/actuator/health`, or `/healthz` for ai-service); a service that stays unhealthy for a
  minute is dropped. Java services share `ConsulRegistrar` in platform-lib, ai-service has its own small client.
  It is switched on only by `LANCI_DISCOVERY_CONSUL_URL`; if Consul is late the service keeps retrying and never
  fails to start; with the variable unset (local development, tests) nothing changes.
- **nginx asks Consul's DNS** for `<service>.service.consul` through a `resolver` and variables, so it looks the
  names up again every 5 seconds. Only healthy instances are in the answer; several instances are shared by round
  robin. Ports stay fixed per service (8081, 8083, 8084).
- **Services find each other the same way**: marketplace and ai-service reach identity (and ai-service reaches
  marketplace) at `<service>.service.consul`. Their containers use Consul as DNS server, and Consul passes every
  other name (postgres, mailhog) on to Docker's DNS (`-recursor`).

## Checked

Run on this machine with the real `hashicorp/consul:1.20` and `nginx:1.27.2-alpine` images, the three services
running as dev processes and registering at the host address (not as built images):
- all three registered and passed their health checks; nginx, using the real `nginx.conf` (only the ports
  changed to the dev ports), routed `/api/v1/auth`, `/.well-known`, `/api/v1/opportunities`, `/api/v1/portfolio`
  and `/api/v1/ai` to the right service, and a token from identity worked on the ai route;
- stopping marketplace made its check critical and the gateway answered 502 for its routes within 5 seconds,
  while identity kept answering; starting it again brought the routes back about 20 seconds later (JVM start-up
  included), with no change to nginx;
- a container using Consul as its DNS server resolved `identity-service.service.consul`, ordinary Docker names
  (through `-recursor`) and internet names.

Not checked: a full `docker compose up` with the built service images (they were not built), two copies of one
service at once, and removal on a clean shutdown (the shutdown call is covered by unit tests only; a killed
service is dropped by its failing check instead).

## Consequences

- Adding a second copy of a service is "start another container": it registers, nginx and the others see it.
  A crashed copy stops receiving traffic within about 10 to 15 seconds.
- Consul becomes something the platform depends on for finding services. It is a development agent here (one
  node, nothing kept after restart); production needs a three-server cluster and Consul's own access rules.
  If Consul is down, existing connections continue, but nginx and the services cannot resolve new names after
  their cached answers expire (5 seconds for nginx).
- When no healthy copy exists the gateway answers 502 (not a friendlier 503) and it takes up to about 5 seconds to notice.
- Ports are fixed per service in nginx, so every copy of a service must listen on the same port.
- Not done: tokens/ACLs for Consul, TLS between services, per-instance load balancing in the services' own
  clients (they rely on DNS round robin), and registering the web apps (they are static files).
