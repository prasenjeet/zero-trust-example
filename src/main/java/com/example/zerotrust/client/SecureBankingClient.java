package com.example.zerotrust.client;

import com.example.zerotrust.model.BankRequest;
import com.example.zerotrust.model.BankResponse;
import com.example.zerotrust.model.Transaction;
import com.example.zerotrust.protocol.MessageCodec;
import com.example.zerotrust.server.SecureBankingServer;
import org.openziti.Ziti;
import org.openziti.ZitiContext;
import org.openziti.net.ZitiAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.channels.AsynchronousSocketChannel;
import java.util.List;

/**
 * Secure Banking Client — connects to the banking service exclusively through
 * the OpenZiti overlay network.
 *
 * <h2>Zero Trust Properties</h2>
 * <ul>
 *   <li><b>Identity-first connection</b>: the client presents its X.509 identity
 *       to the Ziti controller <em>before</em> a session token is issued.  No
 *       valid identity → connection refused before any data is sent.</li>
 *   <li><b>No IP address needed</b>: the client dials a Ziti service <em>name</em>
 *       ({@code secure-banking-api}), not a host:port tuple.  The overlay network
 *       routes the session; the server's IP is never disclosed to the client.</li>
 *   <li><b>Least privilege</b>: the client identity must carry the
 *       {@code #banking-clients} role to pass the Dial ServicePolicy check.</li>
 *   <li><b>Automatic mTLS</b>: all traffic is encrypted by the Ziti SDK;
 *       the application code works with plain Java channels.</li>
 * </ul>
 */
public class SecureBankingClient implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(SecureBankingClient.class);

    private final File                  identityFile;
    private ZitiContext                 zitiContext;
    private AsynchronousSocketChannel   channel;

    public SecureBankingClient(File identityFile) {
        this.identityFile = identityFile;
    }

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Connects to the Secure Banking API through the Ziti overlay network.
     * Blocks until the connection is established or throws on failure.
     */
    public void connect() throws Exception {
        LOG.info("=== Secure Banking Client — Zero Trust Demo ===");
        LOG.info("Loading Ziti identity from: {}", identityFile.getAbsolutePath());

        // Step 1 ─ Load the client's Ziti identity.
        //          This identity must have a Dial ServicePolicy for SERVICE_NAME.
        zitiContext = Ziti.newContext(identityFile, new char[0]);

        LOG.info("Waiting for Ziti controller connection…");
        waitForContextReady(zitiContext);
        LOG.info("Connected to Ziti controller. Identity: {}", zitiContext.getName());

        // Step 2 ─ Dial the service by name.
        //          The controller verifies our identity and policy, then the SDK
        //          establishes an end-to-end encrypted session.  No IP/port is
        //          required — the service is opaque to the network layer.
        channel = zitiContext.openChannel();
        channel.connect(new ZitiAddress.Dial(SecureBankingServer.SERVICE_NAME)).get();

        LOG.info("*** Connected to '{}' via Ziti overlay ***", SecureBankingServer.SERVICE_NAME);
        LOG.info("*** Connection is identity-verified and end-to-end encrypted ***");
    }

    @Override
    public void close() {
        try { if (channel     != null) channel.close();     } catch (Exception ignored) {}
        try { if (zitiContext != null) zitiContext.destroy(); } catch (Exception ignored) {}
        LOG.info("Client disconnected.");
    }

    // -----------------------------------------------------------------------
    // Banking operations
    // -----------------------------------------------------------------------

    /**
     * Verifies connectivity and server liveness.
     */
    public String ping() throws Exception {
        BankRequest  req  = BankRequest.ping();
        BankResponse resp = send(req);
        return resp.getMessage();
    }

    /**
     * Retrieves the current balance for {@code accountId}.
     */
    public double getBalance(String accountId) throws Exception {
        BankRequest  req  = BankRequest.balance(accountId);
        BankResponse resp = send(req);
        requireSuccess(resp);
        LOG.info("Balance for {}: ${:.2f}", accountId, resp.getBalance());
        return resp.getBalance();
    }

    /**
     * Returns the transaction history for {@code accountId}.
     */
    public List<Transaction> getHistory(String accountId) throws Exception {
        BankRequest  req  = BankRequest.history(accountId);
        BankResponse resp = send(req);
        requireSuccess(resp);
        LOG.info("Retrieved {} transaction(s) for {}", resp.getTransactions().size(), accountId);
        return resp.getTransactions();
    }

    /**
     * Transfers {@code amount} from {@code fromAccount} to {@code toAccount}.
     *
     * @return transfer reference number
     */
    public String transfer(String fromAccount, String toAccount, double amount) throws Exception {
        BankRequest  req  = BankRequest.transfer(fromAccount, toAccount, amount);
        BankResponse resp = send(req);
        requireSuccess(resp);
        LOG.info("Transfer complete. Reference: {}", resp.getTransferReference());
        return resp.getTransferReference();
    }

    // -----------------------------------------------------------------------
    // Internal helpers
    // -----------------------------------------------------------------------

    private BankResponse send(BankRequest request) throws Exception {
        MessageCodec.write(channel, request);
        String line = MessageCodec.readLine(channel);
        return MessageCodec.decode(line, BankResponse.class);
    }

    private static void requireSuccess(BankResponse resp) {
        if (!resp.isSuccess()) {
            throw new RuntimeException("Server error: " + resp.getMessage());
        }
    }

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
