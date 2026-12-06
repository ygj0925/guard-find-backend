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

package com.guardfind.backend.system.config.file;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import top.continew.starter.core.exception.BusinessException;

/** OSS 的写入地址使用 S3 兼容域名，返回给客户端的地址使用公网域名。 */
public record AliyunOssEndpoint(String region, boolean internal) {
    private static final Pattern ENDPOINT = Pattern
        .compile("^(?:s3\\.)?oss-([a-z]{2,}-[a-z0-9]+(?:-[a-z0-9]+)*?)(-internal)?\\.aliyuncs\\.com$");

    public static Optional<AliyunOssEndpoint> parse(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Endpoint 格式不正确");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri
            .getFragment() != null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri
                .getScheme()))) {
            throw new BusinessException("请填写有效的 HTTP 或 HTTPS 存储服务地址");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        var matcher = ENDPOINT.matcher(host);
        if (!matcher.matches()) {
            if (host.endsWith(".aliyuncs.com") && (host.contains(".oss-") || host.startsWith("oss-"))) {
                throw new BusinessException("请填写阿里云 OSS 地域 Endpoint，不要包含 Bucket 名称");
            }
            return Optional.empty();
        }
        if (uri.getPort() != -1 || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new BusinessException("阿里云 OSS 地域 Endpoint 不能包含端口或目录");
        }
        return Optional.of(new AliyunOssEndpoint(matcher.group(1), matcher.group(2) != null));
    }

    public String uploadUrl() {
        return "https://s3.oss-" + region + (internal ? "-internal" : "") + ".aliyuncs.com";
    }

    public String publicUrl(String bucket) {
        return "https://" + bucket + ".oss-" + region + ".aliyuncs.com/";
    }
}
