package Claud idea;


import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Abstract strategy defining the upload workflow.
 * Uses Template Method pattern for common flow with provider-specific implementations.
 */
public abstract class UploadStrategy {
    
    protected static final Logger LOGGER = Logger.getLogger(UploadStrategy.class.getName());
    
    protected final String zsoid;
    protected final String zuid;
    protected final CloudUploadRequest request;
    protected final FileStreamManager streamManager;
    
    protected List<String> uploadedResourceIds = new ArrayList<>();
    
    public UploadStrategy(String zsoid, String zuid, CloudUploadRequest request) {
        this.zsoid = zsoid;
        this.zuid = zuid;
        this.request = request;
        this.streamManager = new FileStreamManager(zsoid, zuid);
    }
    
    /**
     * Main execution method - Template Method pattern
     */
    public final JSONObject execute() {
        JSONObject result = new JSONObject();
        JSONArray uploadResults = new JSONArray();
        
        try {
            // Pre-upload validation
            preUploadValidation();
            
            // Process each file
            for (FileMetadata file : request.getFiles()) {
                JSONObject fileResult = processFile(file);
                uploadResults.put(fileResult);
                
                // Track uploaded resources for cleanup
                if (fileResult.optString("status").equals("success")) {
                    String resourceId = fileResult.optString("resourceId");
                    if (resourceId != null) {
                        uploadedResourceIds.add(resourceId);
                    }
                }
            }
            
            result.put("status", "success");
            result.put("provider", getProviderName());
            result.put("results", uploadResults);
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Upload execution failed", e);
            
            // Cleanup on failure
            try {
                cleanup();
            } catch (Exception cleanupEx) {
                LOGGER.log(Level.WARNING, "Cleanup failed", cleanupEx);
            }
            
            result.put("status", "failed");
            result.put("error", e.getMessage());
            result.put("provider", getProviderName());
        }
        
        return result;
    }
    
    /**
     * Process a single file upload
     */
    private JSONObject processFile(FileMetadata file) {
        JSONObject fileResult = new JSONObject();
        InputStream stream = null;
        
        try {
            // Resolve file size and stream
            streamManager.resolveMetadata(file);
            
            long fileSize = file.getFileSize();
            UploadMode mode = determineUploadMode(fileSize);
            
            LOGGER.log(Level.INFO, "Uploading file: {0}, size: {1}, mode: {2}", 
                new Object[]{file.getFileName(), fileSize, mode});
            
            stream = streamManager.getStream(file);
            
            JSONObject uploadResult;
            switch (mode) {
                case NORMAL:
                    uploadResult = uploadNormal(file, stream);
                    break;
                case STREAM:
                    uploadResult = uploadStream(file, stream);
                    break;
                case CHUNKED:
                    uploadResult = uploadChunked(file, stream);
                    break;
                default:
                    throw new IllegalStateException("Unknown upload mode: " + mode);
            }
            
            fileResult.put("status", "success");
            fileResult.put("fileName", file.getFileName());
            fileResult.put("uploadMode", mode.name());
            fileResult.put("result", uploadResult);
            
            // Extract resource ID if available
            if (uploadResult.has("resourceId")) {
                fileResult.put("resourceId", uploadResult.getString("resourceId"));
            }
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "File upload failed: " + file.getFileName(), e);
            fileResult.put("status", "failed");
            fileResult.put("fileName", file.getFileName());
            fileResult.put("error", e.getMessage());
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Failed to close stream", e);
                }
            }
        }
        
        return fileResult;
    }
    
    // Abstract methods for provider-specific implementations
    protected abstract String getProviderName();
    protected abstract void preUploadValidation() throws Exception;
    protected abstract UploadMode determineUploadMode(long fileSize);
    protected abstract JSONObject uploadNormal(FileMetadata file, InputStream stream) throws Exception;
    protected abstract JSONObject uploadStream(FileMetadata file, InputStream stream) throws Exception;
    protected abstract JSONObject uploadChunked(FileMetadata file, InputStream stream) throws Exception;
    protected abstract void cleanup() throws Exception;
    
    protected enum UploadMode {
        NORMAL, STREAM, CHUNKED
    }
}