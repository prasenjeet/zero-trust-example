# Architecture

This page describes the system design of the Zero Trust Banking Demo: how the components are structured, how data flows, and what role each piece plays in enforcing the zero-trust model.

---

## Component Overview

```
┌──────────────────────────────────────────────────────────────────────────┐
│  OpenZiti Overlay Network                                                │
│                                                                          │
│  ┌────────────────────┐                  ┌───────────────────────────┐  │
│  │  Banking Client    │   mTLS session   │  Ziti Controller          │  │
│  │                    │ ───────────────► │  • Identity registry      │  │
│  │  SecureBankingClient│                 │  • ServicePolicy engine   │  │
│  │  client-identity   │ ◄─── token ───── │  • PKI / cert authority   │  │
│  └────────┬───────────┘                  └───────────────────────────┘  │
│           │ encrypted                                                    │
│           │ Ziti session                                                 │
│           ▼                                                              │
│  ┌────────────────────┐   fabric route   ┌───────────────────────────┐  │
│  │  Ziti Edge Router  │ ───────────────► │  Ziti Edge Router         │  │
│  │  (client-side)     │                  │  (server-side)            │  │
│  └────────────────────┘                  └──────────────┬────────────┘  │
│                                                         │ forwarded      │
│                                                         │ connection     │
│                                                         ▼               │
│                                          ┌───────────────────────────┐  │
│                                          │  Banking Server           │  │
│                                          │  SecureBankingServer      │  │
│                                          │  server-identity          │  │
│                                          │  (NO open TCP port)       │  │
│                                          └───────────────────────────┘  │
└──────────────────────────────────────────────────────────────────────────┘
```

---

## Components

### Ziti Controller

The authoritative trust engine of the overlay network.

- Maintains the **identity registry** (enrolled X.509 certificates)
- Evaluates **ServicePolicy** rules on every dial and bind attempt
- Issues **session tokens** to authorised identities
- Operates the **PKI** — signs identity certificates at enrollment
- In the demo, runs inside the `ziti-quickstart` Docker container

### Ziti Edge Routers

Relay nodes that form the fabric of the overlay network.

- Authenticate to the controller before forwarding any traffic
- Decrypt and re-encrypt at each hop using the session keys
- Do **not** have access to the plaintext payload (end-to-end encryption is between identity endpoints)
- In the demo, the quickstart container bundles a single edge router for simplicity

### Banking Server (`SecureBankingServer`)

The protected resource — a simple in-memory banking API.

- Loads a **server Ziti identity** from `identities/server-identity.json`
- Binds to the Ziti service `secure-banking-api` using `AsynchronousServerSocketChannel`
- **Has no open TCP port** — the process never calls `bind()` on a real socket address
- Accepts connections from the Ziti fabric; the SDK handles mTLS before `accept()` returns
- Processes JSON-over-newline requests and returns JSON responses
- Backed by `AccountLedger` (thread-safe, in-memory)

### Banking Client (`SecureBankingClient`)

The identity-verified consumer of the banking API.

- Loads a **client Ziti identity** from `identities/client-identity.json`
- Dials the service by *name* (`secure-banking-api`) — no IP address or port required
- The Ziti SDK resolves the name to a session-routed channel after policy evaluation
- Sends `BankRequest` objects; receives `BankResponse` objects
- Implements `AutoCloseable` so sessions are cleaned up on exit

---

## Data Flow: Client Request

```
1.  Client calls ctx.openChannel()
         ↓
2.  SDK presents client X.509 cert to the Ziti Controller
         ↓
3.  Controller checks:
      a. Is identity enrolled and not revoked?
      b. Does a Dial ServicePolicy permit this identity for "secure-banking-api"?
      c. Is there a viable edge-router path to a server binding this service?
         ↓
4.  On success: controller issues a session token and returns router addresses
         ↓
5.  SDK establishes an mTLS tunnel through the edge routers to the server
         ↓
6.  Server's accept() returns an AsynchronousSocketChannel (identity already verified)
         ↓
7.  Client writes: {"type":"BALANCE","accountId":"ACC-001","requestId":"req-1a2b"}\n
         ↓  (encrypted in Ziti session)
8.  Server reads the line, processes it, writes response
         ↓
9.  Client reads: {"success":true,"accountId":"ACC-001","balance":12500.0,...}\n
```

---

## Protocol

The application uses a simple **newline-delimited JSON** protocol over the Ziti channel:

- One JSON object per line (terminated by `\n`)
- No framing headers — the Ziti SDK guarantees ordered, reliable delivery
- Encoded as UTF-8

**Request schema:**
```json
{
  "type":            "BALANCE | HISTORY | TRANSFER | PING",
  "requestId":       "req-<hex>",
  "accountId":       "ACC-001",
  "targetAccountId": "ACC-002",
  "amount":          500.00
}
```

**Response schema:**
```json
{
  "success":           true,
  "requestId":         "req-<hex>",
  "message":           "Balance retrieved",
  "accountId":         "ACC-001",
  "balance":           12000.00,
  "transactions":      [...],
  "transferReference": "TXN-1A2B3C4D"
}
```

---

## Source Code Map

```
src/main/java/com/example/zerotrust/
├── ZeroTrustApp.java              Entry point — parses args, starts server or client
├── server/
│   ├── SecureBankingServer.java   Ziti bind, accept loop, per-connection handler
│   └── AccountLedger.java         Thread-safe in-memory bank ledger
├── client/
│   └── SecureBankingClient.java   Ziti dial, send/receive helpers, demo scenario
├── model/
│   ├── RequestType.java            Enum: BALANCE, HISTORY, TRANSFER, PING
│   ├── BankRequest.java            Request POJO with static factory methods
│   ├── BankResponse.java           Response POJO with fluent builder methods
│   └── Transaction.java            Ledger entry POJO
├── protocol/
│   └── MessageCodec.java           Gson encode/decode + NIO channel I/O helpers
└── security/
    └── ZeroTrustPrinciples.java    Architecture documentation (Javadoc only)
```

---

## Infrastructure

```
docker-compose.yml               Ziti quickstart: controller + edge router
scripts/setup-ziti-network.sh    Provisions identities, service, and policies
identities/                      Generated at setup time (gitignored)
  server-identity.json           Server's credential bundle
  client-identity.json           Client's credential bundle
```

See [Setup Guide](Setup-Guide.md) for how to stand up the infrastructure.
