package Clouduploader_idea3_chat.inner_idea;

package com.zoho.zp.server.integration.gadgets.clouduploader;

import java.io.InputStream;
import java.net.URISyntaxException;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.json.JSONObject;

public abstract class AbstractCloudProvider {

    private static final Logger LOGGER = Logger.getLogger(AbstractCloudProvider.class.getName());

    protected final String zsoid;
    protected final String zuid;
    protected final CloudUploaderMeta meta;

    // optional session pool/client for chunk uploads
    protected PoolingHttpClientConnectionManager sessionPool = null;
    // sessionClient you can get from ZPConnectionUtil if needed; left as null here to reuse your existing helpers

    protected AbstractCloudProvider(String zsoid, String zuid, CloudUploaderMeta meta) {
        this.zsoid = zsoid;
        this.zuid = zuid;
        this.meta = meta;
    }

    /**
     * Top-level upload entry for provider implementations.
     * Implementations MUST set meta.setUploaderResponse(...) before returning.
     */
    public abstract JSONObject upload() throws Exception;

    /**
     * Whether this provider supports resumable/chunked upload sessions.
     * Default false.
     */
    protected boolean supportsChunkUpload() {
        return false;
    }

    /**
     * Default chunk size (bytes) used by provider implementations.
     * Override if provider expects different chunk size.
     */
    protected int getChunkSize() {
        return 5 * 1024 * 1024; // 5MB default
    }

    /**
     * Convenience: resolve sizes and streams for all files up-front.
     * SDE-3 practice: orchestrator resolves, but provider may re-resolve if needed.
     */
    protected void resolveMeta() throws Exception {
        meta.resolveFilesInfoSize();
        meta.resolveFilesInfoStream();
    }

    /**
     * Initialize a simple pooling client if provider wants to reuse connections for chunk uploads.
     */
    protected void initSessionPoolIfNeeded(int maxTotal, int maxPerRoute, RequestConfig requestConfig) throws URISyntaxException {
        if (sessionPool == null) {
            sessionPool = new PoolingHttpClientConnectionManager();
            sessionPool.setMaxTotal(maxTotal);
            sessionPool.setDefaultMaxPerRoute(maxPerRoute);
            // If you want to create a CloseableHttpClient with this pool, use your ZPConnectionUtil
        }
    }

    protected void destroySessionPool() {
        if (sessionPool != null) {
            try {
                sessionPool.close();
            } catch (Exception ex) {
                LOGGER.log(Level.WARNING, "Error closing session pool", ex);
            } finally {
                sessionPool = null;
            }
        }
    }

    /**
     * Provider might want to validate the provider-specific service info (folderId, siteId etc).
     * Default is no-op.
     */
    protected void validateServiceInfo() throws Exception {
        // override in provider to check required fields.
    }

    /**
     * Safe close helper for streams
     */
    protected void safeClose(InputStream is) {
        if (is != null) {
            try { is.close(); } catch (Exception ignored) {}
        }
    }
}
