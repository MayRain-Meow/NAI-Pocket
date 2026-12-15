package app.naipocket.local;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

// Keep SSE framing for the shared parser, but never carry a sequence of explicit
// previews across the base64 bridge. Only short control lines need decoding.
final class RelayEventStream extends ByteArrayOutputStream {
    private int eventStart, lineStart;
    private boolean skip, terminal, hasData, afterCR;
    private boolean started, passthrough;

    boolean accept(byte[] bytes, int length) {
        // A mislabeled PNG, ZIP or gzip must reach the byte-sniffing parser unmodified.
        if (!started && length > 0) {
            started = true;
            passthrough = bytes[0] != (byte) 0xef && ":deir \t\r\n".indexOf(bytes[0]) < 0;
        }
        if (passthrough) {
            write(bytes, 0, length);
            return false;
        }
        int start = 0;
        for (int i = 0; i < length; i++) {
            byte b = bytes[i];
            if (afterCR && b == '\n') {
                afterCR = false;
                start = i + 1;
                continue;
            }
            afterCR = b == '\r';
            if (!afterCR && b != '\n') continue;
            write(bytes, start, i - start);
            start = i + 1;
            if (endLine()) return true;
        }
        write(bytes, start, length - start);
        return false;
    }

    private boolean endLine() {
        int length = count - lineStart;
        if (length == 0) {
            write('\n');
            if (skip) count = eventStart;
            boolean finished = terminal && hasData && !skip;
            skip = terminal = hasData = false;
            eventStart = lineStart = count;
            return finished;
        }
        String prefix = new String(buf, lineStart, Math.min(96, length), StandardCharsets.UTF_8);
        if (lineStart == 0 && prefix.startsWith("\uFEFF")) prefix = prefix.substring(1);
        if (prefix.startsWith("event:")) {
            String name = prefix.substring(6).trim();
            skip = name.equals("intermediate") || name.equals("preview");
            terminal = name.equals("final") || name.equals("error");
        } else if (prefix.startsWith("data:")) {
            hasData = true;
            if (length <= 96 && prefix.substring(5).trim().equals("[DONE]")) terminal = true;
        }
        write('\n');
        lineStart = count;
        return false;
    }
}
