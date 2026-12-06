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

package com.guardfind.backend.property.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guardfind.backend.miniapp.mapper.MiniappUserMapper;
import com.guardfind.backend.miniapp.context.MiniappUserContextHolder;
import com.guardfind.backend.miniapp.model.entity.MiniappUserDO;
import com.guardfind.backend.property.mapper.PropertyMapper;
import com.guardfind.backend.property.model.entity.PropertyDO;
import com.guardfind.backend.property.model.query.PropertyQuery;
import com.guardfind.backend.property.model.req.PropertyAdminCreateReq;
import com.guardfind.backend.property.model.req.PropertyReq;
import com.guardfind.backend.property.model.resp.PropertyManagerResp;
import com.guardfind.backend.property.model.resp.PropertyResp;
import com.guardfind.backend.property.service.PropertyInteractionService;
import com.guardfind.backend.property.service.PropertyHomeService;
import com.guardfind.backend.property.service.PropertyService;
import com.guardfind.backend.property.support.PropertyRespAssembler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.continew.starter.core.exception.BusinessException;
import top.continew.starter.extension.crud.model.query.PageQuery;
import top.continew.starter.extension.crud.model.resp.PageResp;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 房产房源实现。权限:浏览已上架=所有用户;增删改/上下架=仅房东本人。
 */
@Service
@RequiredArgsConstructor
public class PropertyServiceImpl implements PropertyService {

    private static final String LOCATION_TEXT = "CONCAT_WS(' ', district, community, address, location_label, title, description)";
    private static final Pattern NUMBERED_LINE = Pattern.compile("^(?:地铁)?([0-9]+) *号 *线$");
    private static final Map<Integer, String> ROOM_PATTERNS = Map
        .of(1, "[1一]", 2, "[2二两]", 3, "[3三]", 4, "[4四]", 5, "([5-9]|[1-9][0-9]+|[五六七八九]|[一二两三四五六七八九]?十[一二三四五六七八九]?)");
    private static final Map<String, String> HIGHLIGHT_PATTERNS = Map
        .of("近地铁", "近地铁|地铁口|地铁旁|地铁上盖", "拎包入住", "拎包入住|拎包即住", "允许养宠", "允许养宠|可养宠|宠物友好|养宠友好", "独立卫浴", "独立卫浴|独立卫生间|独卫", "带阳台", "带阳台|有阳台|独立阳台|大阳台|\"阳台\"", "家具齐全", "家具齐全|家具配齐|家具家电齐全", "地暖", "地暖", "有车位", "有车位|含车位|带车位|停车位|\"车位\"");

    private final PropertyMapper propertyMapper;
    @org.springframework.beans.factory.annotation.Autowired
    private com.guardfind.backend.property.operations.PropertyOperationsService operations;
    @org.springframework.beans.factory.annotation.Autowired
    private com.guardfind.backend.property.lease.PropertyLeaseService leases;
    private final MiniappUserMapper appUserMapper;
    private final PropertyInteractionService interactionService;
    private final PropertyHomeService homeService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.guardfind.backend.property.support.RegionRepository regions;

    @Override
    public Long create(Long userId, PropertyReq req) {
        assertPublisher(userId);
        return doCreate(userId, req);
    }

    /**
     * 房源是运营方(泊智湾管家)维护的公开内容,小程序虽然开放注册,但不能让任意用户往公开池里塞房源。
     * 后台路径 createForAdmin/updateForAdmin 等不走这里,仍可按权限码维护(含未绑定房东的房源)。
     */
    private void assertPublisher(Long userId) {
        MiniappUserDO user = userId == null ? null : appUserMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getIsPropertyManager())) {
            throw new BusinessException("仅房源管家可发布或维护房源");
        }
    }

    private Long doCreate(Long userId, PropertyReq req) {
        PropertyDO property = new PropertyDO();
        applyReq(property, req);
        property.setUserId(userId);
        if (property.getStatus() == null) {
            property.setStatus(1);
        }
        property.setViewCount(0);
        propertyMapper.insert(property);
        return property.getId();
    }

    @Override
    public PageResp<PropertyResp> page(PropertyQuery filters, PageQuery pageQuery) {
        var query = Wrappers.<PropertyDO>query();
        var wrapper = query.lambda()
            .eq(PropertyDO::getStatus, 2)
            .eq(PropertyDO::getDeleted, 0L)
            .eq(Boolean.TRUE.equals(filters.getRecommended()), PropertyDO::isRecommended, true)
            .eq(filters.getPriceUnit() != null, PropertyDO::getPriceUnit, filters.getPriceUnit())
            .eq(StrUtil.isNotBlank(filters.getCity()), PropertyDO::getCity, filters.getCity())
            .eq(filters.getDistrict() != null, PropertyDO::getDistrict, filters.getDistrict())
            .eq(StrUtil.isNotBlank(filters.getPropertyType()), PropertyDO::getPropertyType, filters.getPropertyType())
            .eq(StrUtil.isNotBlank(filters.getPriceType()), PropertyDO::getPriceType, filters.getPriceType())
            .eq(StrUtil.isNotBlank(filters.getRentalMode()), PropertyDO::getRentalMode, filters.getRentalMode())
            .ge(filters.getMinPrice() != null, PropertyDO::getPrice, filters.getMinPrice())
            .le(filters.getMaxPrice() != null, PropertyDO::getPrice, filters.getMaxPrice())
            .ge(filters.getMinArea() != null, PropertyDO::getAreaSqm, filters.getMinArea())
            .le(filters.getMaxArea() != null, PropertyDO::getAreaSqm, filters.getMaxArea());
        applyLocationFilters(wrapper, filters);
        applyHousingFilters(wrapper, filters);
        if (filters.getActivityId() != null) {
            var ids = homeService.requireActivePropertyIds(filters.getActivityId());
            if (ids.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(PropertyDO::getId, ids);
            }
        }
        if (StrUtil.isNotBlank(filters.getKeyword())) {
            String pattern = "%" + filters.getKeyword().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            wrapper.and(keyword -> keyword.apply("title LIKE {0} ESCAPE '!'", pattern)
                .or()
                .apply("community LIKE {0} ESCAPE '!'", pattern)
                .or()
                .apply("address LIKE {0} ESCAPE '!'", pattern));
        }
        if ("priceAsc".equals(filters.getSort())) {
            wrapper.orderByAsc(PropertyDO::getPrice);
        } else if ("priceDesc".equals(filters.getSort())) {
            wrapper.orderByDesc(PropertyDO::getPrice);
        } else if ("areaAsc".equals(filters.getSort()) || "areaDesc".equals(filters.getSort())) {
            // 面积未填的记录统一排在末尾，仍保留在分页总数里。
            query.orderByAsc("CASE WHEN area_sqm IS NULL THEN 1 ELSE 0 END");
            wrapper.orderBy(true, "areaAsc".equals(filters.getSort()), PropertyDO::getAreaSqm);
        }
        wrapper.orderByDesc(PropertyDO::getCreateTime, PropertyDO::getId);
        Page<PropertyDO> page = propertyMapper.selectPage(new Page<>(pageNum(pageQuery), pageSize(pageQuery)), wrapper);
        return toPage(page);
    }

    private void applyLocationFilters(LambdaQueryWrapper<PropertyDO> wrapper, PropertyQuery filters) {
        // 旧房源只保存位置文字。选站后按站名查，兼容没有重复写线路的地址。
        if (filters.getNeighborhood() != null) {
            wrapper.apply("LOCATE({0}, " + LOCATION_TEXT + ") > 0", filters.getNeighborhood());
        }
        if (filters.getMetroStation() != null) {
            wrapper.apply("LOCATE({0}, " + LOCATION_TEXT + ") > 0", filters.getMetroStation());
        } else if (filters.getMetroLine() != null) {
            var line = NUMBERED_LINE.matcher(filters.getMetroLine());
            if (line.matches()) {
                wrapper.apply("REGEXP_LIKE(" + LOCATION_TEXT + ", {0})", "(^|[^0-9])" + line.group(1) + " *号 *线");
            } else {
                wrapper.apply("LOCATE({0}, " + LOCATION_TEXT + ") > 0", filters.getMetroLine());
            }
        }
    }

    private void applyHousingFilters(LambdaQueryWrapper<PropertyDO> wrapper, PropertyQuery filters) {
        if (filters.getRoomCount() != null) {
            String count = ROOM_PATTERNS.get(filters.getRoomCount());
            wrapper.apply("REGEXP_LIKE(layout, {0})", "(^|[^0-9一二两三四五六七八九十])" + count + " *[室房居卧]");
        }
        if (filters.getOrientation() != null) {
            wrapper.apply("REGEXP_LIKE(orientation, {0})", "^(朝向?|正)?" + filters.getOrientation() + "(向|朝向|通透)?$");
        }
        if (filters.getFloorLevel() != null) {
            applyFloorLevel(wrapper, filters.getFloorLevel());
        }
        if (filters.getAvailableWithinDays() != null) {
            wrapper.le(PropertyDO::getAvailableFrom, LocalDate.now().plusDays(filters.getAvailableWithinDays()));
        }
        if (filters.getHighlights() != null) {
            Arrays.stream(filters.getHighlights().split(",")).distinct().forEach(highlight -> {
                String pattern = "(?<![没无不非禁])(" + HIGHLIGHT_PATTERNS.get(highlight) + ")";
                wrapper
                    .apply("REGEXP_LIKE(CONCAT_WS(' ', facilities, title, description, decoration, location_label), {0})", pattern);
            });
        }
    }

    private void applyFloorLevel(LambdaQueryWrapper<PropertyDO> wrapper, String level) {
        int tier = switch (level) {
            case "low" -> 1;
            case "middle" -> 2;
            case "high" -> 3;
            default -> throw new IllegalArgumentException("楼层取值不合法");
        };
        String label = "^" + "低中高".charAt(tier - 1) + "(楼层|层)?([ （(，,/]|$)";
        // 兼容「5/18」「5层/共18层」「5层（共18层）」。按总楼层三等分，格式未知时不推断。
        String numbered = "^第?[1-9][0-9]{0,2} *[楼层]? *[/／（(,，] *共? *[1-9][0-9]{0,2} *[楼层]?[）)]?$";
        wrapper.and(floor -> floor.apply("REGEXP_LIKE(floor_info, {0})", label).or().apply("""
            CASE WHEN REGEXP_LIKE(floor_info, {0}) THEN
                CEIL(3 * CAST(REGEXP_SUBSTR(floor_info, '[0-9]+', 1, 1) AS DECIMAL(10,4))
                     / NULLIF(CAST(REGEXP_SUBSTR(floor_info, '[0-9]+', 1, 2) AS DECIMAL(10,4)), 0))
            END = {1}
            """, numbered, tier));
    }

    @Override
    public PageResp<PropertyResp> mine(Long userId, PageQuery pageQuery) {
        Page<PropertyDO> page = propertyMapper.selectPage(new Page<>(pageNum(pageQuery), pageSize(pageQuery)), Wrappers
            .<PropertyDO>lambdaQuery()
            .eq(PropertyDO::getUserId, userId)
            .orderByDesc(PropertyDO::getCreateTime, PropertyDO::getId));
        return toPage(page);
    }

    @Override
    public PropertyResp detail(Long id) {
        PropertyDO property = propertyMapper.selectById(id);
        if (property == null) {
            throw new BusinessException("房源不存在");
        }
        Long viewer = MiniappUserContextHolder.getUserId();
        if (!Integer.valueOf(2).equals(property.getStatus()) && (viewer == null || !viewer.equals(property
            .getUserId()))) {
            throw new BusinessException("房源不存在或未上架");
        }
        // SET 表达式不能含逗号，否则字段加密拦截器会将其拆成多个赋值。
        propertyMapper.update(null, Wrappers.<PropertyDO>update()
            .eq("id", id)
            .setSql("view_count = CASE WHEN view_count IS NULL THEN 1 ELSE view_count + 1 END"));
        property.setViewCount((property.getViewCount() == null ? 0 : property.getViewCount()) + 1);
        if (operations != null && Integer.valueOf(2).equals(property.getStatus()))
            operations.event(id, viewer, "VIEW");
        PropertyResp resp = toResp(property);
        MiniappUserDO owner = property.getUserId() == null ? null : appUserMapper.selectById(property.getUserId());
        if (owner != null) {
            fillOwner(resp, owner);
        }
        // 登录用户:记录浏览历史 + 回填收藏状态(匿名浏览只计数)
        Long viewerId = MiniappUserContextHolder.getUserId();
        if (viewerId != null) {
            interactionService.recordView(viewerId, id);
            resp.setIsFavorited(interactionService.isFavorited(viewerId, id));
        }
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, Long userId, PropertyReq req) {
        assertPublisher(userId);
        PropertyDO property = getOwned(id, userId);
        applyReq(property, req);
        propertyMapper.updateById(property);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long userId) {
        assertPublisher(userId);
        PropertyDO property = getOwned(id, userId);
        if (leases != null)
            leases.guardForPropertyDelete(id);
        interactionService.cleanupForDelete(id);
        propertyMapper.deleteById(property.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Long userId, Integer status) {
        assertPublisher(userId);
        PropertyDO property = getOwned(id, userId);
        if (status == null || status < 1 || status > 3) {
            throw new BusinessException("状态取值不合法");
        }
        property.setStatus(status);
        propertyMapper.updateById(property);
    }

    @Override
    public PageResp<PropertyResp> pageForAdmin(Integer status, String city, String priceType, PageQuery pageQuery) {
        Page<PropertyDO> page = propertyMapper.selectPage(new Page<>(pageNum(pageQuery), pageSize(pageQuery)), Wrappers
            .<PropertyDO>lambdaQuery()
            .eq(status != null && status > 0, PropertyDO::getStatus, status)
            .eq(StrUtil.isNotBlank(city), PropertyDO::getCity, city)
            .eq(StrUtil.isNotBlank(priceType), PropertyDO::getPriceType, priceType)
            .orderByDesc(PropertyDO::getCreateTime, PropertyDO::getId));
        return toPage(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatusForAdmin(Long id, Integer status) {
        if (status == null || status < 1 || status > 3) {
            throw new BusinessException("状态取值不合法");
        }
        PropertyDO property = propertyMapper.lockById(id);
        if (property == null) {
            throw new BusinessException("房源不存在");
        }
        property.setStatus(status);
        propertyMapper.updateById(property);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRecommendedForAdmin(Long id, boolean recommended) {
        if (propertyMapper.lockById(id) == null) {
            throw new BusinessException("房源不存在");
        }
        propertyMapper.update(null, Wrappers.<PropertyDO>lambdaUpdate()
            .eq(PropertyDO::getId, id)
            .set(PropertyDO::isRecommended, recommended));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteForAdmin(Long id) {
        if (propertyMapper.lockById(id) == null) {
            throw new BusinessException("房源不存在");
        }
        if (leases != null)
            leases.guardForPropertyDelete(id);
        interactionService.cleanupForDelete(id);
        propertyMapper.deleteById(id);
    }

    @Override
    public void setManager(Long userId, boolean isManager) {
        MiniappUserDO user = appUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        user.setIsPropertyManager(isManager ? 1 : 0);
        appUserMapper.updateById(user);
    }

    @Override
    public PageResp<PropertyManagerResp> listManagers(PageQuery pageQuery) {
        Page<MiniappUserDO> page = appUserMapper
            .selectPage(new Page<>(pageNum(pageQuery), pageSize(pageQuery)), Wrappers.<MiniappUserDO>lambdaQuery()
                .eq(MiniappUserDO::getIsPropertyManager, 1)
                .orderByDesc(MiniappUserDO::getId));
        List<PropertyManagerResp> list = page.getRecords().stream().map(user -> {
            PropertyManagerResp resp = new PropertyManagerResp();
            resp.setUserId(user.getId());
            resp.setNickname(user.getNickname());
            resp.setAvatar(user.getAvatar());
            resp.setPhone(user.getPhone());
            return resp;
        }).toList();
        PageResp<PropertyManagerResp> pageResp = new PageResp<>();
        pageResp.setList(list);
        pageResp.setTotal(page.getTotal());
        return pageResp;
    }

    @Override
    public PropertyResp detailForAdmin(Long id) {
        PropertyDO property = propertyMapper.selectById(id);
        if (property == null)
            throw new BusinessException("房源不存在");
        var result = toResp(property);
        var owner = property.getUserId() == null ? null : appUserMapper.selectById(property.getUserId());
        if (owner != null)
            fillOwner(result, owner);
        return result;
    }

    @Override
    public Long createForAdmin(Long ownerId, PropertyReq req) {
        if (req instanceof PropertyAdminCreateReq admin && admin.getOwnerPhone() != null) {
            String phone = admin.getOwnerPhone();
            if (!phone.matches(PropertyAdminCreateReq.OWNER_PHONE_PATTERN))
                throw new BusinessException("请输入有效的房东手机号");
            var matches = appUserMapper.selectList(Wrappers.<MiniappUserDO>lambdaQuery()
                .select(MiniappUserDO::getId)
                .eq(MiniappUserDO::getPhone, phone)
                .eq(MiniappUserDO::getAccountStatus, 1)
                .eq(MiniappUserDO::getDeleted, 0L)
                .last("LIMIT 2"));
            if (matches.isEmpty())
                throw new BusinessException("房东手机号未匹配到已启用的小程序用户");
            if (matches.size() > 1)
                throw new BusinessException("房东手机号对应多个小程序用户，请仅使用用户 ID 指定房东");
            Long matchedId = matches.get(0).getId();
            if (ownerId != null && !ownerId.equals(matchedId))
                throw new BusinessException("房东手机号与用户 ID 不匹配");
            ownerId = matchedId;
        } else if (ownerId != null) {
            var owner = appUserMapper.selectById(ownerId);
            if (owner == null || !Integer.valueOf(1).equals(owner.getAccountStatus()))
                throw new BusinessException("请选择有效的小程序房东用户");
        }
        return doCreate(ownerId, req);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateForAdmin(Long id, PropertyReq req) {
        PropertyDO property = propertyMapper.lockById(id);
        if (property == null)
            throw new BusinessException("房源不存在");
        if (!Objects.equals(property.getStatus(), req.getStatus())) {
            cn.dev33.satoken.stp.StpUtil.checkPermission("system:property:status");
        }
        applyReq(property, req);
        propertyMapper.updateById(property);
    }

    private void applyReq(PropertyDO property, PropertyReq req) {
        if (!req.isLocationValid())
            throw new BusinessException("请完整填写有效的公开位置经纬度及位置名称");
        property.setPublicLatitude(req.getPublicLatitude());
        property.setPublicLongitude(req.getPublicLongitude());
        property.setLocationLabel(StrUtil.trimToNull(req.getLocationLabel()));
        property.setRegionCode(req.getRegionCode());
        if (req.getRegionCode() != null) {
            var location = regions.location(req.getRegionCode());
            req.setCity(location.get("city"));
            req.setDistrict(location.get("district"));
        }
        if (!req.isPriceUnitValid()) {
            throw new BusinessException("价格单位与租售类型或租赁方式不匹配");
        }
        property.setPriceUnit("rent".equals(req.getPriceType())
            ? ("short".equals(req.getRentalMode()) ? "day" : "month")
            : null);
        property.setTitle(StrUtil.trim(req.getTitle()));
        property.setDescription(StrUtil.trimToNull(req.getDescription()));
        property.setPropertyType(req.getPropertyType());
        property.setLayout(StrUtil.trimToNull(req.getLayout()));
        property.setAreaSqm(req.getAreaSqm());
        property.setFloorInfo(StrUtil.trimToNull(req.getFloorInfo()));
        property.setOrientation(StrUtil.trimToNull(req.getOrientation()));
        property.setDecoration(StrUtil.trimToNull(req.getDecoration()));
        property.setPrice(req.getPrice());
        property.setPriceType(req.getPriceType());
        property.setCommunity(StrUtil.trimToNull(req.getCommunity()));
        property.setAvailableFrom(req.getAvailableFrom());
        property.setRentalMode("rent".equals(req.getPriceType()) ? StrUtil.trimToNull(req.getRentalMode()) : null);
        property.setAddress(StrUtil.trim(req.getAddress()));
        property.setDistrict(StrUtil.trimToNull(req.getDistrict()));
        property.setCity(StrUtil.trimToNull(req.getCity()));
        property.setFacilities(req.getFacilities() != null && !req.getFacilities().isEmpty()
            ? JSONUtil.toJsonStr(req.getFacilities())
            : null);
        property.setContactName(StrUtil.trimToNull(req.getContactName()));
        property.setContactPhone(StrUtil.trimToNull(req.getContactPhone()));
        if (req.getImages() != null && req.getImages().size() > 9)
            throw new BusinessException("图片最多 9 张");
        property.setImages(JSONUtil.toJsonStr(req.getImages() == null ? List.of() : req.getImages()));
        // status 允许省略:新增时由 doCreate 默认草稿,编辑时保持原状态不被清空
        if (req.getStatus() != null) {
            if (req.getStatus() < 1 || req.getStatus() > 3) {
                throw new BusinessException("状态取值不合法");
            }
            property.setStatus(req.getStatus());
        }
    }

    private PropertyDO getOwned(Long id, Long userId) {
        PropertyDO property = propertyMapper.lockById(id);
        if (property == null || userId == null || !userId.equals(property.getUserId())) {
            throw new BusinessException("房源不存在");
        }
        return property;
    }

    private PageResp<PropertyResp> toPage(Page<PropertyDO> page) {
        List<Long> userIds = page.getRecords()
            .stream()
            .map(PropertyDO::getUserId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, MiniappUserDO> users = userIds.isEmpty()
            ? Map.of()
            : appUserMapper.selectByIds(userIds)
                .stream()
                .collect(Collectors.toMap(MiniappUserDO::getId, Function.identity()));
        Long viewerId = MiniappUserContextHolder.getUserId();
        var favorites = viewerId == null || page.getRecords().isEmpty()
            ? java.util.Set.<Long>of()
            : interactionService.favoritedIds(viewerId, page.getRecords().stream().map(PropertyDO::getId).toList());
        List<PropertyResp> list = page.getRecords().stream().map(property -> {
            PropertyResp resp = toResp(property);
            if (viewerId != null) {
                resp.setIsFavorited(favorites.contains(property.getId()));
            }
            MiniappUserDO user = property.getUserId() == null ? null : users.get(property.getUserId());
            if (user != null) {
                fillOwner(resp, user);
            }
            return resp;
        }).toList();
        PageResp<PropertyResp> pageResp = new PageResp<>();
        pageResp.setList(list);
        pageResp.setTotal(page.getTotal());
        return pageResp;
    }

    private void fillOwner(PropertyResp resp, MiniappUserDO user) {
        resp.setOwnerNickname(user.getNickname());
        resp.setOwnerAvatar(user.getAvatar());
        resp.setOwnerIsManager(user.getIsPropertyManager() != null && user.getIsPropertyManager() == 1);
    }

    private PropertyResp toResp(PropertyDO property) {
        return PropertyRespAssembler.toResp(property);
    }

    private int pageNum(PageQuery pageQuery) {
        return pageQuery == null || pageQuery.getPage() == null ? 1 : Math.max(1, pageQuery.getPage());
    }

    private int pageSize(PageQuery pageQuery) {
        return pageQuery == null || pageQuery.getSize() == null ? 10 : Math.max(1, Math.min(100, pageQuery.getSize()));
    }
}
