package com.example.zerotrust.model;

/**
 * Operations exposed by the Secure Banking API.
 *
 * Zero-trust principle: every request carries explicit intent; the server
 * enforces fine-grained authorisation per operation, not just per connection.
 */
public enum RequestType {
    BALANCE,    // Query account balance
    HISTORY,    // Retrieve transaction history
    TRANSFER,   // Move funds between accounts
    PING        // Connectivity/health check
}
