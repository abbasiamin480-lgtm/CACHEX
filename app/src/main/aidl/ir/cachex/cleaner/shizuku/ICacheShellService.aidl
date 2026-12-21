package ir.cachex.cleaner.shizuku;

interface ICacheShellService {
    void destroy() = 16777114;
    boolean supportsCacheOnly() = 1;
    int clearAppCache(String packageName) = 2;
    int trimCaches(long desiredFreeBytes) = 3;
    String getLastError() = 4;
    int getShellUid() = 5;
}
