package clouduploader_idea2_cla;


import com.adventnet.iam.IAMUtil;
import com.adventnet.people.util.DataModelConstants;
import com.adventnet.people.util.PeopleUtil;
import com.zoho.people.v5.framework.files.ZFSUtil;
import com.zoho.zfs.DFileAPI;
import com.zoho.zfs.ZFileAPI;
import com.zoho.zp.server.common.ZPConnectionUtil;

import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.InputStreamEntity;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.entity.mime.content.ContentBody;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Base class for cloud providers. Handles common upload logic.
 */
public abstract class CloudProvider {
    
    protected static final Logger LOGGER = Logger.getLogger(CloudProvider.class.getName());
    
    protected final String zsoid;
    protected final String zuid;
    protected final JSONObject config;
    protected List<String> uploadedResourceIds = new ArrayList<>();
    
    public CloudProvider(String zsoid, String zuid, JSONObject config) {
        this.zsoid = zsoid;
        this.zuid = zuid;
        this.config = config;
    }
    
    /**
     * Main upload method - orchestrates the process
     */
    public JSONObject upload(List<CloudUploader.FileInfo> files) {
        JSONArray results = new JSONArray();
        
        try {
            preUploadValidation();
            
            for (CloudUploader.FileInfo file : files) {
                JSONObject fileResult = uploadFile(file);
                results.put(fileResult);
                
                if (fileResult.optString("status").equals("success")) {
                    String resourceId = fileResult.optString("resourceId");
                    if (resourceId != null) uploadedResourceIds.add(resourceId);
                }
            }
            
            return new JSONObject()
                .put("status", "success")
                .put("provider", getProviderName())
                .put("results", results);
                
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Upload failed", e);
            cleanup();
            return new JSONObject()
                .put("status", "failed")
                .put("provider", getProviderName())
                .put("error", e.getMessage())
                .put("results", results);
        }
    }
    
    /**
     * Upload a single file
     */
    private JSONObject uploadFile(CloudUploader.FileInfo file) {
        InputStream stream = null;
        try {
            // Resolve size and stream
            resolveFileInfo(file);
            
            long size = file.fileSize;
            LOGGER.log(Level.INFO, "{0}: Uploading {1} ({2} bytes)", 
                new Object[]{getProviderName(), file.fileName, size});
            
            // Choose upload method based on size
            JSONObject result;
            if (size <= getNormalUploadLimit()) {
                stream = getStream(file);
                result = uploadNormal(file, stream);
            } else if (size <= getStreamUploadLimit()) {
                stream = getStream(file);
                result = uploadStream(file, stream);
            } else {
                stream = getStream(file);
                result = uploadChunked(file, stream);
            }
            
            return new JSONObject()
                .put("status", "success")
                .put("fileName", file.fileName)
                .put("fileSize", size)
                .put("result", result)
                .put("resourceId", result.optString("resourceId"));
                
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "File upload failed: " + file.fileName, e);
            return new JSONObject()
                .put("status", "failed")
                .put("fileName", file.fileName)
                .put("error", e.getMessage());
        } finally {
            closeStream(stream);
        }
    }
    
    /**
     * Upload using chunks (for large files)
     */
    protected JSONObject uploadChunked(CloudUploader.FileInfo file, InputStream stream) throws Exception {
        long chunkSize = getChunkSize();
        long totalSize = file.fileSize;
        long uploadedBytes = 0;
        int chunkNum = 0;
        
        // Create session
        JSONObject session = createUploadSession(file);
        
        // Upload chunks
        while (uploadedBytes < totalSize) {
            long remaining = totalSize - uploadedBytes;
            long currentChunkSize = Math.min(chunkSize, remaining);
            
            BoundedInputStream chunkStream = new BoundedInputStream(stream, currentChunkSize);
            
            String range = String.format("bytes %d-%d/%d", 
                uploadedBytes, uploadedBytes + currentChunkSize - 1, totalSize);
            
            LOGGER.log(Level.INFO, "Uploading chunk {0}: {1}", new Object[]{++chunkNum, range});
            
            JSONObject chunkResult = uploadChunk(chunkStream, range, currentChunkSize, session);
            
            if (chunkResult.optInt("statusCode", 200) > 299) {
                throw new RuntimeException("Chunk upload failed: " + chunkResult);
            }
            
            uploadedBytes += currentChunkSize;
        }
        
        // Finalize
        return finalizeUpload(session);
    }
    
    // ===== FILE RESOLUTION =====
    
    private void resolveFileInfo(CloudUploader.FileInfo file) throws Exception {
        if (file.fileSize == null) {
            if (file.zfsFileId != null) {
                file.fileSize = ZFileAPI.getInstance().getFileSize(zsoid, Long.valueOf(file.zfsFileId));
            } else if (file.dfsFilePath != null) {
                file.fileSize = DFileAPI.getDFileDetails(
                    zsoid, 
                    DataModelConstants.ZFS_SERVICENAME,
                    PeopleUtil.trimAndEncodeZFSPath(file.dfsFilePath)
                ).getFileSize();
            } else {
                throw new RuntimeException("Cannot resolve file size");
            }
        }
    }
    
    private InputStream getStream(CloudUploader.FileInfo file) throws Exception {
        if (file.directStream != null) {
            return file.directStream;
        } else if (file.zfsFileId != null) {
            return ZFSUtil.getZFileIfExists(zsoid, Long.valueOf(file.zfsFileId));
        } else if (file.dfsFilePath != null) {
            return ZFSUtil.getDFileIfExists(zsoid, file.dfsFilePath);
        }
        throw new RuntimeException("No stream source available");
    }
    
    private void closeStream(InputStream stream) {
        if (stream != null) {
            try { stream.close(); } catch (Exception ignored) {}
        }
    }
    
    // ===== HTTP UTILITIES =====
    
    protected JSONObject executeRequest(String method, String url, 
                                       MultipartEntityBuilder multipart) throws Exception {
        HttpRequestBase request = ZPConnectionUtil.setMethodType(method, url);
        request.setHeader("ticket", IAMUtil.getCurrentTicket());
        
        if (multipart != null) {
            ((org.apache.http.client.methods.HttpEntityEnclosingRequestBase) request)
                .setEntity(multipart.build());
        }
        
        return ZPConnectionUtil.executeAndReturnResponseJSON(
            request,
            ZPConnectionUtil.getCloseableHTTPClient(10000, 50000, 10000, null, null)
        );
    }
    
    protected JSONObject executeStreamRequest(String method, String url, 
                                             InputStream stream, long size,
                                             Map<String, String> headers) throws Exception {
        HttpRequestBase request = ZPConnectionUtil.setMethodType(method, url);
        
        for (Map.Entry<String, String> header : headers.entrySet()) {
            request.setHeader(header.getKey(), header.getValue());
        }
        
        InputStreamEntity entity = new InputStreamEntity(stream, size, ContentType.APPLICATION_OCTET_STREAM);
        entity.setChunked(false);
        
        ((org.apache.http.client.methods.HttpEntityEnclosingRequestBase) request).setEntity(entity);
        
        return ZPConnectionUtil.executeAndReturnResponseJSON(
            request,
            ZPConnectionUtil.getCloseableHTTPClient(10000, 300000, 10000, null, null)
        );
    }
    
    // ===== ABSTRACT METHODS (Provider-specific) =====
    
    protected abstract String getProviderName();
    protected abstract void preUploadValidation() throws Exception;
    protected abstract long getNormalUploadLimit();
    protected abstract long getStreamUploadLimit();
    protected abstract long getChunkSize();
    
    protected abstract JSONObject uploadNormal(CloudUploader.FileInfo file, InputStream stream) throws Exception;
    protected abstract JSONObject uploadStream(CloudUploader.FileInfo file, InputStream stream) throws Exception;
    protected abstract JSONObject createUploadSession(CloudUploader.FileInfo file) throws Exception;
    protected abstract JSONObject uploadChunk(InputStream chunk, String range, long size, JSONObject session) throws Exception;
    protected abstract JSONObject finalizeUpload(JSONObject session) throws Exception;
    
    protected void cleanup() {
        // Override if cleanup needed
    }
    
    // ===== BOUNDED INPUT STREAM =====
    
    protected static class BoundedInputStream extends InputStream {
        private final InputStream source;
        private final long maxBytes;
        private long bytesRead = 0;
        
        public BoundedInputStream(InputStream source, long maxBytes) {
            this.source = source;
            this.maxBytes = maxBytes;
        }
        
        @Override
        public int read() throws java.io.IOException {
            if (bytesRead >= maxBytes) return -1;
            int result = source.read();
            if (result != -1) bytesRead++;
            return result;
        }
        
        @Override
        public int read(byte[] b, int off, int len) throws java.io.IOException {
            if (bytesRead >= maxBytes) return -1;
            long remaining = maxBytes - bytesRead;
            int toRead = (int) Math.min(len, remaining);
            if (toRead <= 0) return -1;
            
            int actuallyRead = source.read(b, off, toRead);
            if (actuallyRead > 0) bytesRead += actuallyRead;
            return actuallyRead;
        }
        
        @Override
        public void close() {
            // Don't close source stream
        }
    }
}