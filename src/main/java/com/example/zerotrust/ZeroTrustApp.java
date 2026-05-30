package com.example.zerotrust;

import com.example.zerotrust.client.SecureBankingClient;
import com.example.zerotrust.model.Transaction;
import com.example.zerotrust.server.SecureBankingServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;

/**
 * Entry point for the Zero Trust Banking Demo.
 *
 * <pre>
 * Usage:
 *   java -jar zero-trust-demo.jar server --identity server-identity.json
 *   java -jar zero-trust-demo.jar client --identity client-identity.json
 * </pre>
 *
 * Both the server and client require valid Ziti identity files produced by the
 * {@code scripts/setup-ziti-network.sh} script (or equivalent manual steps).
 *
 * @see com.example.zerotrust.security.ZeroTrustPrinciples  for design notes
 */
public class ZeroTrustApp {

    private static final Logger LOG = LoggerFactory.getLogger(ZeroTrustApp.class);

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            printUsage();
            System.exit(1);
        }

        String mode         = args[0].toLowerCase();
        File   identityFile = parseIdentityFile(args);

        switch (mode) {
            case "server" -> runServer(identityFile);
            case "client" -> runClient(identityFile);
            default       -> { printUsage(); System.exit(1); }
        }
    }

    // -----------------------------------------------------------------------
    // Server mode
    // -----------------------------------------------------------------------

    private static void runServer(File identityFile) throws Exception {
        SecureBankingServer server = new SecureBankingServer(identityFile);

        // Graceful shutdown on Ctrl-C
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "shutdown-hook"));

        server.start(); // blocks until interrupted
    }

    // -----------------------------------------------------------------------
    // Client mode — runs the demo scenario
    // -----------------------------------------------------------------------

    private static void runClient(File identityFile) throws Exception {
        LOG.info("");
        LOG.info("╔══════════════════════════════════════════════════════════╗");
        LOG.info("║         Zero Trust Banking Demo — Client Session         ║");
        LOG.info("╚══════════════════════════════════════════════════════════╝");
        LOG.info("");
        LOG.info("Key Zero Trust guarantees in this session:");
        LOG.info("  • Client identity verified by Ziti controller before any data flows");
        LOG.info("  • Server has NO open TCP port — dark to the internet");
        LOG.info("  • All traffic end-to-end encrypted with mutual TLS");
        LOG.info("  • Service only reachable by identities allowed in ServicePolicy");
        LOG.info("");

        try (SecureBankingClient client = new SecureBankingClient(identityFile)) {
            client.connect();

            // ── 1. Health check ──────────────────────────────────────────
            LOG.info("─── Step 1: Ping ───────────────────────────────────────────");
            String pong = client.ping();
            LOG.info("Server response: {}", pong);

            // ── 2. Query balances ────────────────────────────────────────
            LOG.info("");
            LOG.info("─── Step 2: Query account balances ─────────────────────────");
            double bal1 = client.getBalance("ACC-001");
            double bal2 = client.getBalance("ACC-002");
            LOG.info("ACC-001 balance: ${}", String.format("%.2f", bal1));
            LOG.info("ACC-002 balance: ${}", String.format("%.2f", bal2));

            // ── 3. Transfer funds ────────────────────────────────────────
            LOG.info("");
            LOG.info("─── Step 3: Transfer $500.00 from ACC-001 → ACC-002 ────────");
            String ref = client.transfer("ACC-001", "ACC-002", 500.00);
            LOG.info("Transfer reference: {}", ref);

            // ── 4. Verify updated balances ───────────────────────────────
            LOG.info("");
            LOG.info("─── Step 4: Verify updated balances ────────────────────────");
            double newBal1 = client.getBalance("ACC-001");
            double newBal2 = client.getBalance("ACC-002");
            LOG.info("ACC-001 balance: ${} (was ${}) ─ debited $500",
                    String.format("%.2f", newBal1), String.format("%.2f", bal1));
            LOG.info("ACC-002 balance: ${} (was ${}) ─ credited $500",
                    String.format("%.2f", newBal2), String.format("%.2f", bal2));

            // ── 5. Transaction history ───────────────────────────────────
            LOG.info("");
            LOG.info("─── Step 5: Transaction history for ACC-002 ────────────────");
            List<Transaction> history = client.getHistory("ACC-002");
            for (Transaction tx : history) {
                LOG.info("  [{}] {} ${} from/to {} @ {}",
                        tx.getReference(), tx.getType(),
                        String.format("%.2f", tx.getAmount()),
                        tx.getCounterparty(), tx.getTimestamp());
            }

            LOG.info("");
            LOG.info("╔══════════════════════════════════════════════════════════╗");
            LOG.info("║  Demo complete — all operations executed over Ziti with  ║");
            LOG.info("║  zero-trust identity verification and mTLS encryption.   ║");
            LOG.info("╚══════════════════════════════════════════════════════════╝");
        }
    }

    // -----------------------------------------------------------------------
    // Utilities
    // -----------------------------------------------------------------------

    private static File parseIdentityFile(String[] args) {
        for (int i = 0; i < args.length - 1; i++) {
            if ("--identity".equals(args[i])) {
                File f = new File(args[i + 1]);
                if (!f.exists()) {
                    LOG.error("Identity file not found: {}", f.getAbsolutePath());
                    LOG.error("Run scripts/setup-ziti-network.sh to create identity files.");
                    System.exit(1);
                }
                return f;
            }
        }
        LOG.error("Missing --identity <path> argument.");
        printUsage();
        System.exit(1);
        return null; // unreachable
    }

    private static void printUsage() {
        System.err.println("""
                Zero Trust Banking Demo — powered by OpenZiti

                Usage:
                  java -jar zero-trust-demo.jar server --identity <server-identity.json>
                  java -jar zero-trust-demo.jar client --identity <client-identity.json>

                Prerequisites:
                  1. A running Ziti network (see docker-compose.yml for a local setup)
                  2. Identity files created by scripts/setup-ziti-network.sh

                See README.md for full setup instructions.
                """);
    }
}
