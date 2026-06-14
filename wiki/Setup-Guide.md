# Setup Guide

This guide walks through everything needed to run the Zero Trust Banking Demo from scratch.

---

## Prerequisites

| Tool | Minimum Version | Check |
|------|----------------|-------|
| Java JDK | 17 | `java --version` |
| Apache Maven | 3.8 | `mvn --version` |
| Docker | 20.10 | `docker --version` |
| Docker Compose | 2.x (`compose` plugin) | `docker compose version` |
| Ziti CLI | latest | `ziti --version` |

### Installing the Ziti CLI

```bash
# Linux / macOS — download the latest release binary
curl -sSLo ziti.tar.gz \
  "$(curl -s https://api.github.com/repos/openziti/ziti/releases/latest \
   | grep browser_download_url \
   | grep "$(uname -s | tr '[:upper:]' '[:lower:]')" \
   | grep amd64 \
   | cut -d'"' -f4 \
   | head -1)"

tar -xzf ziti.tar.gz
sudo mv ziti /usr/local/bin/

ziti --version   # verify
```

For other platforms see the [official download page](https://openziti.io/docs/downloads).

---

## Step 1 — Clone and Build

```bash
git clone https://github.com/prasenjeet/zero-trust-example.git
cd zero-trust-example

mvn clean package -q
# Produces: target/zero-trust-demo.jar  (fat JAR, ~50 MB)
```

---

## Step 2 — Start the Local Ziti Network

The `docker-compose.yml` starts an all-in-one Ziti **controller + edge router** using the official `openziti/quickstart` image.

```bash
docker compose up -d
```

Wait for the controller to initialise (~30 seconds):

```bash
# Poll until healthy
docker compose ps
# ziti-quickstart   ...   Up (healthy)

# Or watch the logs
docker compose logs -f ziti-quickstart
# Look for: "controller is ready"
```

**Exposed ports (localhost only):**

| Port | Purpose |
|------|---------|
| `1280` | Controller management API (admin + client) |
| `8440` | Edge router — where Ziti identities connect |

---

## Step 3 — Provision the Network

Run the setup script **once** after the container is healthy:

```bash
bash scripts/setup-ziti-network.sh
```

The script performs these steps automatically:

### 3a. Login to the Controller

```bash
ziti edge login https://localhost:1280 \
    --username admin --password admin --yes
```

### 3b. Create Identities

| Identity | Role attribute | Purpose |
|----------|---------------|---------|
| `banking-server` | `#banking-servers` | Hosts the service |
| `banking-client` | `#banking-clients` | Connects to the service |

### 3c. Create the Service

```bash
ziti edge create service "secure-banking-api" \
    --role-attributes "banking-service"
```

The service is a logical name — it has **no IP address or port**.

### 3d. Create Service Policies (Least Privilege)

```bash
# Only #banking-servers may host (bind) this service
ziti edge create service-policy "banking-server-bind" Bind \
    --service-roles "@secure-banking-api" \
    --identity-roles "#banking-servers"

# Only #banking-clients may connect to (dial) this service
ziti edge create service-policy "banking-client-dial" Dial \
    --service-roles "@secure-banking-api" \
    --identity-roles "#banking-clients"
```

These two rules are the entire access control model.  
Any identity lacking the matching role attribute is **denied before a connection is established**.

### 3e. Edge-Router Policies

```bash
ziti edge create edge-router-policy "banking-router-policy" \
    --edge-router-roles "#all" \
    --identity-roles "#banking-servers,#banking-clients"

ziti edge create service-edge-router-policy "banking-service-router-policy" \
    --edge-router-roles "#all" \
    --service-roles "@secure-banking-api"
```

### 3f. Enroll Identities

The enrollment step generates a unique key pair on the local machine and returns an `identity.json` credential bundle:

```bash
ziti edge enroll \
    --jwt identities/server-enrollment.jwt \
    --out identities/server-identity.json

ziti edge enroll \
    --jwt identities/client-enrollment.jwt \
    --out identities/client-identity.json
```

> **Security note:** The private key is generated locally and never transmitted to the controller.  
> The `identity.json` file contains the private key — treat it like an SSH private key.

After the script finishes:

```
identities/
  server-enrollment.jwt     # one-time JWT (already consumed, safe to delete)
  server-identity.json      # server credential bundle  ← keep secret
  client-enrollment.jwt     # one-time JWT
  client-identity.json      # client credential bundle  ← keep secret
```

---

## Verifying the Setup

### Check identities

```bash
ziti edge list identities
# banking-server   Active
# banking-client   Active
```

### Check the service

```bash
ziti edge list services
# secure-banking-api   ...
```

### Check policies

```bash
ziti edge list service-policies
# banking-server-bind   Bind   @secure-banking-api   #banking-servers
# banking-client-dial   Dial   @secure-banking-api   #banking-clients
```

---

## Teardown

```bash
docker compose down -v    # removes containers and the ziti-data volume
rm -rf identities/        # delete credential files
```

Re-running `docker compose up -d` and `scripts/setup-ziti-network.sh` starts fresh.

---

## Next Steps

→ [Running the Demo](Running-the-Demo.md)
