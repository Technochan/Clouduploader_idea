package Clouduploader_idea3_chat;

public class CloudUploadStreamUtil {

    public static InputStream resolveStream(JSONObject fileObj) throws Exception {

        if (fileObj.has("fileInputStream"))
            return fileObj.getInputStream("fileInputStream");

        if (fileObj.has("filePath"))
            return new FileInputStream(fileObj.getString("filePath"));

        if (fileObj.has("fileId"))
            return ZFSUtil.getStream(fileObj.getString("fileId"));

        throw new RuntimeException("No stream available for file");
    }

    public static byte[] nextChunk(InputStream is, int chunkSize) throws Exception {
        byte[] buffer = new byte[chunkSize];
        int read = is.read(buffer);
        if (read == -1) return null;

        if (read < chunkSize) {
            byte[] trimmed = new byte[read];
            System.arraycopy(buffer, 0, trimmed, 0, read);
            return trimmed;
        }
        return buffer;
    }
}
