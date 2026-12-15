package app.naipocket.local;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class RelayEventStreamTest {
    private static final String FINAL = "event: final\ndata: {\"image\":\"fixture\"}\n\n";
    public static void main(String[] args) throws Exception {
        String stream = "\uFEFFevent: intermediate\ndata: preview\n\n" + FINAL + "more bytes";
        for (String eol : new String[]{"\r", "\n", "\r\n"}) {
            byte[] input = stream.replace("\n", eol).getBytes(StandardCharsets.UTF_8);
            for (int split = 0; split <= input.length; split++) {
                RelayEventStream out = new RelayEventStream();
                if (!out.accept(input, split) && !out.accept(Arrays.copyOfRange(input, split, input.length), input.length - split))
                    throw new AssertionError("Final event waited for EOF");
                if (!FINAL.equals(out.toString("UTF-8"))) throw new AssertionError("Bad split at " + split);
            }
        }
        RelayEventStream out = new RelayEventStream();
        byte[] preview = ("event: preview\ndata: " + "a".repeat(512 * 1024) + "\n\n").getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < 80; i++) {
            if (out.accept(preview, preview.length) || out.size() != 0) throw new AssertionError("Retained preview");
        }
        for (String frame : new String[]{"event: error\ndata: 服务繁忙\n\n", "data: [DONE]\n\n"}) {
            byte[] input = frame.getBytes(StandardCharsets.UTF_8);
            out = new RelayEventStream();
            if (!out.accept(input, input.length) || !Arrays.equals(input, out.toByteArray())) throw new AssertionError(frame);
        }
        for (int magic : new int[]{0x89, 0xff, 0x1f, 'P', 'R'}) {
            byte[] raw = {(byte)magic, 13, 10, 1, 2, 3};
            out = new RelayEventStream();
            if (out.accept(raw, raw.length) || !Arrays.equals(raw, out.toByteArray())) throw new AssertionError("Modified binary");
        }
        System.out.println("Relay SSE: split/CRLF, 80 previews, terminal events and binary fallback passed");
    }
}
