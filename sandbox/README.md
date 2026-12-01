# RAM IA isolated sandbox runner

This service is intentionally separate from the RAM IA API. Deploy it only on a dedicated, disposable Linux VM with Docker installed and no access to production databases, credentials, or private networks.

## Build and prepare

```bash
docker build -t ramia-sandbox-runner:latest .
docker pull python:3.12-alpine
```

Run the runner with a long random HMAC secret and the Docker socket:

```bash
docker run -d --name ramia-sandbox-runner --restart unless-stopped \
  -p 127.0.0.1:8090:8090 \
  -e RAMIA_SANDBOX_HMAC_SECRET='REPLACE_WITH_AT_LEAST_32_RANDOM_CHARACTERS' \
  -e RAMIA_SANDBOX_IMAGE='python:3.12-alpine' \
  -v /var/run/docker.sock:/var/run/docker.sock \
  ramia-sandbox-runner:latest
```

Expose this service only behind an HTTPS reverse proxy and firewall. Set RAMIA_SANDBOX_URL and the same HMAC secret in the RAM IA API environment. Never expose port 8090 publicly without TLS and access controls.

The runner needs access to the Docker daemon; compromise of this service can compromise its dedicated host. Do not run it on the same host as the production API or any sensitive workloads. User containers have no network, no host mounts, read-only rootfs, a 32 MB workspace tmpfs, 256 MB memory, 0.5 CPU, 64 PIDs and a 45-second maximum timeout. Only Python is enabled. The API refuses execution when the runner URL or secret is missing.
