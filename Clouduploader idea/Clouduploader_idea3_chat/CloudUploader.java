package Clouduploader_idea3_chat;

public class CloudUploader extends ZPAction {

    public JSONObject upload(CloudUploaderMeta meta) {
        JSONObject resp = new JSONObject();

        try {
            CloudUploadValidator.validate(meta);

            CloudProvider provider = CloudProvider.fromString(
                meta.getUploaderServiceInfo().getString("source")
            );

            AbstractCloudProvider handler = ProviderFactory.getHandler(provider, zsoid, zuid, meta);

            JSONObject uploadResp = handler.upload();  // returns JSON

            resp.put("status", "success");
            resp.put("content", uploadResp);
        }
        catch (Exception ex) {
            resp.put("status", "failed");
            resp.put("error", ex.getMessage());
        }

        return resp;
    }
}
