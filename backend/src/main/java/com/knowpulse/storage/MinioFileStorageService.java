package com.knowpulse.storage;

import com.knowpulse.common.BusinessException;
import com.knowpulse.common.ErrorCode;
import com.knowpulse.config.MinioProperties;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioFileStorageService implements FileStorageService {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    private volatile boolean bucketReady = false;

    private void ensureBucketExists() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            try {
                String bucket = properties.getBucket();
                boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("Created MinIO bucket: {}", bucket);
                }
                bucketReady = true;
            } catch (Exception ex) {
                log.error("Failed to ensure MinIO bucket exists", ex);
                throw new BusinessException(ErrorCode.STORAGE_ERROR, "无法连接或初始化 MinIO 存储桶");
            }
        }
    }

    @Override
    public String upload(String objectKey, InputStream inputStream, long size, String contentType) {
        ensureBucketExists();
        try {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .stream(inputStream, size, -1)
                    .contentType(contentType)
                    .build());
            return objectKey;
        } catch (Exception ex) {
            log.error("MinIO upload failed for key={}", objectKey, ex);
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "文件上传失败");
        }
    }

    @Override
    public InputStream download(String objectKey) {
        ensureBucketExists();
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.error("MinIO download failed for key={}", objectKey, ex);
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "文件下载失败");
        }
    }

    @Override
    public void delete(String objectKey) {
        ensureBucketExists();
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.error("MinIO delete failed for key={}", objectKey, ex);
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "文件删除失败");
        }
    }

    @Override
    public String getObjectUrl(String objectKey) {
        ensureBucketExists();
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .expiry(2, TimeUnit.HOURS)
                    .build());
        } catch (Exception ex) {
            log.error("MinIO getObjectUrl failed for key={}", objectKey, ex);
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "生成文件访问链接失败");
        }
    }

    @Override
    public String getBucket() {
        return properties.getBucket();
    }
}
