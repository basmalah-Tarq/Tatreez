package tatreez.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import tatreez.core.Model.Block;
import tatreez.core.Model.BlockResult;
import tatreez.core.Model.Tally;
import tatreez.core.Model.Task;

/**
 * The actual work on one block of a file. It has no shared state, so any number of
 * threads can call it at the same time without locks.
 */
public final class FileProcessor {
    private FileProcessor() {}

    /** Read buffer per thread: 1 MB. */
    private static final int BUFFER = 1 << 20;

    public static BlockResult process(Block block, Task task) throws IOException {
        return task == Task.COUNT ? count(block) : sha256(block);
    }

    /**
     * Counts lines, words and characters in the block.
     * A word is a run of non-whitespace bytes. Characters are UTF-8 characters without line breaks.
     * A word that crosses a block border is counted once, by the block where it starts.
     */
    static BlockResult count(Block block) throws IOException {
        long lines = 0, words = 0, chars = 0, done = 0;
        byte last = '\n';
        try (FileChannel ch = FileChannel.open(block.file(), StandardOpenOption.READ)) {
            boolean inWord = false;
            if (block.start() > 0) {                       // look at the byte before the block
                ByteBuffer one = ByteBuffer.allocate(1);
                ch.read(one, block.start() - 1);
                inWord = !isSpace(one.get(0));
            }
            ByteBuffer buf = ByteBuffer.allocate(BUFFER);
            byte[] a = buf.array();
            while (done < block.length()) {
                buf.clear();
                buf.limit((int) Math.min(BUFFER, block.length() - done));
                int n = ch.read(buf, block.start() + done);
                if (n <= 0) break;
                for (int i = 0; i < n; i++) {
                    byte b = a[i];
                    if (b == '\n') { lines++; inWord = false; }
                    else if (b == '\r') { inWord = false; }
                    else {
                        if ((b & 0xC0) != 0x80) chars++;   // skip UTF-8 continuation bytes
                        if (b == ' ' || b == '\t') inWord = false;
                        else if (!inWord) { words++; inWord = true; }
                    }
                }
                last = a[n - 1];
                done += n;
            }
        }
        if (block.endsFile() && done > 0 && last != '\n') lines++;   // last line without a line break
        return new BlockResult(block, new Tally(done, lines, words, chars), null, Thread.currentThread().getName());
    }

    /** SHA-256 of the block. For a whole-file block this is the SHA-256 of the file. */
    static BlockResult sha256(Block block) throws IOException {
        MessageDigest md;
        try { md = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        long done = 0;
        try (FileChannel ch = FileChannel.open(block.file(), StandardOpenOption.READ)) {
            ByteBuffer buf = ByteBuffer.allocate(BUFFER);
            while (done < block.length()) {
                buf.clear();
                buf.limit((int) Math.min(BUFFER, block.length() - done));
                int n = ch.read(buf, block.start() + done);
                if (n <= 0) break;
                md.update(buf.array(), 0, n);
                done += n;
            }
        }
        return new BlockResult(block, new Tally(done, 0, 0, 0), HexFormat.of().formatHex(md.digest()),
                Thread.currentThread().getName());
    }

    private static boolean isSpace(byte b) { return b == ' ' || b == '\t' || b == '\n' || b == '\r'; }
}
