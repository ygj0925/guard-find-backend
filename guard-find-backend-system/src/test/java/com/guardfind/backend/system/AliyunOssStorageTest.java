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

package com.guardfind.backend.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.guardfind.backend.common.enums.DisEnableStatusEnum;
import com.guardfind.backend.system.mapper.StorageMapper;
import com.guardfind.backend.system.config.file.AliyunOssEndpoint;
import com.guardfind.backend.system.enums.StorageTypeEnum;
import com.guardfind.backend.system.factory.S3ClientFactory;
import com.guardfind.backend.system.model.entity.StorageDO;
import com.guardfind.backend.system.model.req.StorageReq;
import com.guardfind.backend.system.service.impl.StorageServiceImpl;
import org.dromara.x.file.storage.core.FileStorageService;
import org.dromara.x.file.storage.core.platform.AmazonS3FileStorage;
import org.dromara.x.file.storage.core.platform.FileStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import top.continew.starter.core.exception.BusinessException;

import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AliyunOssStorageTest extends AuthorizationTestSupport {
    @Test
    void editingWithoutSecretKeepsCredentialsAndReplacesClientsOnlyAfterCommit() {
        var existing = storage("https://oss-cn-shanghai.aliyuncs.com");
        existing.setStatus(DisEnableStatusEnum.ENABLE);
        existing.setRecycleBinEnabled(false);
        var mapper = mock(StorageMapper.class);
        when(mapper.selectById(7L)).thenReturn(existing);
        var registry = mock(FileStorageService.class);
        var platforms = new CopyOnWriteArrayList<FileStorage>();
        when(registry.getFileStorageList()).thenReturn(platforms);
        var clients = mock(S3ClientFactory.class);
        var service = new StorageServiceImpl(registry, clients);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        ReflectionTestUtils.setField(service, "entityClass", StorageDO.class);
        var req = new StorageReq();
        req.setType(StorageTypeEnum.OSS);
        req.setCode(existing.getCode());
        req.setBucketName(existing.getBucketName());
        req.setAccessKey(existing.getAccessKey());
        req.setEndpoint(existing.getEndpoint());
        req.setRecycleBinEnabled(false);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.beforeUpdate(req, 7L);
            assertEquals(existing.getSecretKey(), req.getSecretKey());
            assertEquals(DisEnableStatusEnum.ENABLE, req.getStatus());
            assertTrue(platforms.isEmpty());
            verifyNoInteractions(clients);
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
            assertEquals(1, platforms.size());
            verify(clients).evict(existing.getCode());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            platforms.forEach(FileStorage::close);
        }
    }

    private StorageDO storage(String endpoint) {
        var storage = new StorageDO();
        storage.setCode("aliyun_oss");
        storage.setType(StorageTypeEnum.OSS);
        storage.setBucketName("rental-demo");
        storage.setAccessKey("test-access");
        storage.setSecretKey("test-secret");
        storage.setEndpoint(endpoint);
        return storage;
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://oss-cn-shanghai.aliyuncs.com", "https://s3.oss-cn-shanghai.aliyuncs.com/",
        "https://oss-cn-shanghai-internal.aliyuncs.com", "https://s3.oss-cn-shanghai-internal.aliyuncs.com"})
    void bothSdksUseRegionalVirtualHostsAndNeverExposeInternalAddress(String endpoint) {
        var storage = storage(endpoint);
        var registry = mock(FileStorageService.class);
        var platforms = new CopyOnWriteArrayList<FileStorage>();
        when(registry.getFileStorageList()).thenReturn(platforms);
        var clients = new S3ClientFactory();
        var service = new StorageServiceImpl(registry, clients);
        String suffix = endpoint.contains("-internal") ? "-internal" : "";
        String host = "rental-demo.s3.oss-cn-shanghai" + suffix + ".aliyuncs.com";
        service.load(storage);
        var platform = (AmazonS3FileStorage)platforms.get(0);
        when(registry.getFileStorage(storage.getCode())).thenReturn(platform);
        try {
            // Both URL builders run locally. No request is sent to the cloud.
            var url = platform.getClient().getUrl(storage.getBucketName(), "property/photo.png");
            assertEquals(host, url.getHost());
            assertEquals("/property/photo.png", url.getPath());
            var multipart = clients.getClient(storage);
            assertEquals(host, multipart.utilities()
                .getUrl(b -> b.bucket(storage.getBucketName()).key("property/photo.png"))
                .getHost());
            assertEquals("https://rental-demo.oss-cn-shanghai.aliyuncs.com/", storage.getUrlPrefix());
            storage.setDomain("https://images.example.com");
            assertEquals("https://images.example.com/", storage.getUrlPrefix());
            service.unload(storage);
            assertTrue(platforms.isEmpty());
            storage.setSecretKey("rotated-test-secret");
            assertNotSame(multipart, clients.getClient(storage));
        } finally {
            platforms.forEach(FileStorage::close);
            clients.closeAll();
        }
    }

    @Test
    void localAndOtherS3ProvidersKeepTheirOwnUrlStyle() {
        var s3 = storage("http://127.0.0.1:9000");
        assertEquals("http://127.0.0.1:9000/rental-demo/", s3.getUrlPrefix());
        s3.setEndpoint("https://s3.example.com");
        assertEquals("https://rental-demo.s3.example.com/", s3.getUrlPrefix());
        s3.setType(StorageTypeEnum.LOCAL);
        s3.setDomain("https://files.example.com/uploads");
        assertEquals("https://files.example.com/uploads/", s3.getUrlPrefix());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://rental-demo.oss-cn-shanghai.aliyuncs.com",
        "https://oss-cn-shanghai.aliyuncs.com/path", "https://oss-cn-shanghai.aliyuncs.com?key=test",
        "https://user@oss-cn-shanghai.aliyuncs.com", "oss-cn-shanghai.aliyuncs.com"})
    void rejectsInvalidEndpoint(String endpoint) {
        assertThrows(BusinessException.class, () -> AliyunOssEndpoint.parse(endpoint));
    }

    @Test
    void secretIsWriteOnlyAndExcludedFromLogOutput() throws Exception {
        var json = new ObjectMapper();
        var req = json.readValue("{\"secretKey\":\"test-secret\"}", StorageReq.class);
        assertEquals("test-secret", req.getSecretKey());
        assertFalse(json.writeValueAsString(req).contains("test-secret"));
        assertFalse(req.toString().contains("test-secret"));
        assertFalse(storage("https://oss-cn-shanghai.aliyuncs.com").toString().contains("test-secret"));
    }
}
