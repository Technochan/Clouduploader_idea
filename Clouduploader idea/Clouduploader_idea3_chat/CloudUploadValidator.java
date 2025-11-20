package Clouduploader_idea3_chat;

public class CloudUploadValidator {

    public static void validate(CloudUploaderMeta meta) throws Exception {

        if (meta == null)
            throw new RuntimeException("Meta missing");

        JSONObject serviceInfo = meta.getUploaderServiceInfo();
        if (!serviceInfo.has("source"))
            throw new RuntimeException("Cloud source missing");

        // Validate provider support
        CloudProvider provider = CloudProvider.fromString(serviceInfo.getString("source"));
        if (!provider.isSupported())
            throw new RuntimeException(provider + " not supported");

        // Validate files list
        for (JSONObject fileObj : meta.getUploaderFilesInfo()) {

            long size = fileObj.optLong("fileSize", -1);
            if (size <= 0)
                throw new RuntimeException("Invalid file size");

            // Validate extension
            String name = fileObj.optString("fileName", null);
            if (name == null || !name.contains("."))
                throw new RuntimeException("File name must contain extension");

            // Optional: storage limit check (if provider supports it)
            // provider.validateStorageLimit(size);
        }
    }
}
