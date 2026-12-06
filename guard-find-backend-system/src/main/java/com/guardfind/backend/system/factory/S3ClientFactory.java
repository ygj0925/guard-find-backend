/*
 * Copyright (c) 2022-present Charles7c Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.guardfind.backend.system.factory;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import com.guardfind.backend.system.config.file.AliyunOssEndpoint;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.utils.SdkAutoCloseable;
import com.guardfind.backend.system.model.entity.StorageDO;

import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 分片上传使用的 S3 客户端。存储配置变更时按编码淘汰旧凭据。
 */
@Slf4j
@Component
public class S3ClientFactory {

    private final ConcurrentHashMap<String, S3Client> CLIENT_CACHE = new ConcurrentHashMap<>();

    public S3Client getClient(StorageDO storage) {
        return CLIENT_CACHE.computeIfAbsent(storage.getCode(), k -> {
            StaticCredentialsProvider auth = StaticCredentialsProvider.create(AwsBasicCredentials.create(storage
                .getAccessKey(), storage.getSecretKey()));
            var aliyun = AliyunOssEndpoint.parse(storage.getEndpoint());
            var builder = S3Client.builder()
                .credentialsProvider(auth)
                .endpointOverride(URI.create(aliyun.map(AliyunOssEndpoint::uploadUrl).orElse(storage.getEndpoint())))
                .region(Region.US_EAST_1)
                .serviceConfiguration(S3Configuration.builder().chunkedEncodingEnabled(false).build());
            if (aliyun.isPresent()) {
                builder.region(Region.of(aliyun.get().region()))
                    .forcePathStyle(false)
                    .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
            }
            return builder.build();
        });
    }

    public void evict(String code) {
        S3Client client = CLIENT_CACHE.remove(code);
        if (client != null) {
            client.close();
        }
    }

    @PreDestroy
    public void closeAll() {
        CLIENT_CACHE.values().forEach(SdkAutoCloseable::close);
        CLIENT_CACHE.clear();
    }
}
