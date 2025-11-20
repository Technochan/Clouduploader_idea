package clouduploader_idea2_cla;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Main cloud uploader service. Single entry point for all uploads.
 * 
 * Usage:
 *   CloudUploader uploader = new CloudUploader(zsoid, zuid);
 *   JSONObject result = uploader.upload(uploadConfig);
 */
public class CloudUploader {
    
    private static final Logger LOGGER = Logger.getLogger(CloudUploader.class.getName());
    private static final Map<String, Class<? extends CloudProvider>> PROVIDERS = new HashMap<>();
    
    static {
        PROVIDERS.put("workdrive", WorkDriveProvider.class);
        PROVIDERS.put("sharepoint", SharePointProvider.class);
        // Add more: PROVIDERS.put("onedrive", OneDriveProvider.class);
    }
    
    private final String zsoid;
    private final String zuid;
    
    public CloudUploader(String zsoid, String zuid) {
        this.zsoid = zsoid;
        this.zuid = zuid;
    }
    
    /**
     * Upload files to cloud storage
     * 
     * @param config Upload configuration (see UploadConfig for structure)
     * @return JSON response with status and results
     */
    public JSONObject upload(UploadConfig config) {
        try {
            // Validate
            validateConfig(config);
            
            // Get provider
            CloudProvider provider = createProvider(config.provider, config.providerConfig);
            
            // Execute upload
            return provider.upload(config.files);
            
        } catch (ValidationException e) {
            return errorResponse("VALIDATION_ERROR", e.getMessage());
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Upload failed", e);
            return errorResponse("UPLOAD_FAILED", e.getMessage());
        }
    }
    
    private CloudProvider createProvider(String providerName, JSONObject providerConfig) throws Exception {
        Class<? extends CloudProvider> providerClass = PROVIDERS.get(providerName.toLowerCase());
        if (providerClass == null) {
            throw new ValidationException("Unsupported provider: " + providerName);
        }
        return providerClass
            .getConstructor(String.class, String.class, JSONObject.class)
            .newInstance(zsoid, zuid, providerConfig);
    }
    
    private void validateConfig(UploadConfig config) throws ValidationException {
        if (config.provider == null || config.provider.isEmpty()) {
            throw new ValidationException("Provider is required");
        }
        if (config.files == null || config.files.isEmpty()) {
            throw new ValidationException("No files to upload");
        }
        for (FileInfo file : config.files) {
            if (!file.fileName.contains(".")) {
                throw new ValidationException("File must have extension: " + file.fileName);
            }
        }
    }
    
    private JSONObject errorResponse(String code, String message) {
        return new JSONObject()
            .put("status", "failed")
            .put("errorCode", code)
            .put("errorMessage", message);
    }
    
    /**
     * Upload configuration - simple data holder
     */
    public static class UploadConfig {
        public String provider;
        public JSONObject providerConfig;
        public List<FileInfo> files;
        
        public UploadConfig(String provider, JSONObject providerConfig) {
            this.provider = provider;
            this.providerConfig = providerConfig;
            this.files = new ArrayList<>();
        }
        
        public UploadConfig addFile(FileInfo file) {
            this.files.add(file);
            return this;
        }
    }
    
    /**
     * File information - supports ZFS, DFS, or direct stream
     */
    public static class FileInfo {
        public String fileName;
        public Long fileSize;
        
        // Source: one of these will be set
        public String zfsFileId;
        public String dfsFilePath;
        public InputStream directStream;
        
        public static FileInfo fromZFS(String fileId, String fileName) {
            FileInfo info = new FileInfo();
            info.zfsFileId = fileId;
            info.fileName = fileName;
            return info;
        }
        
        public static FileInfo fromDFS(String filePath, String fileName) {
            FileInfo info = new FileInfo();
            info.dfsFilePath = filePath;
            info.fileName = fileName;
            return info;
        }
        
        public static FileInfo fromStream(InputStream stream, String fileName, long fileSize) {
            FileInfo info = new FileInfo();
            info.directStream = stream;
            info.fileName = fileName;
            info.fileSize = fileSize;
            return info;
        }
    }
    
    static class ValidationException extends Exception {
        public ValidationException(String message) {
            super(message);
        }
    }
}