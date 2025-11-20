package Claud idea;


import java.util.HashMap;
import java.util.Map;
import java.util.function.TriFunction;

/**
 * Registry for cloud provider strategies.
 * Allows easy addition of new providers.
 */
public class ProviderRegistry {
    
    private final Map<String, TriFunction<String, String, CloudUploadRequest, UploadStrategy>> providers;
    
    public ProviderRegistry() {
        this.providers = new HashMap<>();
        registerDefaultProviders();
    }
    
    private void registerDefaultProviders() {
        register("workdrive", WorkDriveUploadStrategy::new);
        register("sharepoint", SharePointUploadStrategy::new);
        // register("onedrive", OneDriveUploadStrategy::new);
        // register("gdrive", GDriveUploadStrategy::new);
    }
    
    public void register(String provider, 
                        TriFunction<String, String, CloudUploadRequest, UploadStrategy> factory) {
        providers.put(provider.toLowerCase(), factory);
    }
    
    public boolean isSupported(String provider) {
        return providers.containsKey(provider.toLowerCase());
    }
    
    public UploadStrategy getStrategy(String provider, String zsoid, String zuid, 
                                     CloudUploadRequest request) {
        TriFunction<String, String, CloudUploadRequest, UploadStrategy> factory = 
            providers.get(provider.toLowerCase());
        
        if (factory == null) {
            throw new IllegalArgumentException("Unsupported provider: " + provider);
        }
        
        return factory.apply(zsoid, zuid, request);
    }
}
