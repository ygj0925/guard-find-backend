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

package com.guardfind.backend.miniapp.service;

import cn.hutool.http.HttpUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.json.JSONUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import top.continew.starter.core.exception.BusinessException;
import java.time.Instant;
import java.util.Map;

@Component
public class WechatCodeExchange {
    @Value("${miniapp.wechat.app-id:}")
    private String appId;
    @Value("${miniapp.wechat.app-secret:}")
    private String appSecret;
    private String phoneAccessToken;
    private Instant phoneAccessTokenExpiry = Instant.EPOCH;

    public String exchange(String code) {
        requireConfiguration();
        try {
            var response = JSONUtil.parseObj(HttpUtil.get("https://api.weixin.qq.com/sns/jscode2session", Map
                .of("appid", appId, "secret", appSecret, "js_code", code, "grant_type", "authorization_code"), 5000));
            String openid = response.getStr("openid");
            if (response.getInt("errcode", 0) != 0 || openid == null || openid.isBlank())
                throw new BusinessException("微信登录凭证无效或已过期，请重新登录");
            return openid;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("微信登录暂时不可用，请稍后重试");
        }
    }

    public String exchangePhone(String code) {
        requireConfiguration();
        try {
            String token = phoneAccessToken();
            var response = JSONUtil.parseObj(HttpRequest
                .post("https://api.weixin.qq.com/wxa/business/getuserphonenumber?access_token=" + token)
                .body(JSONUtil.toJsonStr(Map.of("code", code)), "application/json")
                .timeout(5000)
                .execute()
                .body());
            int status = response.getInt("errcode", -1);
            if (status == 40001 || status == 42001) {
                invalidatePhoneAccessToken(token);
                throw new BusinessException("微信手机号服务凭证已更新，请重新授权");
            }
            var info = response.getJSONObject("phone_info");
            if (status != 0 || info == null)
                throw new BusinessException("手机号授权已过期或不可用，请重新授权");
            String country = info.getStr("countryCode", "");
            String number = info.getStr("purePhoneNumber", "");
            if (!country.matches("[1-9][0-9]{0,2}") || !number.matches("[0-9]{4,15}") || country.length() + number
                .length() > 15)
                throw new BusinessException("微信返回的手机号无效");
            return "86".equals(country) ? number : "+" + country + number;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("微信手机号服务暂时不可用，请稍后重试");
        }
    }

    private synchronized String phoneAccessToken() {
        if (phoneAccessToken != null && Instant.now().isBefore(phoneAccessTokenExpiry))
            return phoneAccessToken;
        var response = JSONUtil.parseObj(HttpRequest.post("https://api.weixin.qq.com/cgi-bin/stable_token")
            .body(JSONUtil.toJsonStr(Map
                .of("grant_type", "client_credential", "appid", appId, "secret", appSecret, "force_refresh", false)), "application/json")
            .timeout(5000)
            .execute()
            .body());
        String token = response.getStr("access_token", "");
        long ttl = response.getLong("expires_in", 0L);
        if (!token.matches("[a-zA-Z0-9_-]+") || ttl <= 0)
            throw new BusinessException("微信手机号服务尚未开通或暂不可用");
        phoneAccessToken = token;
        phoneAccessTokenExpiry = Instant.now().plusSeconds(Math.max(0, ttl - 60));
        return token;
    }

    private synchronized void invalidatePhoneAccessToken(String usedToken) {
        if (usedToken.equals(phoneAccessToken))
            phoneAccessTokenExpiry = Instant.EPOCH;
    }

    private void requireConfiguration() {
        if (appId.isBlank() || appSecret.isBlank())
            throw new BusinessException("小程序微信登录尚未配置");
    }
}
