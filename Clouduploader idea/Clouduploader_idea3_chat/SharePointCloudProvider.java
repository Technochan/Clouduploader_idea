package Clouduploader_idea3_chat;

public class SharePointCloudProvider extends AbstractCloudProvider {

    public JSONObject upload() throws Exception {

        JSONObject file = meta.getUploaderFilesInfo().get(0);

        InputStream is = CloudUploadStreamUtil.resolveStream(file);
        long size = file.getLong("fileSize");

        if (supportsChunkUpload() && size > getChunkSize()) {
            return chunkUpload(file, is, size);
        } else {
            return simpleUpload(file, is);
        }
    }

    private JSONObject simpleUpload(JSONObject file, InputStream is) throws Exception {
        // call sharepoint simple upload API
        JSONObject resp = SharePointAPI.uploadSimple(...);
        return resp;
    }

    private JSONObject chunkUpload(JSONObject file, InputStream is, long size) throws Exception {
        String sessionId = SharePointAPI.createUploadSession(...);

        int chunkSize = getChunkSize();
        long offset = 0;

        byte[] chunk;
        while ((chunk = CloudUploadStreamUtil.nextChunk(is, chunkSize)) != null) {

            boolean ok = SharePointAPI.uploadChunk(sessionId, offset, chunk);

            if (!ok) {
                // retry once
                ok = SharePointAPI.uploadChunk(sessionId, offset, chunk);
                if (!ok)
                    throw new RuntimeException("Chunk failed at offset " + offset);
            }

            offset += chunk.length;
        }

        return SharePointAPI.finishUpload(sessionId);
    }

    @Override
    protected boolean supportsChunkUpload() { return true; }
}
