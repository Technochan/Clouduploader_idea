package Claud idea;

FileStreamManager {
    
    private final String zsoid;
    private final String zuid;
    
    public FileStreamManager(String zsoid, String zuid) {
        this.zsoid = zsoid;
        this.zuid = zuid;
    }
    
    /**
     * Resolves file size if not already set
     */
    public void resolveMetadata(FileMetadata file) throws Exception {
        if (file.getFileSize() == null) {
            long size = resolveFileSize(file);
            file.setFileSize(size);
        }
    }
    
    /**
     * Gets the input stream for the file
     */
    public InputStream getStream(FileMetadata file) throws Exception {
        switch (file.getSource()) {
            case ZFS:
                return getZFSStream(file.getZfsFileId());
            case DFS:
                return getDFSStream(file.getDfsFilePath());
            case STREAM:
                return file.getDirectStream();
            default:
                throw new IllegalStateException("Unknown file source: " + file.getSource());
        }
    }
    
    private long resolveFileSize(FileMetadata file) throws Exception {
        switch (file.getSource()) {
            case ZFS:
                return getZFSSize(file.getZfsFileId());
            case DFS:
                return getDFSSize(file.getDfsFilePath());
            case STREAM:
                throw new IllegalStateException("Stream source must have size pre-set");
            default:
                throw new IllegalStateException("Unknown file source: " + file.getSource());
        }
    }
    
    private InputStream getZFSStream(String fileId) throws Exception {
        InputStream stream = ZFSUtil.getZFileIfExists(zsoid, Long.valueOf(fileId));
        if (stream == null) {
            throw new RuntimeException("ZFS file not found: " + fileId);
        }
        return stream;
    }
    
    private long getZFSSize(String fileId) throws Exception {
        return ZFileAPI.getInstance().getFileSize(zsoid, Long.valueOf(fileId));
    }
    
    private InputStream getDFSStream(String filePath) throws Exception {
        InputStream stream = ZFSUtil.getDFileIfExists(zsoid, filePath);
        if (stream == null) {
            throw new RuntimeException("DFS file not found: " + filePath);
        }
        return stream;
    }
    
    private long getDFSSize(String filePath) throws Exception {
        return DFileAPI.getDFileDetails(
            zsoid, 
            DataModelConstants.ZFS_SERVICENAME, 
            PeopleUtil.trimAndEncodeZFSPath(filePath)
        ).getFileSize();
    }
}

