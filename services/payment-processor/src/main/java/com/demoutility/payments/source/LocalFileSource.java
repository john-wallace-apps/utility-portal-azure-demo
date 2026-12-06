package com.demoutility.payments.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads a file from a local path: the job's PAYMENT_FILE, and the tests. */
public final class LocalFileSource {

    private LocalFileSource() {}

    public static PaymentFile read(Path path) throws IOException {
        return new PaymentFile(path.getFileName().toString(), Files.getLastModifiedTime(path).toInstant(),
                Files.readAllBytes(path));
    }
}
