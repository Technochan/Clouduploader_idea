package Clouduploader_idea3_chat;
package com.zoho.zp.server.integration.gadgets.clouduploader;

import java.io.InputStream;
import org.json.JSONObject;

public class WorkDriveCloudProvider extends AbstractCloudProvider {

    private final String wdFolderId;
    private final String wdTeamId;
    private final String wdFileName;

    public WorkDriveCloudProvider(String zsoid, String zuid, CloudUploaderMeta meta) {
        super(zsoid, zuid, meta);

        JSONObject info = meta.getUploaderServiceInfo();
        this.wdFolderId = info.optString("folderId", null);
        this.wdTeamId   = info.optString("teamId", null);
        this.wdFileName = info.optString("fileName", null);
    }

    @Override
    protected boolean supportsChunkUpload() {
        return true;
    }

    @Override
    protected int getChunkSize() {
        return 5 * 1024 * 1024; // 5MB
    }

    @Override
    public JSONObject upload() throws Exception {

        JSONObject fileObj = meta.getUploaderFilesInfo().get(0);
        long fileSize = fileObj.getLong("fileSize");
        InputStream is = CloudUploadStreamUtil.resolveStream(fileObj);

        if (fileSize <= getChunkSize()) {
            return simpleUpload(fileObj, is);
        } else {
            return chunkUpload(fileObj, is, fileSize);
        }
    }

    private JSONObject simpleUpload(JSONObject fileObj, InputStream is) throws Exception {

        JSONObject req = new JSONObject()
            .put("teamId", wdTeamId)
            .put("folderId", wdFolderId)
            .put("fileName", wdFileName);

        // WorkDrive simple upload API call
        JSONObject resp = WorkDriveAPI.simpleUpload(req, is);

        meta.setUploaderResponse(resp);
        return resp;
    }

    private JSONObject chunkUpload(JSONObject fileObj, InputStream is, long fileSize) throws Exception {

        // 1. Create upload session
        JSONObject session = WorkDriveAPI.createUploadSession(wdTeamId, wdFolderId, wdFileName, fileSize);
        String sessionId = session.getString("sessionId");

        int chunkSize = getChunkSize();
        long offset = 0;

        byte[] chunkBytes;
        while ((chunkBytes = CloudUploadStreamUtil.nextChunk(is, chunkSize)) != null) {

            boolean ok = WorkDriveAPI.uploadChunk(sessionId, offset, chunkBytes);

            if (!ok) {
                // retry 1 time
                ok = WorkDriveAPI.uploadChunk(sessionId, offset, chunkBytes);
                if (!ok)
                    throw new RuntimeException("WorkDrive chunk upload failed at offset " + offset);
            }

            offset += chunkBytes.length;
        }

        // 3. Finish upload
        JSONObject finalResp = WorkDriveAPI.finishUpload(sessionId);

        meta.setUploaderResponse(finalResp);
        return finalResp;
    }
}
