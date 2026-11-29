package com.pclabel.convert;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class RecordReader implements Closeable {
    private final InputStream in;
    private final byte[] buffer;
    private final ByteBuffer view;

    public RecordReader(InputStream in, int recordSize, ByteOrder order) {
        this.in = in;
        this.buffer = new byte[recordSize];
        this.view = ByteBuffer.wrap(buffer).order(order);
    }

    public boolean next() throws IOException {
        int read = 0;
        while (read < buffer.length) {
            int n = in.read(buffer, read, buffer.length - read);
            if (n < 0) {
                if (read == 0) {
                    return false;
                }
                throw new EOFException("记录被截断");
            }
            read += n;
        }
        return true;
    }

    public ByteBuffer view() {
        return view;
    }

    public byte[] buffer() {
        return buffer;
    }

    @Override
    public void close() throws IOException {
        in.close();
    }
}
