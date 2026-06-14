# OpenZiti Integration

This page explains how the OpenZiti JVM SDK is integrated into the demo and what each API call does at the Zero Trust level.

---

## Dependency

The SDK is declared in `pom.xml`:

```xml
<repositories>
    <repository>
        <id>openziti-release</id>
        <url>https://jfrog.openziti.io/artifactory/ziti-maven</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>io.openziti</groupId>
        <artifactId>ziti</artifactId>
        <version>0.23.35</version>
    </dependency>
</dependencies>
```

---

## Key SDK Classes

| Class / Interface | Package | Role in the Demo |
|-------------------|---------|-----------------|
| `Ziti` | `org.openziti` | Static factory — `Ziti.newContext(file, password)` |
| `ZitiContext` | `org.openziti` | Manages one identity's connection to the overlay |
| `ZitiAddress.Bind` | `org.openziti.net` | Overlay address used by the server to host a service |
| `ZitiAddress.Dial` | `org.openziti.net` | Overlay address used by the client to reach a service |
| `AsynchronousServerSocketChannel` | `java.nio.channels` | Standard Java NIO — returned by `ctx.openServer()` |
| `AsynchronousSocketChannel` | `java.nio.channels` | Standard Java NIO — returned by `ctx.openChannel()` |

The SDK implements the standard Java NIO2 async channel interfaces, so all I/O is done with plain `ByteBuffer` — there is no Ziti-specific I/O API.

---

## Identity Lifecycle

### 1. Enrollment

Before any code runs, the operator enrolls each identity using the Ziti CLI:

```bash
ziti edge enroll --jwt server-enrollment.jwt --out server-identity.json
```

Internally:
1. A unique RSA/EC key pair is generated on the local machine
2. The public key is sent to the Ziti Controller as a Certificate Signing Request
3. The Controller signs the cert with the Ziti CA and returns it
4. The `identity.json` bundle is written: `{ "ztAPI": "...", "id": { "cert": "...", "key": "...", "ca": "..." } }`

The **private key never leaves the machine**.  This is a core zero-trust property — the controller cannot impersonate an identity even if it is compromised.

### 2. Loading in Java

```java
// SecureBankingServer.java and SecureBankingClient.java
ZitiContext zitiContext = Ziti.newContext(
    new File("identities/server-identity.json"),
    new char[0]   // no additional passphrase in this demo
);
```

The `ZitiContext`:
- Parses the identity bundle
- Establishes a control-plane mTLS connection to the Ziti Controller
- Registers the identity with the controller
- Begins receiving policy updates (push-based)

### 3. Waiting for the Context to Be Ready

```java
// From ZitiContextManager (shared utility)
long deadline = System.currentTimeMillis() + 30_000;
while (System.currentTimeMillis() < deadline) {
    String status = ctx.getStatus().toString();
    if ("Active".equalsIgnoreCase(status)) return;
    Thread.sleep(500);
}
throw new RuntimeException("Timed out waiting for Ziti context");
```

`Active` means the identity has been authenticated by the controller and policy has been received.

---

## Server-Side: Binding a Service

```java
// SecureBankingServer.java — start()

// 1. Open a server channel backed by the Ziti overlay
AsynchronousServerSocketChannel serverChannel = zitiContext.openServer();

// 2. Bind to the service name (not a TCP address)
//    ZitiAddress.Bind("service-name") — no IP, no port
serverChannel.bind(new ZitiAddress.Bind("secure-banking-api"));

// 3. Accept connections — blocks until an authorised client dials
//    The SDK has already verified the client's identity before accept() returns
AsynchronousSocketChannel client = serverChannel.accept().get();
```

**What happens under the hood at bind():**
1. The SDK sends a bind request to the Controller
2. The Controller checks: does this identity have a _Bind_ ServicePolicy for `secure-banking-api`?
3. If yes, the service is registered in the fabric — the server is now "live"
4. No TCP socket is opened; there is nothing to scan

**What happens under the hood at accept():**
1. A client dials the service (see below)
2. The Controller verifies the client's identity and checks the _Dial_ ServicePolicy
3. A session is routed through edge routers to the server's binding
4. The SDK delivers a fully-authenticated, mTLS-encrypted channel to `accept()`

---

## Client-Side: Dialling a Service

```java
// SecureBankingClient.java — connect()

// 1. Open a client channel backed by the Ziti overlay
AsynchronousSocketChannel channel = zitiContext.openChannel();

// 2. Dial the service by name — the SDK resolves it via the Controller
//    No IP address, no port, no DNS lookup
channel.connect(new ZitiAddress.Dial("secure-banking-api")).get();
```

**What happens under the hood at connect():**
1. The SDK contacts the Controller via the existing control-plane connection
2. The Controller authenticates the dial request using the identity's certificate
3. The Controller evaluates the _Dial_ ServicePolicy
4. If authorised, the Controller returns a set of edge-router addresses and a session token
5. The SDK establishes mTLS tunnels through the edge routers
6. `connect()` returns when the end-to-end encrypted channel is ready

---

## Data Transfer

Because the SDK returns standard Java NIO channels, data transfer uses plain `ByteBuffer`:

```java
// MessageCodec.java

// Write one JSON request line
public static void write(AsynchronousSocketChannel ch, Object message)
        throws ExecutionException, InterruptedException {
    byte[] bytes = (gson.toJson(message) + "\n").getBytes(UTF_8);
    ByteBuffer buf = ByteBuffer.wrap(bytes);
    while (buf.hasRemaining()) {
        ch.write(buf).get();   // async write, blocks until complete
    }
}

// Read one newline-terminated JSON line
public static String readLine(AsynchronousSocketChannel ch)
        throws ExecutionException, InterruptedException, IOException {
    StringBuilder sb = new StringBuilder();
    ByteBuffer oneByte = ByteBuffer.allocate(1);
    while (true) {
        oneByte.clear();
        int n = ch.read(oneByte).get();
        if (n == -1) throw new IOException("Channel closed");
        oneByte.flip();
        char c = (char) oneByte.get();
        if (c == '\n') break;
        sb.append(c);
    }
    return sb.toString();
}
```

All encryption/decryption is handled transparently by the Ziti SDK — the application code works with plaintext `byte[]`.

---

## Context Cleanup

```java
// SecureBankingClient implements AutoCloseable
@Override
public void close() {
    if (channel != null)     channel.close();
    if (zitiContext != null) zitiContext.destroy();
}
```

`zitiContext.destroy()` gracefully:
- Closes all open channels
- Sends an unbind/disconnect to the Controller
- Releases the control-plane connection

---

## Thread Model

| Component | Thread model |
|-----------|-------------|
| `ZitiContext` | Maintains its own internal Kotlin coroutine dispatcher |
| `openServer().accept()` | Blocking future — call on a dedicated accept thread |
| Per-connection handler | Submitted to a `CachedThreadPool` in `SecureBankingServer` |
| `openChannel().connect()` | Blocking future — call on the client's main thread |

---

## Further Reading

- [OpenZiti JVM SDK GitHub](https://github.com/openziti/ziti-sdk-jvm)
- [OpenZiti Concepts](https://openziti.io/docs/learn/core-concepts/security/overview)
- [Architecture](Architecture.md)
