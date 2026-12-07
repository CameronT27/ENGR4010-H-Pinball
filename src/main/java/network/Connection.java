package network;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

/**
 * A TCP socket that sends and receives whole {@link Message}s. Each frame on the wire is a
 * 4-byte length followed by the encoded message. Sending is thread-safe; receiving must be
 * done from a single reader thread.
 */
public final class Connection implements Closeable {
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Object writeLock = new Object();
    private volatile boolean closed;

    public Connection(Socket socket) throws IOException {
        this.socket = socket;
        socket.setTcpNoDelay(true); 
        socket.setSoTimeout(Protocol.READ_TIMEOUT_MILLIS);
        this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
    }

    public void send(Message message) throws IOException {
        byte[] payload = MessageCodec.encode(message);
        synchronized (writeLock) {
            out.writeInt(payload.length);
            out.write(payload);
            out.flush();
        }
    }

    /** Sends without throwing; returns false (and closes) if the connection is broken. */
    public boolean trySend(Message message) {
        if (closed) {
            return false;
        }
        try {
            send(message);
            return true;
        } catch (IOException exception) {
            close();
            return false;
        }
    }

    /** Blocks until a full message arrives */
    public Message receive() throws IOException {
        int length = in.readInt();
        if (length <= 0 || length > Protocol.MAX_FRAME_BYTES) {
            throw new IOException("Bad frame length " + length);
        }
        byte[] payload = new byte[length];
        in.readFully(payload);
        return MessageCodec.decode(payload);
    }

    public String remoteAddress() {
        return String.valueOf(socket.getRemoteSocketAddress());
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}
