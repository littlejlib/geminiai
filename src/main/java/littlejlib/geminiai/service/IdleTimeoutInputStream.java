package littlejlib.geminiai.service;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.*;

/**
 * Wraps a response body and closes it when no byte has arrived for {@code idle}.
 * A read blocked on a stalled connection then fails with {@link HttpTimeoutException}
 * instead of waiting for ever.
 */
public class IdleTimeoutInputStream extends FilterInputStream {

    static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "geminiai-idle-timeout");
        t.setDaemon(true);
        return t;
    });

    final Duration idle;
    volatile long lastActivity = System.nanoTime();
    volatile boolean timedOut;
    final ScheduledFuture<?> checker;

    public IdleTimeoutInputStream(InputStream in, Duration idle) {
        super(in);
        this.idle = idle;
        var period = Math.max(50, idle.toMillis() / 10);
        checker = TIMER.scheduleAtFixedRate(this::check, period, period, TimeUnit.MILLISECONDS);
    }

    /** Wraps {@code in} when {@code idle} is set, otherwise returns it unchanged. */
    public static InputStream wrap(InputStream in, Duration idle) {
        return idle == null ? in : new IdleTimeoutInputStream(in, idle);
    }

    void check() {
        if (System.nanoTime() - lastActivity <= idle.toNanos()) return;
        timedOut = true;
        checker.cancel(false);
        try {
            in.close();
        } catch (IOException ignored) {
            // the reader sees the timeout below
        }
    }

    @Override
    public int read() throws IOException {
        try {
            var r = super.read();
            return touched(r);
        } catch (IOException e) {
            throw timedOut ? timeout() : e;
        }
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        try {
            var r = super.read(b, off, len);
            return touched(r);
        } catch (IOException e) {
            throw timedOut ? timeout() : e;
        }
    }

    int touched(int r) throws IOException {
        if (r == -1 && timedOut) throw timeout();
        lastActivity = System.nanoTime();
        return r;
    }

    HttpTimeoutException timeout() {
        return new HttpTimeoutException("No data received for " + idle.toSeconds() + " s; stream closed (idle timeout)");
    }

    @Override
    public void close() throws IOException {
        checker.cancel(false);
        super.close();
    }
}
