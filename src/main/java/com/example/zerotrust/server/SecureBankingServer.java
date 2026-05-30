package com.example.zerotrust.server;

import com.example.zerotrust.model.BankRequest;
import com.example.zerotrust.model.BankResponse;
import com.example.zerotrust.model.Transaction;
import com.example.zerotrust.protocol.MessageCodec;
import org.openziti.Ziti;
import org.openziti.ZitiContext;
import org.openziti.net.ZitiAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.channels.AsynchronousServerSocketChannel;
import java.nio.channels.AsynchronousSocketChannel;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Secure Banking API Server — hosted exclusively on the OpenZiti overlay network.
 *
 * <h2>Zero Trust Properties</h2>
 * <ul>
 *   <li><b>No open port</b>: the server process never calls {@code bind()} on a
 *       real TCP port.  A port scanner will find nothing.</li>
 *   <li><b>Identity before packet</b>: the Ziti SDK verifies the caller's
 *       X.509 identity <em>before</em> the application sees a single byte.</li>
 *   <li><b>Policy-enforced access</b>: only identities with the role attribute
 *       {@code #banking-clients} that are listed in the ServicePolicy may reach
 *       this service.</li>
 *   <li><b>End-to-end encryption</b>: mTLS is handled by the Ziti SDK;
 *       the application works with plain {@code ByteBuffer} data.</li>
 * </ul>
 */
public class SecureBankingServer {

    private static final Logger LOG = LoggerFactory.getLogger(SecureBankingServer.class);

    /** Name of the Ziti service this server binds (must match the policy). */
    public static final String SERVICE_NAME = "secure-banking-api";

    private final File          identityFile;
    private final AccountLedger ledger;
    private final ExecutorService workers;

    private volatile boolean running = false;
    private ZitiContext zitiContext;

    public SecureBankingServer(File identityFile) {
        this.identityFile = identityFile;
        this.ledger       = new AccountLedger();
        this.workers      = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "bank-worker");
            t.setDaemon(true);
            return t;
        });
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    public void start() throws Exception {
        LOG.info("=== Secure Banking Server — Zero Trust Demo ===");
        LOG.info("Loading Ziti identity from: {}", identityFile.getAbsolutePath());

        // Step 1 ─ Load the server's Ziti identity.
        //          This identity must have a Bind ServicePolicy for SERVICE_NAME.
        zitiContext = Ziti.newContext(identityFile, new char[0]);
        running     = true;

        LOG.info("Waiting for Ziti controller connection…");
        waitForContextReady(zitiContext);
        LOG.info("Connected to Ziti controller. Identity: {}", zitiContext.getName());

        // Step 2 ─ Bind to the Ziti service.
        //          This does NOT open a TCP port — the server is only reachable
        //          through the Ziti overlay by identities that pass policy checks.
        AsynchronousServerSocketChannel serverChannel = zitiContext.openServer();
        serverChannel.bind(new ZitiAddress.Bind(SERVICE_NAME));

        LOG.info("*** Banking service is LIVE on Ziti service '{}' ***", SERVICE_NAME);
        LOG.info("*** No open TCP port — dark to the internet      ***");
        LOG.info("Waiting for authenticated client connections…");

        // Step 3 ─ Accept loop.  Every accepted channel represents a connection
        //          whose identity has already been verified by the controller.
        acceptLoop(serverChannel);
    }

    public void stop() {
        running = false;
        workers.shutdownNow();
        if (zitiContext != null) zitiContext.destroy();
        LOG.info("Server stopped.");
    }

    // -----------------------------------------------------------------------
    // Accept loop
    // -----------------------------------------------------------------------

    private void acceptLoop(AsynchronousServerSocketChannel serverChannel) throws Exception {
        while (running) {
            try {
                // Block until an authorised client connects
                AsynchronousSocketChannel client = serverChannel.accept().get();
                LOG.info("Authenticated client connected — dispatching to worker thread");

                // Handle each client on a separate daemon thread
                workers.submit(() -> handleClient(client));
            } catch (Exception e) {
                if (running) {
                    LOG.error("Error accepting connection: {}", e.getMessage());
                }
            }
        }
    }

    // -----------------------------------------------------------------------
    // Per-connection handler
    // -----------------------------------------------------------------------

    private void handleClient(AsynchronousSocketChannel client) {
        String clientId = client.toString();
        LOG.info("[{}] Session started", clientId);

        try {
            while (client.isOpen()) {
                // Read one JSON request line
                String line;
                try {
                    line = MessageCodec.readLine(client);
                } catch (IOException e) {
                    LOG.info("[{}] Client disconnected", clientId);
                    break;
                }

                BankRequest request = MessageCodec.decode(line, BankRequest.class);
                LOG.info("[{}] Request: type={} account={}",
                        clientId, request.getType(), request.getAccountId());

                BankResponse response = processRequest(request);
                MessageCodec.write(client, response);
            }
        } catch (Exception e) {
            LOG.error("[{}] Unexpected error: {}", clientId, e.getMessage());
        } finally {
            try { client.close(); } catch (IOException ignored) {}
            LOG.info("[{}] Session closed", clientId);
        }
    }

    // -----------------------------------------------------------------------
    // Business logic
    // -----------------------------------------------------------------------

    private BankResponse processRequest(BankRequest req) {
        try {
            return switch (req.getType()) {
                case PING -> BankResponse.ok(req.getRequestId(), "PONG — server is alive");

                case BALANCE -> {
                    double balance = ledger.getBalance(req.getAccountId());
                    yield BankResponse.ok(req.getRequestId(), "Balance retrieved")
                            .withAccountId(req.getAccountId())
                            .withBalance(balance);
                }

                case HISTORY -> {
                    List<Transaction> history = ledger.getHistory(req.getAccountId());
                    yield BankResponse.ok(req.getRequestId(), "History retrieved")
                            .withAccountId(req.getAccountId())
                            .withTransactions(history);
                }

                case TRANSFER -> {
                    String ref = ledger.transfer(
                            req.getAccountId(),
                            req.getTargetAccountId(),
                            req.getAmount());
                    yield BankResponse.ok(req.getRequestId(), "Transfer complete")
                            .withTransferReference(ref);
                }
            };
        } catch (IllegalArgumentException | IllegalStateException e) {
            return BankResponse.error(req.getRequestId(), e.getMessage());
        }
    }

    // -----------------------------------------------------------------------
    // Utilities
    // -----------------------------------------------------------------------

    /**
     * Polls the ZitiContext until it reports a ready/active status or times out.
     * In production you would subscribe to the status flow instead.
     */
    private static void waitForContextReady(ZitiContext ctx) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < deadline) {
            String status = ctx.getStatus().toString();
            if ("Active".equalsIgnoreCase(status) || "Available".equalsIgnoreCase(status)) {
                return;
            }
            Thread.sleep(500);
        }
        throw new RuntimeException("Timed out waiting for Ziti context to become active. " +
                "Check that the identity file is valid and the controller is reachable.");
    }
}
