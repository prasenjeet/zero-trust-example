package com.example.zerotrust.server;

import com.example.zerotrust.model.Transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory banking ledger — the resource being protected by the zero-trust
 * overlay network.  On a real deployment this would be a database; the
 * protection logic (identity verification, least-privilege access, encryption)
 * lives entirely in OpenZiti, not in this class.
 */
class AccountLedger {

    private final Map<String, Double>            balances     = new ConcurrentHashMap<>();
    private final Map<String, List<Transaction>> transactions = new ConcurrentHashMap<>();

    AccountLedger() {
        // Seed some demo accounts
        seed("ACC-001", 12_500.00);
        seed("ACC-002",  3_750.50);
        seed("ACC-003", 87_200.00);
    }

    private void seed(String id, double balance) {
        balances.put(id, balance);
        List<Transaction> history = new ArrayList<>();
        history.add(new Transaction("CREDIT", balance, "INITIAL_DEPOSIT", "SEED-" + id));
        transactions.put(id, Collections.synchronizedList(history));
    }

    double getBalance(String accountId) {
        if (!balances.containsKey(accountId))
            throw new IllegalArgumentException("Unknown account: " + accountId);
        return balances.get(accountId);
    }

    List<Transaction> getHistory(String accountId) {
        if (!transactions.containsKey(accountId))
            throw new IllegalArgumentException("Unknown account: " + accountId);
        return List.copyOf(transactions.get(accountId));
    }

    /**
     * Transfer funds atomically (simplified — no two-phase commit).
     * Returns the transfer reference.
     */
    synchronized String transfer(String fromId, String toId, double amount) {
        if (!balances.containsKey(fromId))
            throw new IllegalArgumentException("Unknown source account: " + fromId);
        if (!balances.containsKey(toId))
            throw new IllegalArgumentException("Unknown target account: " + toId);
        if (amount <= 0)
            throw new IllegalArgumentException("Transfer amount must be positive");
        if (balances.get(fromId) < amount)
            throw new IllegalStateException("Insufficient funds in " + fromId);

        String ref = "TXN-" + Long.toHexString(System.nanoTime()).toUpperCase();

        balances.merge(fromId, -amount, Double::sum);
        balances.merge(toId,    amount, Double::sum);

        transactions.get(fromId).add(new Transaction("DEBIT",  amount, toId,   ref));
        transactions.get(toId).add(  new Transaction("CREDIT", amount, fromId, ref));

        return ref;
    }
}
