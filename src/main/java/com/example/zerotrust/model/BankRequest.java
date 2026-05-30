package com.example.zerotrust.model;

/**
 * A request sent by a Ziti-authenticated client to the Secure Banking API.
 *
 * Because the Ziti network already verified the sender's identity before the
 * TCP handshake completed, the payload itself does not need to carry
 * separate credentials — the "who" is handled at the network layer.
 */
public class BankRequest {

    private RequestType type;
    private String      accountId;
    private String      targetAccountId;
    private double      amount;
    private String      requestId;

    public BankRequest() {}

    public static BankRequest ping() {
        BankRequest r = new BankRequest();
        r.type = RequestType.PING;
        r.requestId = generateId();
        return r;
    }

    public static BankRequest balance(String accountId) {
        BankRequest r = new BankRequest();
        r.type = RequestType.BALANCE;
        r.accountId = accountId;
        r.requestId = generateId();
        return r;
    }

    public static BankRequest history(String accountId) {
        BankRequest r = new BankRequest();
        r.type = RequestType.HISTORY;
        r.accountId = accountId;
        r.requestId = generateId();
        return r;
    }

    public static BankRequest transfer(String from, String to, double amount) {
        BankRequest r = new BankRequest();
        r.type = RequestType.TRANSFER;
        r.accountId = from;
        r.targetAccountId = to;
        r.amount = amount;
        r.requestId = generateId();
        return r;
    }

    private static String generateId() {
        return "req-" + Long.toHexString(System.nanoTime());
    }

    // --- getters ---

    public RequestType getType()            { return type; }
    public String      getAccountId()       { return accountId; }
    public String      getTargetAccountId() { return targetAccountId; }
    public double      getAmount()          { return amount; }
    public String      getRequestId()       { return requestId; }
}
