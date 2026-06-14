# Security Verification

This page provides concrete, runnable tests to prove that the Zero Trust properties are enforced — not just claimed.

> **Prerequisite:** complete the [Setup Guide](Setup-Guide.md) and have the server running ([Running the Demo](Running-the-Demo.md)).

---

## Test 1 — Dark Server: No Open TCP Port

While the banking server is running, scan it:

```bash
# Confirm the Java process is alive
pgrep -a java

# Scan all TCP ports on localhost
nmap -p 1-65535 localhost
```

**Expected result:**

```
Starting Nmap ...
Nmap scan report for localhost (127.0.0.1)
Host is up (0.000070s latency).
Not shown: 65533 closed tcp ports (conn-refused)
PORT     STATE SERVICE
1280/tcp open  unknown   ← Ziti controller (expected)
8440/tcp open  unknown   ← Ziti edge router (expected)

Nmap done: 1 IP address (1 host up) scanned in 2.34 seconds
```

Ports `1280` and `8440` belong to the Ziti controller and router in Docker.  
**The banking service itself has no visible port.**  A real-world deployment would place the Ziti network components behind a corporate firewall, making even those ports invisible externally.

---

## Test 2 — Unauthorised Identity: Policy Rejection

Create a fresh identity with **no role attributes** and try to connect:

```bash
# Create an identity without #banking-clients role
ziti edge create identity "attacker" \
    --jwt-output-file /tmp/attacker.jwt

ziti edge enroll \
    --jwt /tmp/attacker.jwt \
    --out /tmp/attacker.json

# Attempt to dial the banking service
java -jar target/zero-trust-demo.jar client \
     --identity /tmp/attacker.json
```

**Expected result:**

```
Loading Ziti identity from: /tmp/attacker.json
Waiting for Ziti controller connection…
Connected to Ziti controller. Identity: attacker
...
Exception: policy check failed — identity 'attacker' is not authorised for service 'secure-banking-api'
```

The connection is rejected at the **controller**, before any data reaches the banking server.  
The server logs show **no new connection** — the attacker is invisible to the application.

---

## Test 3 — Identity Revocation (Continuous Verification)

Revoke the client identity while the server is running and confirm the next dial fails:

```bash
# Terminal 1: server is running

# Terminal 2: revoke the client identity at the controller
ziti edge delete identity banking-client

# Attempt a new client session — will fail
java -jar target/zero-trust-demo.jar client \
     --identity identities/client-identity.json
```

**Expected result:**

```
Connected to Ziti controller. Identity: banking-client
...
Exception: identity 'banking-client' not found or revoked
```

The revocation takes effect **immediately** on the next dial.  
There is no grace period, no session reuse — every dial is independently verified.

Re-create the identity and re-enroll to restore access:

```bash
ziti edge create identity "banking-client" \
    --role-attributes "banking-clients" \
    --jwt-output-file identities/client-enrollment.jwt

ziti edge enroll \
    --jwt identities/client-enrollment.jwt \
    --out identities/client-identity.json
```

---

## Test 4 — Policy Change: Remove Dial Access

Demonstrate that policy changes take effect without restarting any application:

```bash
# Remove the Dial policy for banking clients
ziti edge delete service-policy "banking-client-dial"

# Immediately try to connect — fails even though the identity still exists
java -jar target/zero-trust-demo.jar client \
     --identity identities/client-identity.json
```

**Expected:**

```
Exception: no service policy permits identity 'banking-client' to dial 'secure-banking-api'
```

Restore access:

```bash
ziti edge create service-policy "banking-client-dial" Dial \
    --service-roles "@secure-banking-api" \
    --identity-roles "#banking-clients"
```

---

## Test 5 — No Raw TCP Access to the Service

Even with knowledge of the edge router address, raw TCP connections cannot bypass the identity check:

```bash
# Find the edge router address
ROUTER_ADDR="localhost:8440"

# Try a raw connection (telnet / nc)
nc $ROUTER_ADDR
# or
openssl s_client -connect $ROUTER_ADDR
```

**Expected result:**  
The edge router speaks a Ziti-specific protocol and requires a valid mTLS handshake with an enrolled certificate.  
A raw TCP connection receives a TLS error or is immediately closed.  The banking service is never reachable via raw sockets, regardless of what is sent.

---

## Test 6 — Man-in-the-Middle: Traffic Interception

Attempt to intercept traffic using a local proxy (e.g., mitmproxy):

```bash
# Set up a TCP proxy on port 9000 → edge router 8440
socat TCP-LISTEN:9000,fork TCP:localhost:8440 &

# Try running the client through the proxy by pointing it at the proxy port
# (This would require modifying the Ziti controller URL in the identity file)
```

**Expected result:**  
The Ziti SDK performs **mutual TLS certificate pinning** against the Ziti CA embedded in the identity file.  
A MITM proxy presents the wrong certificate and the mTLS handshake fails — no data is transmitted.

---

## Summary Table

| Test | Property Verified | Result |
|------|------------------|--------|
| Port scan | Dark server — no open port | ✅ No application port visible |
| Unknown identity | Verify explicitly | ✅ Rejected before first byte |
| Revoked identity | Continuous verification | ✅ Next dial refused immediately |
| Policy removal | Least privilege | ✅ Access denied without restart |
| Raw TCP | Protocol enforcement | ✅ mTLS required, plain TCP fails |
| MITM proxy | End-to-end encryption | ✅ Certificate pinning blocks interception |

---

## Related Pages

- [Zero Trust Concepts](Zero-Trust-Concepts.md) — the principles behind these tests
- [Running the Demo](Running-the-Demo.md) — normal client-server walkthrough
- [Architecture](Architecture.md) — where each control point lives in the system
