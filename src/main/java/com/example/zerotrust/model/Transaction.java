package com.example.zerotrust.model;

import java.time.Instant;

/** Represents a single ledger entry in the banking demo. */
public class Transaction {

    private String type;
    private double amount;
    private String counterparty;
    private String timestamp;
    private String reference;

    public Transaction() {}

    public Transaction(String type, double amount, String counterparty, String reference) {
        this.type        = type;
        this.amount      = amount;
        this.counterparty = counterparty;
        this.timestamp   = Instant.now().toString();
        this.reference   = reference;
    }

    public String getType()         { return type; }
    public double getAmount()       { return amount; }
    public String getCounterparty() { return counterparty; }
    public String getTimestamp()    { return timestamp; }
    public String getReference()    { return reference; }
}
