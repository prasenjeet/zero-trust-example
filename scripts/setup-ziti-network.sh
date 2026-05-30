#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# setup-ziti-network.sh
#
# Configures the Zero Trust demo on a local Ziti network running in Docker.
# Run this ONCE after "docker compose up -d" and the healthcheck turns green.
#
# What this script does:
#   1. Logs in to the Ziti controller as admin
#   2. Creates two identities: server-identity and client-identity
#   3. Creates the "secure-banking-api" service
#   4. Creates Bind + Dial service policies (least-privilege access)
#   5. Creates an edge-router policy so identities can reach the router
#   6. Enrolls both identities and writes their JSON files to ./identities/
#
# Prerequisites:
#   - Docker + Docker Compose
#   - The ziti CLI (https://openziti.io/docs/downloads)
#   - docker compose up -d (and healthy) before running this script
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

CONTROLLER="https://localhost:1280"
ADMIN_USER="admin"
ADMIN_PWD="admin"
SERVICE_NAME="secure-banking-api"
IDENTITIES_DIR="$(dirname "$0")/../identities"

mkdir -p "$IDENTITIES_DIR"

echo "=== Zero Trust Demo — Ziti Network Setup ==="
echo ""

# ── 1. Login ──────────────────────────────────────────────────────────────────
echo "[1/7] Logging in to Ziti controller at $CONTROLLER …"
ziti edge login "$CONTROLLER" \
    --username "$ADMIN_USER" \
    --password "$ADMIN_PWD" \
    --yes  # accept untrusted cert for local demo

# ── 2. Create identities ──────────────────────────────────────────────────────
echo ""
echo "[2/7] Creating server identity …"
ziti edge create identity "banking-server" \
    --role-attributes "banking-servers" \
    --jwt-output-file "$IDENTITIES_DIR/server-enrollment.jwt"

echo "[3/7] Creating client identity …"
ziti edge create identity "banking-client" \
    --role-attributes "banking-clients" \
    --jwt-output-file "$IDENTITIES_DIR/client-enrollment.jwt"

# ── 3. Create the service ──────────────────────────────────────────────────────
echo ""
echo "[4/7] Creating Ziti service '$SERVICE_NAME' …"
ziti edge create service "$SERVICE_NAME" \
    --role-attributes "banking-service"

# ── 4. Service policies (least-privilege) ─────────────────────────────────────
echo ""
echo "[5/7] Creating service policies …"

# Bind policy: only identities tagged #banking-servers may host this service
ziti edge create service-policy "banking-server-bind" Bind \
    --service-roles   "@$SERVICE_NAME" \
    --identity-roles  "#banking-servers"

# Dial policy: only identities tagged #banking-clients may connect to this service
ziti edge create service-policy "banking-client-dial" Dial \
    --service-roles   "@$SERVICE_NAME" \
    --identity-roles  "#banking-clients"

# ── 5. Edge-router policies ───────────────────────────────────────────────────
echo ""
echo "[6/7] Creating edge-router policies …"

ziti edge create edge-router-policy "banking-router-policy" \
    --edge-router-roles "#all" \
    --identity-roles    "#banking-servers,#banking-clients"

ziti edge create service-edge-router-policy "banking-service-router-policy" \
    --edge-router-roles "#all" \
    --service-roles     "@$SERVICE_NAME"

# ── 6. Enroll identities ──────────────────────────────────────────────────────
echo ""
echo "[7/7] Enrolling identities (generates JSON identity files) …"

ziti edge enroll \
    --jwt "$IDENTITIES_DIR/server-enrollment.jwt" \
    --out "$IDENTITIES_DIR/server-identity.json"

ziti edge enroll \
    --jwt "$IDENTITIES_DIR/client-enrollment.jwt" \
    --out "$IDENTITIES_DIR/client-identity.json"

# ── Summary ───────────────────────────────────────────────────────────────────
echo ""
echo "=== Setup Complete ==="
echo ""
echo "Zero Trust policy summary:"
echo "  Service    : $SERVICE_NAME"
echo "  Bind policy: #banking-servers  → only the server process may bind"
echo "  Dial policy: #banking-clients  → only enrolled clients may connect"
echo "  Effect     : All other identities (and the public internet) see nothing"
echo ""
echo "Identity files:"
echo "  Server → identities/server-identity.json"
echo "  Client → identities/client-identity.json"
echo ""
echo "Next steps:"
echo "  # Terminal 1 — start the server"
echo "  java -jar target/zero-trust-demo.jar server --identity identities/server-identity.json"
echo ""
echo "  # Terminal 2 — run the client demo"
echo "  java -jar target/zero-trust-demo.jar client --identity identities/client-identity.json"
