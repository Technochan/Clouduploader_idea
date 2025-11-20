package Claud idea;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable request object built using builder pattern.
 * Contains all information needed for cloud upload.
 */
public class CloudUploadRequest {
    
    private final String provider;
    private final Map<String, String> providerMetadata;
    private final List<FileMetadata> files;
    
    private CloudUploadRequest(Builder builder) {
        this.provider = builder.provider;
        this.providerMetadata = new HashMap<>(builder.providerMetadata);
        this.files = new ArrayList<>(builder.files);
    }
    
    public static Builder builder() {
        return new Builder();
    }
    
    public String getProvider() { return provider; }
    public Map<String, String> getProviderMetadata() { return new HashMap<>(providerMetadata); }
    public List<FileMetadata> getFiles() { return new ArrayList<>(files); }
    
    public String getMetadata(String key) {
        return providerMetadata.get(key);
    }
    
    public static class Builder {
        private String provider;
        private Map<String, String> providerMetadata = new HashMap<>();
        private List<FileMetadata> files = new ArrayList<>();
        
        public Builder provider(String provider) {
            this.provider = provider;
            return this;
        }
        
        public Builder folderId(String folderId) {
            this.providerMetadata.put("folderId", folderId);
            return this;
        }
        
        public Builder fileName(String fileName) {
            this.providerMetadata.put("fileName", fileName);
            return this;
        }
        
        public Builder metadata(String key, String value) {
            this.providerMetadata.put(key, value);
            return this;
        }
        
        public Builder addFile(FileMetadata file) {
            this.files.add(file);
            return this;
        }
        
        public CloudUploadRequest build() {
            if (provider == null) {
                throw new IllegalStateException("Provider is required");
            }
            return new CloudUploadRequest(this);
        }
    }
}