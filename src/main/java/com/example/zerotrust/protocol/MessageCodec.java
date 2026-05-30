package com.example.zerotrust.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;

/**
 * Simple newline-delimited JSON protocol used between the banking client and server.
 *
 * One JSON object per line — easy to debug with netcat/telnet (though on Ziti
 * there is no open port to connect to from outside the overlay network).
 */
public class MessageCodec {

    private static final Gson GSON = new GsonBuilder().create();
    private static final int  READ_BUFFER = 65_536;

    // -----------------------------------------------------------------------
    // Encoding / decoding
    // -----------------------------------------------------------------------

    public static <T> String encode(T object) {
        return GSON.toJson(object) + "\n";
    }

    public static <T> T decode(String json, Class<T> type) {
        return GSON.fromJson(json, type);
    }

    // -----------------------------------------------------------------------
    // Async-channel I/O helpers (used by the server and client)
    // -----------------------------------------------------------------------

    /**
     * Write a single newline-terminated JSON message to an async channel.
     */
    public static void write(AsynchronousSocketChannel ch, Object message)
            throws ExecutionException, InterruptedException {

        byte[] bytes = encode(message).getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        while (buf.hasRemaining()) {
            ch.write(buf).get();
        }
    }

    /**
     * Read a single newline-terminated JSON message from an async channel.
     * Accumulates bytes until '\n' is encountered.
     */
    public static String readLine(AsynchronousSocketChannel ch)
            throws ExecutionException, InterruptedException, IOException {

        StringBuilder sb = new StringBuilder();
        ByteBuffer singleByte = ByteBuffer.allocate(1);

        while (true) {
            singleByte.clear();
            int read = ch.read(singleByte).get();
            if (read == -1) throw new IOException("Channel closed by remote");
            singleByte.flip();
            char c = (char) singleByte.get();
            if (c == '\n') break;
            sb.append(c);
        }
        return sb.toString();
    }

    // -----------------------------------------------------------------------
    // Classic blocking Socket I/O helpers (used by demo utility methods)
    // -----------------------------------------------------------------------

    public static PrintWriter writer(Socket socket) throws IOException {
        return new PrintWriter(socket.getOutputStream(), true);
    }

    public static BufferedReader reader(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(),
                                                        StandardCharsets.UTF_8));
    }
}
