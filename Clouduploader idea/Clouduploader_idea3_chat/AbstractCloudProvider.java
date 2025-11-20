package Clouduploader_idea3_chat;

public abstract class AbstractCloudProvider {

    protected final CloudUploaderMeta meta;
    protected final String zsoid;
    protected final String zuid;

    public AbstractCloudProvider(String zsoid, String zuid, CloudUploaderMeta meta) {
        this.meta = meta;
        this.zsoid = zsoid;
        this.zuid = zuid;
    }

    public abstract JSONObject upload() throws Exception;

    // helpers that child classes override
    protected boolean supportsChunkUpload() { return false; }
    protected int getChunkSize() { return 5 * 1024 * 1024; } // default 5MB
}

