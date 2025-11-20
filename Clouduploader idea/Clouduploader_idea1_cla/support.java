package Claud idea;

public class support {
    


    protected void preUploadValidation() throws Exception {
        // Check storage quota
        long totalSize = request.getFiles().stream()
            .mapToLong(f -> f.getFileSize() != null ? f.getFileSize() : 0)
            .sum();
        
        long availableSpace = checkAvailableStorage();
        if (totalSize > availableSpace) {
            throw new InsufficientStorageException(
                "Required: " + totalSize + ", Available: " + availableSpace
            );
        }
    }
    
    protected abstract long checkAvailableStorage() throws Exception;






}

class WorkDriveUploadStrategy extends UploadStrategy {
    
    private static final long NORMAL_LIMIT = 250 * 1024 * 1024; // 250MB
    private static final long STREAM_LIMIT = 1024 * 1024 * 1024; // 1GB
    
    @Override
    protected String getProviderName() {
        return "workdrive";
    }
    
    @Override
    protected void preUploadValidation() throws Exception {
        // WorkDrive-specific validation
        String folderId = request.getMetadata("folderId");
        if (folderId == null) {
            throw new ValidationException("folderId is required");
        }
    }
    
    @Override
    protected UploadMode determineUploadMode(long fileSize) {
        if (fileSize <= NORMAL_LIMIT) return UploadMode.NORMAL;
        if (fileSize <= STREAM_LIMIT) return UploadMode.STREAM;
        return UploadMode.CHUNKED;
    }
    
    @Override
    protected JSONObject uploadNormal(FileMetadata file, InputStream stream) {
        // Your existing normal upload logic
    }
    
    @Override
    protected void cleanup() throws Exception {
        // Delete uploaded resources if any
        for (String resourceId : uploadedResourceIds) {
            deleteResource(resourceId);
        }
    }
}
