package Clouduploader_idea3_chat.inner_idea;

package com.zoho.zp.server.integration.gadgets.clouduploader;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.logging.Logger;

import org.apache.http.entity.ContentType;
import org.apache.http.entity.mime.content.InputStreamBody;
import org.json.JSONObject;

import com.adventnet.iam.IAMUtil;
import com.adventnet.people.util.DataModelConstants;

/**
 * Thin static wrapper for WorkDrive APIs used by provider.
 * Implementations use your RequestBuilder / ZPConnectionUtil.
 *
 * NOTE: update endpoint constants (WORKDRIVE_UPLOAD_BASE) to your env values.
 */
public class WorkDriveAPI {

    private static final Logger LOGGER = Logger.getLogger(WorkDriveAPI.class.getName());

    // replace with actual base endpoints in your env
    private static final String WORKDRIVE_UPLOAD_BASE = ""; // e.g. "https://workdrive.csez.zohocorpin.com"
    private static final String CLOUD_UPLOAD_PATH = "/api/zoho/v1/workdrive/folders/{folderId}/file";
    private static final String CREATE_SESSION_PATH = "/api/v1/uploadsession/create";
    private static final String UPLOAD_CHUNK_PATH = "/api/v1/uploadsession"; // example
    private static final String FINISH_SESSION_PATH = "/api/v1/uploadsession/commit";

    /**
     * Simple upload (multipart) for small files.
     * 'is' should be a stream positioned at start.
     */
    public static JSONObject simpleUpload(String folderId, String fileName, InputStream is, long fileSize) throws Exception {
        String endPoint = WORKDRIVE_UPLOAD_BASE + CloudUploaderUtil.buildEndPoint(CLOUD_UPLOAD_PATH, Map.of("folderId", folderId));

        JSONObject resp = new RequestBuilder("POST", endPoint)
                .initHttpReqBase()
                .addInternalCallHeader()
                .initMultipart()
                .addText("zservice", DataModelConstants.ZPEOPLESERVICENAME)
                .addText("fileName", fileName)
                .addText("folderId", folderId)
                .addText("response_type", "gadgets")
                .addPart("datafile", new InputStreamBody(is, ContentType.APPLICATION_OCTET_STREAM, fileName))
                .addTicket()
                .buildMultipart()
                .execute();

        return resp;
    }

    /**
     * Create an upload session for large files. Returns a JSON with sessionId, upload_url, chunk_size etc.
     */
    public static JSONObject createUploadSession(String folderId, String fileName, long fileSize) throws Exception {
        String endPoint = WORKDRIVE_UPLOAD_BASE + CREATE_SESSION_PATH;

        JSONObject resp = new RequestBuilder("POST", endPoint)
                .initHttpReqBase()
                .addInternalCallHeader()
                .initMultipart()
                .addText("size", String.valueOf(fileSize))
                .addText("parent_id", folderId)
                .addText("file_name", fileName)
                .addText("name_conflict", "rename")
                .addTicket()
                .buildMultipart()
                .execute();

        return resp;
    }

    /**
     * Upload a single chunk for a session. 'uploadUrl' may be a session-specific endpoint returned by createUploadSession.
     * We'll POST the raw bytes (or PUT depending on API). This uses raw stream entity.
     *
     * Returns JSONObject (provider response) or throws on fatal errors.
     */
    public static JSONObject uploadChunkToUrl(String uploadUrl, InputStream chunkStream, long chunkSize, String contentRange) throws Exception {
        RequestBuilder rb = new RequestBuilder("PUT", uploadUrl)
                .initHttpReqBase()
                .setHeader("Content-Range", contentRange)
                .setRawStreamEntity(chunkStream, chunkSize, ContentType.APPLICATION_OCTET_STREAM);

        // For WorkDrive you might need Authorization header (ticket)
        rb.setHeader("Authorization", "Zoho-ticket " + IAMUtil.getCurrentTicket());
        JSONObject resp = rb.execute();
        return resp;
    }

    /**
     * Commit/finish a session after all chunks uploaded.
     */
    public static JSONObject finishSession(String sessionId) throws Exception {
        String endPoint = WORKDRIVE_UPLOAD_BASE + FINISH_SESSION_PATH;

        JSONObject resp = new RequestBuilder("POST", endPoint)
                .initHttpReqBase()
                .addInternalCallHeader()
                .initMultipart()
                .addText("upload_id", sessionId)
                .addTicket()
                .buildMultipart()
                .execute();

        return resp;
    }
}
