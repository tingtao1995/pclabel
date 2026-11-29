package com.pclabel.convert;

public final class Lzf {
    private Lzf() {
    }

    public static byte[] decompress(byte[] input, int outputLength) {
        byte[] out = new byte[outputLength];
        int ip = 0;
        int op = 0;
        while (ip < input.length) {
            int ctrl = input[ip++] & 0xFF;
            if (ctrl < 32) {
                int len = ctrl + 1;
                if (ip + len > input.length || op + len > out.length) {
                    throw new IllegalArgumentException("LZF 数据损坏");
                }
                System.arraycopy(input, ip, out, op, len);
                ip += len;
                op += len;
            } else {
                int len = ctrl >> 5;
                int ref = op - ((ctrl & 0x1F) << 8) - 1;
                if (len == 7) {
                    len += input[ip++] & 0xFF;
                }
                ref -= input[ip++] & 0xFF;
                if (ref < 0 || op + len + 2 > out.length) {
                    throw new IllegalArgumentException("LZF 数据损坏");
                }
                for (int i = 0; i < len + 2; i++) {
                    out[op++] = out[ref + i];
                }
            }
        }
        return out;
    }
}
