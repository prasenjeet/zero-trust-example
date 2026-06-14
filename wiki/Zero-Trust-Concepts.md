# Zero Trust Concepts

Zero Trust is a security model built on the principle **"never trust, always verify"**.  
Unlike traditional perimeter-based security (where anything inside the network is trusted), Zero Trust treats every request — regardless of source — as potentially hostile.

This page maps each of the five pillars from [NIST SP 800-207](https://csrc.nist.gov/publications/detail/sp/800/207/final) to a concrete OpenZiti mechanism used in this demo.

---

## The Five Pillars

### 1. Verify Explicitly

> Authenticate and authorise every request using all available data points: identity, location, device health, service, workload, and data classification.

**In this demo:**  
The Ziti controller verifies the caller's X.509 certificate — issued by the Ziti PKI at enrollment time — before the TCP handshake ever completes.  
An unknown or expired identity receives a connection refusal; zero bytes of application data are exchanged.

```
Client                    Ziti Controller
  │                              │
  │──── mTLS ClientHello ───────►│
  │                              │  checks cert against Ziti CA
  │                              │  checks identity is not revoked
  │◄─── Session token ───────────│  (only if identity is valid)
  │                              │
  │  [connection proceeds]       │
```

---

### 2. Use Least Privilege Access

> Limit user access with just-in-time and just-enough-access, risk-based adaptive policies, and data protection.

**In this demo:**  
Two separate `ServicePolicy` rules are configured:

| Policy name | Type | Identity role | Service |
|-------------|------|---------------|---------|
| `banking-server-bind` | Bind | `#banking-servers` | `secure-banking-api` |
| `banking-client-dial` | Dial | `#banking-clients` | `secure-banking-api` |

The **server identity** can only _bind_ (host) the service; it cannot dial other services.  
The **client identity** can only _dial_ (connect to) the service; it cannot host services.  
Any identity lacking these role attributes receives an authorisation failure — not even a timeout.

---

### 3. Assume Breach

> Minimise blast radius; segment access; verify end-to-end encryption; use analytics to drive threat detection and improve defences.

**In this demo:**  
All Ziti traffic uses **mutual TLS (mTLS)**:
- The client presents its certificate to the server (not just the reverse)
- Traffic is encrypted at the overlay layer, *independent* of any application-level encryption
- A compromised edge router cannot decrypt or tamper with the payload
- Even traffic traversing "internal" networks — within the same data centre — is encrypted

---

### 4. Micro-Segmentation (Dark Services)

> Divide security perimeters into small zones to maintain separate access for separate parts of the network.

**In this demo:**  
The banking server listens **only on the Ziti overlay** — it never calls `bind()` on a real TCP socket.  
A full port scan of the server host returns nothing:

```bash
nmap -p 1-65535 <server-host>
# Host is up, but all 65535 scanned ports are closed/filtered
```

The service name `secure-banking-api` exists only within the Ziti fabric.  
Without a valid enrolled identity, a would-be attacker cannot even discover that a service exists.

---

### 5. Continuous Verification

> Do not assume that a connection that was valid yesterday is valid today.

**In this demo:**  
Policy evaluation happens at every new dial:

```bash
# Revoke the client identity while the client is idle
ziti edge delete identity banking-client

# The next connection attempt from client-identity.json fails immediately
java -jar target/zero-trust-demo.jar client --identity identities/client-identity.json
# Error: identity not authorised — policy check failed
```

Administrators can also push policy changes from the controller without restarting any application process.  Existing sessions can be terminated server-side by revoking a session token.

---

## Comparison: Traditional vs Zero Trust

| Dimension | Traditional Perimeter | Zero Trust with OpenZiti |
|-----------|----------------------|--------------------------|
| Trust boundary | The firewall | No implicit trust anywhere |
| Authentication | Username/password at login | Cryptographic identity per connection |
| Authorisation | IP allow-list / VLAN | Policy evaluated per dial |
| Encryption | TLS at the edge (optional inside) | mTLS end-to-end, always |
| Server visibility | Open port, discoverable | No port, invisible to scanners |
| Revocation | Next login or session expiry | Immediate, per-connection |

---

## Further Reading

- [NIST SP 800-207 — Zero Trust Architecture](https://csrc.nist.gov/publications/detail/sp/800/207/final)
- [OpenZiti Zero Trust Overview](https://openziti.io/docs/learn/introduction/ziti-overview)
- [Architecture](Architecture.md) — how the components fit together in this demo
