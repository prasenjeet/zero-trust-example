# Zero Trust Java Demo — powered by OpenZiti

A self-contained Java project that demonstrates the **Zero Trust security model**
using the [OpenZiti](https://openziti.io) JVM SDK.

The scenario is a **Secure Banking API** that is completely invisible to the
public internet.  A client can only reach it if it holds a valid, policy-approved
Ziti identity — verified cryptographically before a single byte of application
data is exchanged.

---

## Zero Trust Principles Demonstrated

| Principle | How OpenZiti Enforces It |
|-----------|--------------------------|
| **Verify Explicitly** | Every identity is backed by an X.509 certificate issued by the Ziti PKI.  Unknown identities are rejected before the TCP handshake completes. |
| **Least Privilege** | `ServicePolicy` rules bind *Dial* access to `#banking-clients` and *Bind* access to `#banking-servers`.  No other identity can reach the service. |
| **Assume Breach** | Mutual TLS (mTLS) encrypts all traffic end-to-end, even between internal routers.  A compromised router cannot read or forge traffic. |
| **Dark Server** | The banking server has **no open TCP port**.  Internet and LAN scanners find nothing to attack. |
| **Continuous Verification** | Each dial re-evaluates the requester's policy.  Revoking an identity takes effect on the next connection attempt. |

---

## Architecture

```
┌──────────────────────────────────────────────────────────────────────────┐
│  OpenZiti Overlay Network                                                │
│                                                                          │
│  ┌──────────────────┐   mTLS   ┌────────────────────────────────────┐  │
│  │  Banking Client  │ ───────► │  Ziti Controller                   │  │
│  │  (client.json)   │          │  • Authenticates identity           │  │
│  └────────┬─────────┘          │  • Evaluates ServicePolicy         │  │
│           │ encrypted          │  • Issues session token             │  │
│           │ session            └──────────────┬─────────────────────┘  │
│           ▼                                   │ route via               │
│  ┌──────────────────┐   mTLS   ┌─────────────▼─────────────────────┐  │
│  │  Ziti Edge       │ ───────► │  Ziti Edge Router (server-side)    │  │
│  │  Router          │          └──────────────┬─────────────────────┘  │
│  └──────────────────┘                         │ forwarded               │
│                                               ▼                         │
│                              ┌────────────────────────────────────┐     │
│                              │  Banking Server (server.json)       │     │
│                              │  • No TCP port open                 │     │
│                              │  • Bound to Ziti service only       │     │
│                              └────────────────────────────────────┘     │
└──────────────────────────────────────────────────────────────────────────┘
```

---

## Project Structure

```
zero-trust-example/
├── pom.xml                              Maven build (Java 17, fat JAR)
├── docker-compose.yml                   Local Ziti network (controller + router)
├── scripts/
│   └── setup-ziti-network.sh           Creates identities, service, and policies
└── src/main/java/com/example/zerotrust/
    ├── ZeroTrustApp.java                Entry point (server | client mode)
    ├── server/
    │   ├── SecureBankingServer.java     Ziti-hosted banking API (no open port)
    │   └── AccountLedger.java           In-memory account store
    ├── client/
    │   └── SecureBankingClient.java     Ziti-authenticated banking client
    ├── model/
    │   ├── RequestType.java             Operation enum
    │   ├── BankRequest.java             Request POJO
    │   ├── BankResponse.java            Response POJO
    │   └── Transaction.java             Ledger entry POJO
    ├── protocol/
    │   └── MessageCodec.java            Newline-delimited JSON codec
    └── security/
        └── ZeroTrustPrinciples.java     Architecture documentation
```

---

## Prerequisites

| Tool | Version | Notes |
|------|---------|-------|
| Java JDK | 17+ | `java --version` |
| Maven | 3.8+ | `mvn --version` |
| Docker + Compose | any recent | For the local Ziti network |
| Ziti CLI | latest | [Download](https://openziti.io/docs/downloads) |

---

## Quick Start

### Step 1 — Build the fat JAR

```bash
mvn clean package -q
# Produces: target/zero-trust-demo.jar
```

### Step 2 — Start the local Ziti network

```bash
docker compose up -d
# Wait ~30 seconds for the controller to become healthy
docker compose ps   # STATUS should show "(healthy)"
```

### Step 3 — Provision identities and policies

```bash
bash scripts/setup-ziti-network.sh
# Creates:
#   identities/server-identity.json
#   identities/client-identity.json
```

This one-time script:
- Creates two Ziti identities with distinct role attributes
- Creates the `secure-banking-api` service
- Creates Bind (server) and Dial (client) `ServicePolicy` rules
- Enrolls both identities, producing their JSON credential files

### Step 4 — Start the server (Terminal 1)

```bash
java -jar target/zero-trust-demo.jar server \
     --identity identities/server-identity.json
```

Expected output:
```
Waiting for Ziti controller connection…
Connected to Ziti controller. Identity: banking-server
*** Banking service is LIVE on Ziti service 'secure-banking-api' ***
*** No open TCP port — dark to the internet                       ***
Waiting for authenticated client connections…
```

### Step 5 — Run the client (Terminal 2)

```bash
java -jar target/zero-trust-demo.jar client \
     --identity identities/client-identity.json
```

Expected output:
```
═══ Zero Trust Banking Demo — Client Session ═══

Key Zero Trust guarantees in this session:
  • Client identity verified by Ziti controller before any data flows
  • Server has NO open TCP port — dark to the internet
  • All traffic end-to-end encrypted with mutual TLS
  • Service only reachable by identities allowed in ServicePolicy

─── Step 1: Ping ───────────────────────────────────────────
Server response: PONG — server is alive

─── Step 2: Query account balances ─────────────────────────
ACC-001 balance: $12500.00
ACC-002 balance: $3750.50

─── Step 3: Transfer $500.00 from ACC-001 → ACC-002 ────────
Transfer reference: TXN-1A2B3C4D5E6F

─── Step 4: Verify updated balances ────────────────────────
ACC-001 balance: $12000.00 (was $12500.00) ─ debited $500
ACC-002 balance: $4250.50  (was $3750.50)  ─ credited $500

─── Step 5: Transaction history for ACC-002 ────────────────
  [SEED-ACC-002] CREDIT $3750.50 from/to INITIAL_DEPOSIT @ …
  [TXN-1A2B3C4D] CREDIT $500.00  from/to ACC-001 @ …
```

---

## Verifying Zero Trust Properties

### 1. Server has no open port

While the server is running, scan it with nmap:

```bash
# Replace with the server's actual IP/hostname
nmap -p 1-65535 localhost
# Result: All 65535 scanned ports are closed/filtered
```

The banking service is invisible because it only exists on the Ziti overlay.

### 2. Unauthorised identity is rejected

Try connecting with an identity that lacks the `#banking-clients` role:

```bash
# Create an identity with no role attributes
ziti edge create identity "attacker" \
    --jwt-output-file /tmp/attacker.jwt
ziti edge enroll --jwt /tmp/attacker.jwt --out /tmp/attacker.json

# Attempt to connect — will be rejected at policy check
java -jar target/zero-trust-demo.jar client --identity /tmp/attacker.json
# Error: policy check failed — identity not authorized for service
```

### 3. Revoke access instantly

```bash
# While the client is running, delete its identity
ziti edge delete identity banking-client

# The next connection attempt from client-identity.json will fail
```

---

## How OpenZiti Implements Zero Trust

### Identity Enrollment

Each participant runs `ziti edge enroll` with a one-time JWT.  This:
1. Generates a unique private key (never leaves the device)
2. Issues an X.509 certificate signed by the Ziti CA
3. Writes the `identity.json` credential bundle

The private key is generated locally and is never transmitted to the controller —
satisfying the "never trust the network" principle even during enrollment.

### Policy Evaluation

```
Client dials "secure-banking-api"
         │
         ▼
Ziti Controller checks:
  1. Is this identity enrolled and not revoked?        (identity check)
  2. Does a Dial ServicePolicy grant this identity     (policy check)
     access to "secure-banking-api"?
  3. Is there a viable edge-router path?               (topology check)
         │
    pass │ fail → connection refused, zero bytes to client
         ▼
Session token issued → SDK establishes mTLS tunnel
```

### Key SDK Classes

| Class | Purpose |
|-------|---------|
| `org.openziti.Ziti` | Factory — `Ziti.newContext(file, password)` |
| `org.openziti.ZitiContext` | Manages identity lifecycle and channel creation |
| `org.openziti.net.ZitiAddress.Dial` | Client-side address (service name) |
| `org.openziti.net.ZitiAddress.Bind` | Server-side address (service name) |
| `java.nio.channels.AsynchronousSocketChannel` | Standard Java NIO — Ziti is transparent |

---

## Teardown

```bash
docker compose down -v   # removes containers and the ziti-data volume
rm -rf identities/       # remove credential files
```

---

## Further Reading

- [OpenZiti Docs](https://openziti.io/docs)
- [OpenZiti JVM SDK (GitHub)](https://github.com/openziti/ziti-sdk-jvm)
- [NIST Zero Trust Architecture (SP 800-207)](https://csrc.nist.gov/publications/detail/sp/800/207/final)
- [OpenZiti Quickstart](https://openziti.io/docs/learn/quickstarts/network/local-with-docker)
