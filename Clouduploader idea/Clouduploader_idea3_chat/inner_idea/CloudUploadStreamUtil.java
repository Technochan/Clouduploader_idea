package Clouduploader_idea3_chat.inner_idea;

package com.zoho.zp.server.integration.gadgets.clouduploader;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.logging.Logger;

import org.json.JSONObject;

/**
 * Utility to read chunks from InputStream without loading the full file into memory.
 * Also includes helpers to re-open streams when retrying from source (DFS/ZFS/filePath).
 */
public class CloudUploadStreamUtil {

    private static final Logger LOGGER = Logger.getLogger(CloudUploadStreamUtil.class.getName());

    /**
     * Resolve an InputStream for a single fileInfo object.
     * Delegates to CloudUploaderMeta resolution if stream is absent.
     */
    public static InputStream resolveStream(CloudUploaderMeta meta, JSONObject fileInfo) throws Exception {
        // if already present use it
        if (fileInfo.has("fileInputStream")) {
            Object obj = fileInfo.get("fileInputStream");
            if (obj instanceof InputStream) {
                return (InputStream) obj;
            }
        }

        // else ask meta to resolve
        meta.resolveFileInfoStream(fileInfo);
        return (InputStream) fileInfo.get("fileInputStream");
    }

    /**
     * Read next chunk into a byte[].
     * Returns null when EOF reached.
     * This method will read up to chunkSize bytes.
     */
    public static byte[] nextChunkBytes(InputStream is, int chunkSize) throws Exception {
        byte[] buffer = new byte[chunkSize];
        int totalRead = 0;
        while (totalRead < chunkSize) {
            int read = is.read(buffer, totalRead, chunkSize - totalRead);
            if (read == -1) break;
            totalRead += read;
        }
        if (totalRead == 0) return null;
        if (totalRead == chunkSize) return buffer;
        // trim
        byte[] trimmed = new byte[totalRead];
        System.arraycopy(buffer, 0, trimmed, 0, totalRead);
        return trimmed;
    }

    /**
     * If caller needs an InputStream from a byte array chunk.
     */
    public static InputStream chunkToStream(byte[] chunk) {
        return new ByteArrayInputStream(chunk);
    }

    /**
     * Re-open stream for the given fileInfo. Useful when you must restart streaming from offset 0
     * (e.g. provider-level retry that requires re-reading file).
     * This uses the same meta helpers as CloudUploaderMeta (ZFS/DFS/filePath).
     */
    public static InputStream reopenStream(CloudUploaderMeta meta, JSONObject fileInfo) throws Exception {
        // clear already stored stream (if any)
        if (fileInfo.has("fileInputStream")) {
            try {
                ((InputStream) fileInfo.get("fileInputStream")).close();
            } catch (Exception ignored) {}
            fileInfo.remove("fileInputStream");
        }
        meta.resolveFileInfoStream(fileInfo);
        return (InputStream) fileInfo.get("fileInputStream");
    }
}
