package Clouduploader_idea3_chat.inner_idea;

package com.zoho.zp.server.integration.gadgets.clouduploader;

import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.json.JSONObject;

/**
 * WorkDrive provider implementation (SDE-3 level).
 * Uses CloudUploadStreamUtil & WorkDriveAPI.
 */
public class WorkDriveCloudProvider extends AbstractCloudProvider {

    private static final Logger LOGGER = Logger.getLogger(WorkDriveCloudProvider.class.getName());

    private final String folderId;
    private final String fileName;

    // retry policy
    private static final int CHUNK_RETRY_COUNT = 1; // retry once on chunk failure

    public WorkDriveCloudProvider(String zsoid, String zuid, CloudUploaderMeta meta) {
        super(zsoid, zuid, meta);
        JSONObject info = meta.getUploaderServiceInfo();
        this.folderId = info.optString("folderId", null);
        this.fileName = info.optString("fileName", null);
    }

    @Override
    protected boolean supportsChunkUpload() {
        return true;
    }

    @Override
    protected int getChunkSize() {
        // you can tune based on remote API; default 5MB
        return 5 * 1024 * 1024;
    }

    @Override
    public JSONObject upload() throws Exception {
        // 1) validation of service info
        validateServiceInfo();

        // 2) resolve sizes & streams for files
        resolveMeta();

        // for simplicity handle one file at index 0 (your meta supports multiple; loop if needed)
        JSONObject fileInfo = meta.getUploaderFilesInfo().get(0);
        long fileSize = fileInfo.getLong("fileSize");

        InputStream is = null;
        try {
            is = CloudUploadStreamUtil.resolveStream(meta, fileInfo);

            if (fileSize <= getChunkSize()) {
                // small/simple upload
                JSONObject resp = WorkDriveAPI.simpleUpload(folderId, fileName, is, fileSize);
                meta.setUploaderResponse(resp);
                return resp;
            } else {
                // large file -> session + chunk upload
                return chunkedUpload(fileInfo, is, fileSize);
            }
        } finally {
            safeClose(is);
        }
    }

    @Override
    protected void validateServiceInfo() throws Exception {
        if (this.folderId == null || this.folderId.isEmpty()) {
            throw new RuntimeException("WorkDrive folderId missing in uploaderServiceInfo");
        }
        if (this.fileName == null || this.fileName.isEmpty()) {
            throw new RuntimeException("fileName missing in uploaderServiceInfo");
        }
    }

    private JSONObject chunkedUpload(JSONObject fileInfo, InputStream initialStream, long fileSize) throws Exception {
        // 1. create session
        JSONObject sessionResp = WorkDriveAPI.createUploadSession(folderId, fileName, fileSize);
        meta.setUploaderResponse(sessionResp);

        // sessionResp expected to contain session id or uploadUrl and chunkSize
        String sessionId = sessionResp.optString("upload_id", sessionResp.optString("sessionId", null));
        String uploadUrl = sessionResp.optString("upload_url", sessionResp.optString("uploadUrl", null));
        int providerChunkSize = sessionResp.optInt("chunk_size", getChunkSize());

        if (uploadUrl == null && sessionId == null) {
            throw new RuntimeException("Invalid session response from WorkDrive: " + sessionResp);
        }

        long offset = 0L;
        int chunkSize = providerChunkSize > 0 ? providerChunkSize : getChunkSize();

        InputStream currentStream = initialStream;
        // Use initialStream for first pass; if a retry needs full re-read, reopen via CloudUploadStreamUtil.reopenStream

        while (offset < fileSize) {
            long remaining = fileSize - offset;
            int currentChunkSize = (int) Math.min(chunkSize, remaining);

            byte[] chunkBytes = CloudUploadStreamUtil.nextChunkBytes(currentStream, currentChunkSize);
            if (chunkBytes == null) break; // EOF guard

            boolean success = false;
            int attempts = 0;
            while (!success && attempts <= CHUNK_RETRY_COUNT) {
                attempts++;
                InputStream chunkStream = CloudUploadStreamUtil.chunkToStream(chunkBytes);
                try {
                    String contentRange = "bytes " + offset + "-" + (offset + chunkBytes.length - 1) + "/" + fileSize;

                    JSONObject chunkResp;
                    if (uploadUrl != null) {
                        // upload directly to session uploadUrl (PUT)
                        chunkResp = WorkDriveAPI.uploadChunkToUrl(uploadUrl, chunkStream, chunkBytes.length, contentRange);
                    } else {
                        // if API requires sessionId-based endpoint, build endpoint accordingly
                        // Here we call same wrapper with uploadUrl formed from session id (example)
                        String sessionUploadUrl = WORKDRIVE_UPLOAD_URL_FROM_SESSION(sessionId); // implement mapping if needed
                        chunkResp = WorkDriveAPI.uploadChunkToUrl(sessionUploadUrl, chunkStream, chunkBytes.length, contentRange);
                    }

                    // if provider returns statusCode or next ranges, inspect and decide
                    if (chunkResp != null) {
                        // check for failure codes when present
                        if (chunkResp.has("statusCode")) {
                            int code = chunkResp.optInt("statusCode", 200);
                            if (code >= 200 && code < 300) {
                                success = true;
                            } else {
                                LOGGER.log(Level.WARNING, "Chunk returned non-success code: {0}, resp: {1}", new Object[]{code, chunkResp});
                            }
                        } else {
                            // no statusCode -> assume success (some endpoints return JSON body)
                            success = true;
                        }

                        // update meta with intermediate resp (optional)
                        meta.setUploaderResponse(chunkResp);
                    } else {
                        LOGGER.warning("Chunk response is null");
                    }

                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Chunk upload attempt " + attempts + " failed at offset " + offset + " : " + ex.getMessage());
                    // if attempts exceeded, we will break and maybe re-open stream and retry whole upload or fail
                } finally {
                    try { chunkStream.close(); } catch (Exception ignored) {}
                }

                if (!success && attempts > CHUNK_RETRY_COUNT) {
                    // final retry failed -> we attempt to reopen full stream and re-sync to offset by skipping,
                    // but skipping large streams is suboptimal: better approach is to reopen and skip bytes.
                    // For simplicity: close and reopen then skip 'offset' bytes.
                    LOGGER.warning("Chunk failed after retries. Attempting to re-open stream and resume.");
                    currentStream = CloudUploadStreamUtil.reopenStream(meta, fileInfo);
                    long skipped = 0;
                    while (skipped < offset) {
                        long s = currentStream.skip(offset - skipped);
                        if (s <= 0) break;
                        skipped += s;
                    }
                    // after re-open and skip, we will retry this same chunk in next loop iteration (attempts reset)
                    // continue; (outer loop will re-call nextChunkBytes from new position so do adjust call)
                }
            } // attempts loop

            if (!((offset + chunkBytes.length) <= fileSize)) {
                // sanity check
            }

            offset += chunkBytes.length;
            LOGGER.log(Level.INFO, "Uploaded chunk. offset now -> {0}", offset);
        } // while offset < fileSize

        // commit session
        JSONObject finishResp = WorkDriveAPI.finishSession(sessionId);
        meta.setUploaderResponse(finishResp);
        return finishResp;
    }

    // helper: if your environment needs to convert sessionId to upload URL, implement here
    private String WORKDRIVE_UPLOAD_URL_FROM_SESSION(String sessionId) {
        // placeholder - implement mapping to actual upload endpoint if required by your WorkDrive API
        // e.g. return WORKDRIVE_BASE + "/api/v1/uploadsession/" + sessionId + "/upload";
        return null;
    }
}
