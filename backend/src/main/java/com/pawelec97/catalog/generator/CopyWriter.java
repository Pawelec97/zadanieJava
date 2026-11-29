package com.pawelec97.catalog.generator;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyIn;

/**
 * Strumieniowy {@code COPY … FROM STDIN (FORMAT csv)} (research R4). Wiersze buforowane po ~1 MB
 * i wysyłane do bazy — pamięć nie rośnie z liczbą wierszy. Jeden COPY naraz na połączenie.
 *
 * <p>CSV: {@code null} → puste pole bez cudzysłowów (NULL), tekst zawsze w cudzysłowach
 * z podwojonym {@code "} — dzięki temu pusty tekst {@code ""} nie staje się NULL-em.
 */
final class CopyWriter implements AutoCloseable {

    private static final int FLUSH_BYTES = 1 << 20;

    private final CopyIn copy;
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream(FLUSH_BYTES + 4096);
    private final StringBuilder line = new StringBuilder(256);
    private long rows;

    CopyWriter(Connection connection, String table, String columns) throws SQLException {
        PGConnection pg = connection.unwrap(PGConnection.class);
        this.copy = pg.getCopyAPI().copyIn("COPY " + table + " (" + columns + ") FROM STDIN (FORMAT csv)");
    }

    void row(Object... values) throws SQLException {
        line.setLength(0);
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(',');
            }
            append(values[i]);
        }
        line.append('\n');
        buffer.writeBytes(line.toString().getBytes(StandardCharsets.UTF_8));
        rows++;
        if (buffer.size() >= FLUSH_BYTES) {
            flush();
        }
    }

    private void append(Object value) {
        switch (value) {
            case null -> { }
            case String s -> line.append('"').append(s.replace("\"", "\"\"")).append('"');
            case BigDecimal d -> line.append(d.toPlainString());
            case Boolean b -> line.append(b ? 't' : 'f');
            case Instant t -> line.append(t);
            case Enum<?> e -> line.append(e.name());
            default -> line.append(value);
        }
    }

    private void flush() throws SQLException {
        byte[] bytes = buffer.toByteArray();
        copy.writeToCopy(bytes, 0, bytes.length);
        buffer.reset();
    }

    long rows() {
        return rows;
    }

    @Override
    public void close() throws SQLException {
        flush();
        copy.endCopy();
    }
}
