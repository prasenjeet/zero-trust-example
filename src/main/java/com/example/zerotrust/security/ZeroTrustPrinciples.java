package com.example.zerotrust.security;

/**
 * Documents the Zero-Trust principles this demo enforces and maps each
 * principle to a concrete OpenZiti mechanism.
 *
 * <h2>The Five Pillars of Zero Trust (NIST SP 800-207)</h2>
 *
 * <ol>
 *   <li><b>Verify Explicitly</b>
 *       <p>Every connection is authenticated using a cryptographic Ziti identity
 *       (X.509 certificate issued by the Ziti PKI).  No identity → no connection.
 *       The TCP handshake never even completes for unknown callers.</p>
 *
 *   <li><b>Use Least Privilege Access</b>
 *       <p>Service-Policies define exactly which identity attributes (roles) may
 *       bind or dial a given service.  The banking server can only be reached by
 *       identities tagged with the {@code #banking-clients} role attribute, and
 *       only for the {@code secure-banking-api} service.</p>
 *
 *   <li><b>Assume Breach</b>
 *       <p>All Ziti traffic is encrypted end-to-end with mutual TLS — even inside
 *       the data-centre.  A compromised router cannot decrypt or tamper with the
 *       payload.</p>
 *
 *   <li><b>Micro-segmentation (Dark Services)</b>
 *       <p>The banking server listens on the Ziti overlay network only — it has no
 *       open TCP port.  An attacker scanning the internet (or the internal LAN)
 *       sees nothing to attack.</p>
 *
 *   <li><b>Continuous Verification</b>
 *       <p>Each new dial (connection) re-evaluates the requester's policy.  If the
 *       administrator revokes the client identity or changes the policy, the very
 *       next connection attempt is denied — even mid-session the controller can
 *       push an updated policy that kills existing sessions.</p>
 * </ol>
 *
 * <h2>How OpenZiti Implements These Principles</h2>
 * <pre>
 *   ┌──────────────────────────────────────────────────────────────┐
 *   │  Ziti Overlay Network                                        │
 *   │                                                              │
 *   │  ┌─────────────┐    mTLS    ┌─────────────────────────┐    │
 *   │  │ Ziti Client │ ─────────► │  Ziti Controller        │    │
 *   │  │ (identity)  │            │  • Auth & policy check  │    │
 *   │  └──────┬──────┘            └────────────┬────────────┘    │
 *   │         │  encrypted session              │ session token   │
 *   │         ▼                                 ▼                 │
 *   │  ┌─────────────┐    mTLS    ┌─────────────────────────┐    │
 *   │  │ Ziti Router │ ─────────► │  Ziti Router (server)   │    │
 *   │  └─────────────┘            └────────────┬────────────┘    │
 *   │                                          │ forwarded conn  │
 *   │                                          ▼                 │
 *   │                               ┌──────────────────┐        │
 *   │                               │  Banking Server  │        │
 *   │                               │  (no open port!) │        │
 *   │                               └──────────────────┘        │
 *   └──────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * This class is intentionally empty at runtime — its purpose is documentation.
 */
public final class ZeroTrustPrinciples {
    private ZeroTrustPrinciples() {}
}
