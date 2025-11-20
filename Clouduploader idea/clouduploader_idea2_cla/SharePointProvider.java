package clouduploader_idea2_cla;


import org.apache.http.entity.ContentType;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.entity.mime.content.InputStreamBody;
import org.json.JSONObject;
import com.adventnet.people.util.DataModelConstants;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class SharePointProvider extends CloudProvider {
    
    private static final String BASE_URL = "https://api.office365.com";
    private static final long MB_4 = 4 * 1024 * 1024;
    private static final long MB_5 = 5 * 1024 * 1024;
    
    private final String siteId;
    private final String driveId;
    private final String itemId;
    private final String fileName;
    
    public SharePointProvider(String zsoid, String zuid, JSONObject config) {
        super(zsoid, zuid, config);
        this.siteId = config.getString("sharepointSiteId");
        this.driveId = config.getString("sharepointDriveId");
        this.itemId = config.getString("folderId");
        this.fileName = config.getString("fileName");
    }
    
    @Override
    protected String getProviderName() {
        return "sharepoint";
    }
    
    @Override
    protected void preUploadValidation() throws Exception {
        if (siteId == null || driveId == null || itemId == null) {
            throw new Exception("siteId, driveId, and itemId are required for SharePoint");
        }
    }
    
    @Override
    protected long getNormalUploadLimit() {
        return MB_4;
    }
    
    @Override
    protected long getStreamUploadLimit() {
        return MB_4; // SharePoint doesn't have intermediate mode
    }
    
    @Override
    protected long getChunkSize() {
        return MB_5;
    }
    
    @Override
    protected JSONObject uploadNormal(CloudUploader.FileInfo file, InputStream stream) throws Exception {
        String url = BASE_URL + String.format(
            "/api/office365/v1/sites/%s/drives/%s/items/%s/upload",
            siteId, driveId, itemId
        );
        
        MultipartEntityBuilder builder = MultipartEntityBuilder.create()
            .addTextBody("zservice", DataModelConstants.ZPEOPLESERVICENAME)
            .addTextBody("response_type", "gadgets")
            .addPart("datafile", new InputStreamBody(stream, ContentType.APPLICATION_OCTET_STREAM, fileName));
        
        return executeRequest("PUT", url, builder);
    }
    
    @Override
    protected JSONObject uploadStream(CloudUploader.FileInfo file, InputStream stream) throws Exception {
        // SharePoint doesn't have separate stream mode, use chunked
        return uploadChunked(file, stream);
    }
    
    @Override
    protected JSONObject createUploadSession(CloudUploader.FileInfo file) throws Exception {
        String url = BASE_URL + String.format(
            "/api/office365/v1/sites/%s/drives/%s/items/%s/resumableupload?filename=%s&zservice=zpeople&ticket=%s",
            siteId, driveId, itemId, fileName, com.adventnet.iam.IAMUtil.getCurrentTicket()
        );
        
        String jsonBody = "{\"deferCommit\": true}";
        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        
        return executeStreamRequest("POST", url, new ByteArrayInputStream(bytes), bytes.length, headers);
    }
    
    @Override
    protected JSONObject uploadChunk(InputStream chunk, String range, long size, 
                                    JSONObject session) throws Exception {
        String uploadUrl = session.getJSONObject("content")
            .getJSONObject("response")
            .getString("uploadUrl");
        
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Range", range);
        
        return executeStreamRequest("PUT", uploadUrl, chunk, size, headers);
    }
    
    @Override
    protected JSONObject finalizeUpload(JSONObject session) throws Exception {
        String uploadUrl = session.getJSONObject("content")
            .getJSONObject("response")
            .getString("uploadUrl");
        
        return executeRequest("POST", uploadUrl, null);
    }
}