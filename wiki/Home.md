# Zero Trust Java Demo — powered by OpenZiti

Welcome to the wiki for the **Zero Trust Java Demo** project.

This project demonstrates the [Zero Trust security model](https://csrc.nist.gov/publications/detail/sp/800/207/final) (NIST SP 800-207) using the [OpenZiti](https://openziti.io) JVM SDK.  
The scenario is a **Secure Banking API** that is completely invisible to the public internet and only reachable by Ziti-identity-verified clients.

---

## Wiki Pages

| Page | Description |
|------|-------------|
| [Zero Trust Concepts](Zero-Trust-Concepts.md) | The five pillars of Zero Trust and how OpenZiti enforces them |
| [Architecture](Architecture.md) | System design, data flow, and component roles |
| [Setup Guide](Setup-Guide.md) | Prerequisites, Docker-based Ziti network, identity provisioning |
| [Running the Demo](Running-the-Demo.md) | Step-by-step walkthrough of server and client modes |
| [OpenZiti Integration](OpenZiti-Integration.md) | SDK classes, identity enrollment, and policy evaluation |
| [Security Verification](Security-Verification.md) | How to prove Zero Trust properties: dark server, policy rejection, revocation |

---

## At a Glance

```
┌─────────────────────────────────────────────────────────────────────┐
│  OpenZiti Overlay Network                                           │
│                                                                     │
│  Banking Client ──mTLS──► Ziti Controller ──► Ziti Edge Router     │
│  (client.json)             • Verify identity    • Route session     │
│                            • Evaluate policy                        │
│                                                       │             │
│                                                       ▼             │
│                                            Banking Server           │
│                                            (NO open TCP port)       │
└─────────────────────────────────────────────────────────────────────┘
```

**Key Zero Trust guarantees:**
- The server has **no open TCP port** — invisible to port scanners and internet crawlers
- Every connection requires a valid **Ziti identity** (X.509 certificate)
- Access is governed by **ServicePolicy** rules enforcing least privilege
- All traffic is **end-to-end encrypted** with mutual TLS — even inside the data centre

---

## Quick Start

```bash
# 1. Build
mvn clean package -q

# 2. Start local Ziti network
docker compose up -d

# 3. Provision identities, service, and policies
bash scripts/setup-ziti-network.sh

# 4. Run the server (Terminal 1)
java -jar target/zero-trust-demo.jar server --identity identities/server-identity.json

# 5. Run the client demo (Terminal 2)
java -jar target/zero-trust-demo.jar client --identity identities/client-identity.json
```

See the [Setup Guide](Setup-Guide.md) for full prerequisites and details.

---

## Repository

Source code: [prasenjeet/zero-trust-example](https://github.com/prasenjeet/zero-trust-example)
