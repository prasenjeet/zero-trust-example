package com.example.zerotrust.model;

import java.util.List;

/**
 * Response sent by the Secure Banking API back over the Ziti-encrypted channel.
 *
 * The correlating requestId allows clients to match responses to requests,
 * supporting future async/multiplexed usage patterns.
 */
public class BankResponse {

    private boolean          success;
    private String           requestId;
    private String           message;
    private String           accountId;
    private double           balance;
    private List<Transaction> transactions;
    private String           transferReference;

    public BankResponse() {}

    public static BankResponse ok(String requestId, String message) {
        BankResponse r = new BankResponse();
        r.success   = true;
        r.requestId = requestId;
        r.message   = message;
        return r;
    }

    public static BankResponse error(String requestId, String message) {
        BankResponse r = new BankResponse();
        r.success   = false;
        r.requestId = requestId;
        r.message   = message;
        return r;
    }

    // --- fluent setters ---

    public BankResponse withAccountId(String accountId) {
        this.accountId = accountId;
        return this;
    }

    public BankResponse withBalance(double balance) {
        this.balance = balance;
        return this;
    }

    public BankResponse withTransactions(List<Transaction> transactions) {
        this.transactions = transactions;
        return this;
    }

    public BankResponse withTransferReference(String ref) {
        this.transferReference = ref;
        return this;
    }

    // --- getters ---

    public boolean           isSuccess()           { return success; }
    public String            getRequestId()        { return requestId; }
    public String            getMessage()          { return message; }
    public String            getAccountId()        { return accountId; }
    public double            getBalance()          { return balance; }
    public List<Transaction> getTransactions()     { return transactions; }
    public String            getTransferReference(){ return transferReference; }
}
