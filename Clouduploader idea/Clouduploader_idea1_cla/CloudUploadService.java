package Claud idea;

import org.json.JSONObject;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Main service class for cloud upload operations.
 * Orchestrates the entire upload workflow with proper validation and error handling.
 * 
 * Usage:
 * CloudUploadService service = new CloudUploadService(zsoid, zuid);
 * CloudUploadRequest request = CloudUploadRequest.builder()
 *     .provider("workdrive")
 *     .folderId("123")
 *     .fileName("test.pdf")
 *     .addFile(fileMetadata)
 *     .build();
 * JSONObject result = service.upload(request);
 */
public class CloudUploadService {
    
    private static final Logger LOGGER = Logger.getLogger(CloudUploadService.class.getName());
    
    private final String zsoid;
    private final String zuid;
    private final ProviderRegistry providerRegistry;
    
    public CloudUploadService(String zsoid, String zuid) {
        this.zsoid = zsoid;
        this.zuid = zuid;
        this.providerRegistry = new ProviderRegistry();
    }
    
    /**
     * Main upload method - orchestrates the entire process
     */
    public JSONObject upload(CloudUploadRequest request) {
        ValidationResult validation = validateRequest(request);
        if (!validation.isValid()) {
            return createErrorResponse("VALIDATION_FAILED", validation.getErrors());
        }
        
        UploadStrategy strategy = providerRegistry.getStrategy(
            request.getProvider(), 
            zsoid, 
            zuid, 
            request
        );
        
        try {
            return strategy.execute();
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Upload failed for provider: " + request.getProvider(), e);
            return createErrorResponse("UPLOAD_FAILED", e.getMessage());
        }
    }
    
    /**
     * Validates the upload request before execution
     */
    private ValidationResult validateRequest(CloudUploadRequest request) {
        ValidationResult result = new ValidationResult();
        
        // Provider validation
        if (!providerRegistry.isSupported(request.getProvider())) {
            result.addError("UNSUPPORTED_PROVIDER", "Provider not supported: " + request.getProvider());
        }
        
        // File validation
        if (request.getFiles().isEmpty()) {
            result.addError("NO_FILES", "No files provided for upload");
        }
        
        for (FileMetadata file : request.getFiles()) {
            // Extension validation
            if (!hasValidExtension(file.getFileName())) {
                result.addError("INVALID_EXTENSION", "Invalid file extension: " + file.getFileName());
            }
            
            // Size validation (if available)
            if (file.getFileSize() != null && file.getFileSize() <= 0) {
                result.addError("INVALID_SIZE", "Invalid file size: " + file.getFileSize());
            }
        }
        
        return result;
    }
    
    private boolean hasValidExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return false;
        }
        String ext = fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
        // Add your extension whitelist/blacklist logic here
        return !ext.isEmpty();
    }
    
    private JSONObject createErrorResponse(String errorCode, Object details) {
        JSONObject response = new JSONObject();
        response.put("status", "failed");
        response.put("errorCode", errorCode);
        response.put("errorDetails", details);
        return response;
    }
}