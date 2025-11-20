package Claud idea;


import org.json.JSONObject;
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles chunked upload logic with proper stream management.
 * Uses BoundedInputStream to read only required bytes per chunk.
 */
public class ChunkedUploadExecutor {
    
    private static final Logger LOGGER = Logger.getLogger(ChunkedUploadExecutor.class.getName());
    
    private final long chunkSize;
    private final ChunkUploadCallback callback;
    
    public ChunkedUploadExecutor(long chunkSize, ChunkUploadCallback callback) {
        this.chunkSize = chunkSize;
        this.callback = callback;
    }
    
    /**
     * Executes chunked upload
     */
    public JSONObject execute(FileMetadata file, InputStream sourceStream) throws Exception {
        long totalSize = file.getFileSize();
        long uploadedBytes = 0;
        int chunkNumber = 0;
        
        LOGGER.log(Level.INFO, "Starting chunked upload: totalSize={0}, chunkSize={1}", 
            new Object[]{totalSize, chunkSize});
        
        while (uploadedBytes < totalSize) {
            chunkNumber++;
            long remainingBytes = totalSize - uploadedBytes;
            long currentChunkSize = Math.min(chunkSize, remainingBytes);
            
            BoundedInputStream chunkStream = new BoundedInputStream(sourceStream, currentChunkSize);
            
            ChunkMetadata chunkMeta = new ChunkMetadata(
                chunkNumber,
                uploadedBytes,
                uploadedBytes + currentChunkSize - 1,
                currentChunkSize,
                totalSize
            );
            
            LOGGER.log(Level.INFO, "Uploading chunk {0}: range {1}-{2}/{3}", 
                new Object[]{chunkNumber, chunkMeta.startByte, chunkMeta.endByte, totalSize});
            
            JSONObject chunkResult = callback.uploadChunk(chunkStream, chunkMeta, file);
            
            uploadedBytes += currentChunkSize;
            
            // Check for errors
            if (chunkResult.has("error") || 
                (chunkResult.has("statusCode") && chunkResult.getInt("statusCode") > 299)) {
                throw new RuntimeException("Chunk upload failed: " + chunkResult.toString());
            }
        }
        
        LOGGER.log(Level.INFO, "Chunked upload completed: {0} chunks, {1} bytes", 
            new Object[]{chunkNumber, uploadedBytes});
        
        return callback.finalizeUpload(file);
    }
    
    /**
     * Callback interface for provider-specific chunk upload
     */
    public interface ChunkUploadCallback {
        JSONObject uploadChunk(InputStream chunkStream, ChunkMetadata metadata, FileMetadata file) throws Exception;
        JSONObject finalizeUpload(FileMetadata file) throws Exception;
    }
    
    /**
     * Metadata for a single chunk
     */
    public static class ChunkMetadata {
        public final int chunkNumber;
        public final long startByte;
        public final long endByte;
        public final long chunkSize;
        public final long totalSize;
        
        public ChunkMetadata(int chunkNumber, long startByte, long endByte, 
                           long chunkSize, long totalSize) {
            this.chunkNumber = chunkNumber;
            this.startByte = startByte;
            this.endByte = endByte;
            this.chunkSize = chunkSize;
            this.totalSize = totalSize;
        }
        
        public String getContentRange() {
            return "bytes " + startByte + "-" + endByte + "/" + totalSize;
        }
    }
    
    /**
     * Stream wrapper that reads only specified number of bytes
     */
    public static class BoundedInputStream extends InputStream {
        private final InputStream source;
        private final long maxBytes;
        private long bytesRead = 0;
        
        public BoundedInputStream(InputStream source, long maxBytes) {
            this.source = source;
            this.maxBytes = maxBytes;
        }
        
        @Override
        public int read() throws java.io.IOException {
            if (bytesRead >= maxBytes) {
                return -1;
            }
            int result = source.read();
            if (result != -1) {
                bytesRead++;
            }
            return result;
        }
        
        @Override
        public int read(byte[] b, int off, int len) throws java.io.IOException {
            if (bytesRead >= maxBytes) {
                return -1;
            }
            long remaining = maxBytes - bytesRead;
            int toRead = (int) Math.min(len, remaining);
            
            if (toRead <= 0) {
                return -1;
            }
            
            int actuallyRead = source.read(b, off, toRead);
            if (actuallyRead > 0) {
                bytesRead += actuallyRead;
            }
            return actuallyRead;
        }
        
        @Override
        public void close() throws java.io.IOException {
            // Don't close source - it's managed by caller
        }
        
        public long getBytesRead() {
            return bytesRead;
        }
    }
}

// ======