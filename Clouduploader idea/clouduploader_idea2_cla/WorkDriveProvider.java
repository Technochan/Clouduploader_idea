package clouduploader_idea2_cla;


import org.apache.http.entity.ContentType;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.entity.mime.content.InputStreamBody;
import org.json.JSONObject;
import com.adventnet.people.util.DataModelConstants;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class WorkDriveProvider extends CloudProvider {
    
    private static final String BASE_URL = "https://workdrive.zoho.com";
    private static final long MB_250 = 250 * 1024 * 1024;
    private static final long GB_1 = 1024 * 1024 * 1024;
    private static final long MB_5 = 5 * 1024 * 1024;
    
    private final String folderId;
    private final String fileName;
    
    public WorkDriveProvider(String zsoid, String zuid, JSONObject config) {
        super(zsoid, zuid, config);
        this.folderId = config.getString("folderId");
        this.fileName = config.getString("fileName");
    }
    
    @Override
    protected String getProviderName() {
        return "workdrive";
    }
    
    @Override
    protected void preUploadValidation() throws Exception {
        if (folderId == null || folderId.isEmpty()) {
            throw new Exception("folderId is required for WorkDrive");
        }
    }
    
    @Override
    protected long getNormalUploadLimit() {
        return MB_250;
    }
    
    @Override
    protected long getStreamUploadLimit() {
        return GB_1;
    }
    
    @Override
    protected long getChunkSize() {
        return MB_5;
    }
    
    @Override
    protected JSONObject uploadNormal(CloudUploader.FileInfo file, InputStream stream) throws Exception {
        String url = BASE_URL + "/api/zoho/v1/workdrive/folders/" + folderId + "/file";
        
        MultipartEntityBuilder builder = MultipartEntityBuilder.create()
            .addTextBody("zservice", DataModelConstants.ZPEOPLESERVICENAME)
            .addTextBody("fileName", file.fileName)
            .addTextBody("folderId", folderId)
            .addTextBody("response_type", "gadgets")
            .addPart("datafile", new InputStreamBody(stream, ContentType.APPLICATION_OCTET_STREAM, file.fileName));
        
        return executeRequest("POST", url, builder);
    }
    
    @Override
    protected JSONObject uploadStream(CloudUploader.FileInfo file, InputStream stream) throws Exception {
        String url = BASE_URL + "/workdrive-api/v1/stream/upload";
        
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Zoho-ticket " + com.adventnet.iam.IAMUtil.getCurrentTicket());
        headers.put("x-filename", file.fileName);
        headers.put("x-parent_id", folderId);
        headers.put("x-streammode", "1");
        
        return executeStreamRequest("POST", url, stream, file.fileSize, headers);
    }
    
    @Override
    protected JSONObject createUploadSession(CloudUploader.FileInfo file) throws Exception {
        String url = BASE_URL + "/api/v1/uploadsession/create";
        
        MultipartEntityBuilder builder = MultipartEntityBuilder.create()
            .addTextBody("size", file.fileSize.toString())
            .addTextBody("parent_id", folderId)
            .addTextBody("file_name", file.fileName)
            .addTextBody("name_conflict", "rename");
        
        return executeRequest("POST", url, builder);
    }
    
    @Override
    protected JSONObject uploadChunk(InputStream chunk, String range, long size, 
                                    JSONObject session) throws Exception {
        String url = BASE_URL + "/workdrive-api/v1/stream/upload";
        String uploadId = session.getString("upload_id");
        
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Zoho-ticket " + com.adventnet.iam.IAMUtil.getCurrentTicket());
        headers.put("upload-id", uploadId);
        headers.put("Content-Range", range);
        headers.put("x-streammode", "1");
        
        return executeStreamRequest("POST", url, chunk, size, headers);
    }
    
    @Override
    protected JSONObject finalizeUpload(JSONObject session) throws Exception {
        String url = BASE_URL + "/api/v1/uploadsession/commit";
        String uploadId = session.getString("upload_id");
        
        MultipartEntityBuilder builder = MultipartEntityBuilder.create()
            .addTextBody("upload_id", uploadId)
            .addTextBody("parent_id", folderId)
            .addTextBody("file_name", fileName)
            .addTextBody("name_conflict", "rename");
        
        return executeRequest("POST", url, builder);
    }
}
