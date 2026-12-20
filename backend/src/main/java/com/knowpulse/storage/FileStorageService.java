package com.knowpulse.storage;

import java.io.InputStream;

public interface FileStorageService {

    /**
     * 上传文件并返回对象键（objectKey）
     */
    String upload(String objectKey, InputStream inputStream, long size, String contentType);

    /**
     * 下载文件输入流（调用方负责关闭）
     */
    InputStream download(String objectKey);

    /**
     * 删除文件
     */
    void delete(String objectKey);

    /**
     * 获取预签名临时访问 URL
     */
    String getObjectUrl(String objectKey);

    /**
     * 获取当前存储桶名称
     */
    String getBucket();
}
