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

package com.guardfind.backend.property.model.req;

import cn.hutool.core.util.StrUtil;
import lombok.Data;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import io.swagger.v3.oas.annotations.media.Schema;

/** Owner is a miniapp identity, never a sys_user administrator. */
@Data
public class PropertyAdminCreateReq extends PropertyReq {
    public static final String OWNER_PHONE_PATTERN = "1[3-9][0-9]{9}";

    @Schema(description = "房东小程序用户 ID，ID 和手机号均留空时由后台管理")
    @Positive(message = "房东用户 ID 必须为正整数")
    private Long ownerId;

    @Schema(description = "房东已授权的小程序手机号，和用户 ID 同时填写时必须匹配同一账号")
    @Pattern(regexp = OWNER_PHONE_PATTERN, message = "请输入有效的房东手机号")
    private String ownerPhone;

    public void setOwnerPhone(String ownerPhone) {
        this.ownerPhone = StrUtil.trimToNull(ownerPhone);
    }
}
