package Claud idea;

rt java.io.InputStream;

/**
 * Represents metadata for a file to be uploaded.
 * Can reference file by ZFS ID, DFS path, or direct stream.
 */
public class FileMetadata {
    
    public enum FileSource {
        ZFS, DFS, STREAM
    }
    
    private final FileSource source;
    private final String fileName;
    private Long fileSize;
    
    // Source-specific fields
    private String zfsFileId;
    private String dfsFilePath;
    private InputStream directStream;
    
    private FileMetadata(FileSource source, String fileName) {
        this.source = source;
        this.fileName = fileName;
    }
    
    public static FileMetadata fromZFS(String fileId, String fileName) {
        FileMetadata metadata = new FileMetadata(FileSource.ZFS, fileName);
        metadata.zfsFileId = fileId;
        return metadata;
    }
    
    public static FileMetadata fromDFS(String filePath, String fileName) {
        FileMetadata metadata = new FileMetadata(FileSource.DFS, fileName);
        metadata.dfsFilePath = filePath;
        return metadata;
    }
    
    public static FileMetadata fromStream(InputStream stream, String fileName, long fileSize) {
        FileMetadata metadata = new FileMetadata(FileSource.STREAM, fileName);
        metadata.directStream = stream;
        metadata.fileSize = fileSize;
        return metadata;
    }
    
    // Getters
    public FileSource getSource() { return source; }
    public String getFileName() { return fileName; }
    public Long getFileSize() { return fileSize; }
    public String getZfsFileId() { return zfsFileId; }
    public String getDfsFilePath() { return dfsFilePath; }
    public InputStream getDirectStream() { return directStream; }
    
    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }
}
