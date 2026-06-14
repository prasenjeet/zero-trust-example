# Running the Demo

This page walks through the full client-server demo after you have completed the [Setup Guide](Setup-Guide.md).

---

## Prerequisites

- `target/zero-trust-demo.jar` built (`mvn clean package -q`)
- `docker compose up -d` running and healthy
- `bash scripts/setup-ziti-network.sh` completed (identity files exist)

---

## Step 1 — Start the Banking Server

Open **Terminal 1** and run:

```bash
java -jar target/zero-trust-demo.jar server \
     --identity identities/server-identity.json
```

### Expected output

```
12:00:01.123 [main] INFO  SecureBankingServer - === Secure Banking Server — Zero Trust Demo ===
12:00:01.124 [main] INFO  SecureBankingServer - Loading Ziti identity from: .../server-identity.json
12:00:02.891 [main] INFO  SecureBankingServer - Waiting for Ziti controller connection…
12:00:03.455 [main] INFO  SecureBankingServer - Connected to Ziti controller. Identity: banking-server
12:00:03.612 [main] INFO  SecureBankingServer - *** Banking service is LIVE on Ziti service 'secure-banking-api' ***
12:00:03.612 [main] INFO  SecureBankingServer - *** No open TCP port — dark to the internet                      ***
12:00:03.613 [main] INFO  SecureBankingServer - Waiting for authenticated client connections…
```

The server is now bound to the Ziti overlay.  
There is **no TCP port open** — you can verify this:

```bash
ss -tlnp | grep java    # nothing
nmap -p 1-65535 localhost | grep open   # nothing
```

---

## Step 2 — Run the Client Demo

Open **Terminal 2** and run:

```bash
java -jar target/zero-trust-demo.jar client \
     --identity identities/client-identity.json
```

### Expected output

```
12:00:10.001 [main] INFO  ZeroTrustApp - ╔══════════════════════════════════════════════════════════╗
12:00:10.001 [main] INFO  ZeroTrustApp - ║         Zero Trust Banking Demo — Client Session         ║
12:00:10.001 [main] INFO  ZeroTrustApp - ╚══════════════════════════════════════════════════════════╝

12:00:10.002 [main] INFO  ZeroTrustApp - Key Zero Trust guarantees in this session:
12:00:10.002 [main] INFO  ZeroTrustApp -   • Client identity verified by Ziti controller before any data flows
12:00:10.002 [main] INFO  ZeroTrustApp -   • Server has NO open TCP port — dark to the internet
12:00:10.002 [main] INFO  ZeroTrustApp -   • All traffic end-to-end encrypted with mutual TLS
12:00:10.002 [main] INFO  ZeroTrustApp -   • Service only reachable by identities allowed in ServicePolicy

12:00:10.980 [main] INFO  SecureBankingClient - Connected to Ziti controller. Identity: banking-client
12:00:11.234 [main] INFO  SecureBankingClient - *** Connected to 'secure-banking-api' via Ziti overlay ***
12:00:11.235 [main] INFO  SecureBankingClient - *** Connection is identity-verified and end-to-end encrypted ***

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
  [SEED-ACC-002] CREDIT $3750.50 from/to INITIAL_DEPOSIT @ 2024-01-01T00:00:00Z
  [TXN-1A2B3C4D] CREDIT $500.00  from/to ACC-001 @ 2024-06-14T12:00:11Z

╔══════════════════════════════════════════════════════════╗
║  Demo complete — all operations executed over Ziti with  ║
║  zero-trust identity verification and mTLS encryption.   ║
╚══════════════════════════════════════════════════════════╝
```

### What happened on the server side (Terminal 1)

```
12:00:11.230 [bank-worker] INFO  SecureBankingServer - Authenticated client connected — dispatching to worker thread
12:00:11.237 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=PING account=null
12:00:11.289 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=BALANCE account=ACC-001
12:00:11.301 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=BALANCE account=ACC-002
12:00:11.345 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=TRANSFER account=ACC-001
12:00:11.378 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=BALANCE account=ACC-001
12:00:11.389 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=BALANCE account=ACC-002
12:00:11.401 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Request: type=HISTORY account=ACC-002
12:00:11.423 [bank-worker] INFO  SecureBankingServer - [ziti-ch-1] Client disconnected
```

---

## Running Multiple Clients Concurrently

The server uses a cached thread pool and accepts any number of simultaneous connections.  
Open additional terminals and run the client command again — each gets its own session.

---

## Adjusting Log Verbosity

To see the Ziti SDK's internal activity (useful for debugging):

```bash
# Edit src/main/resources/logback.xml
# Change org.openziti logger level from WARN to DEBUG
# Then rebuild: mvn clean package -q
```

Or pass a system property at runtime:

```bash
java -Dlogging.level.org.openziti=DEBUG \
     -jar target/zero-trust-demo.jar client --identity identities/client-identity.json
```

---

## Stopping the Server

Press **Ctrl-C** in Terminal 1.  
The shutdown hook calls `server.stop()`, which destroys the Ziti context and cleans up.

---

## Next Steps

- [Security Verification](Security-Verification.md) — prove the zero-trust properties with concrete tests
- [OpenZiti Integration](OpenZiti-Integration.md) — understand how the SDK is wired up
