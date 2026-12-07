-- liquibase formatted sql

-- changeset guardfind:property-form-dictionaries-1 dbms:mysql
-- comment Initialize property form dictionaries without overwriting existing entries.
INSERT INTO sys_dict (name, code, description, is_system, create_user, create_time)
SELECT seed.name, seed.code, seed.description, b'0', 1, NOW()
FROM (
    SELECT '房源户型' AS name, 'property_layout' AS code, '值以实际居室数开头，如 2室1厅1卫。5室及以上匹配小程序 5居+。' AS description
    UNION ALL
    SELECT '房源楼层' AS name, 'property_floor' AS code, '值使用低楼层、中楼层、高楼层。具体楼层由表单单独选择。' AS description
    UNION ALL
    SELECT '房源朝向' AS name, 'property_orientation' AS code, '值使用东、南、西、北、南北、东南、西南、东北、西北。' AS description
    UNION ALL
    SELECT '房源装修' AS name, 'property_decoration' AS code, '保存为装修文字，值最多 20 个字符。' AS description
    UNION ALL
    SELECT '房源亮点与设施' AS name, 'property_facility' AS code, '前八项对应小程序筛选亮点，修改显示标签时保留原值。新增设施值最多 20 个字符。' AS description
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict d WHERE d.deleted = 0 AND d.code = seed.code
);

INSERT INTO sys_dict_item (label, value, sort, status, dict_id, create_user, create_time)
SELECT seed.item_value, seed.item_value, seed.seq, 1, d.id, 1, NOW()
FROM (
    SELECT 'property_layout' AS code, '1室0厅1卫' AS item_value, 1 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '1室1厅1卫' AS item_value, 2 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '1室2厅1卫' AS item_value, 3 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '2室0厅1卫' AS item_value, 4 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '2室1厅1卫' AS item_value, 5 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '2室1厅2卫' AS item_value, 6 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '2室2厅1卫' AS item_value, 7 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '2室2厅2卫' AS item_value, 8 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '3室1厅1卫' AS item_value, 9 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '3室1厅2卫' AS item_value, 10 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '3室2厅1卫' AS item_value, 11 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '3室2厅2卫' AS item_value, 12 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '3室2厅3卫' AS item_value, 13 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '4室1厅1卫' AS item_value, 14 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '4室2厅2卫' AS item_value, 15 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '4室2厅3卫' AS item_value, 16 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '5室2厅2卫' AS item_value, 17 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '5室2厅3卫' AS item_value, 18 AS seq
    UNION ALL
    SELECT 'property_layout' AS code, '6室2厅3卫' AS item_value, 19 AS seq
    UNION ALL
    SELECT 'property_floor' AS code, '低楼层' AS item_value, 1 AS seq
    UNION ALL
    SELECT 'property_floor' AS code, '中楼层' AS item_value, 2 AS seq
    UNION ALL
    SELECT 'property_floor' AS code, '高楼层' AS item_value, 3 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '东' AS item_value, 1 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '南' AS item_value, 2 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '西' AS item_value, 3 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '北' AS item_value, 4 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '南北' AS item_value, 5 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '东南' AS item_value, 6 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '西南' AS item_value, 7 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '东北' AS item_value, 8 AS seq
    UNION ALL
    SELECT 'property_orientation' AS code, '西北' AS item_value, 9 AS seq
    UNION ALL
    SELECT 'property_decoration' AS code, '毛坯' AS item_value, 1 AS seq
    UNION ALL
    SELECT 'property_decoration' AS code, '简装' AS item_value, 2 AS seq
    UNION ALL
    SELECT 'property_decoration' AS code, '精装' AS item_value, 3 AS seq
    UNION ALL
    SELECT 'property_decoration' AS code, '豪装' AS item_value, 4 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '近地铁' AS item_value, 1 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '拎包入住' AS item_value, 2 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '允许养宠' AS item_value, 3 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '独立卫浴' AS item_value, 4 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '带阳台' AS item_value, 5 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '家具齐全' AS item_value, 6 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '地暖' AS item_value, 7 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '有车位' AS item_value, 8 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '空调' AS item_value, 9 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '冰箱' AS item_value, 10 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '洗衣机' AS item_value, 11 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '热水器' AS item_value, 12 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '电视' AS item_value, 13 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '微波炉' AS item_value, 14 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '燃气灶' AS item_value, 15 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '宽带' AS item_value, 16 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '电梯' AS item_value, 17 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '床' AS item_value, 18 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '衣柜' AS item_value, 19 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '沙发' AS item_value, 20 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '书桌' AS item_value, 21 AS seq
    UNION ALL
    SELECT 'property_facility' AS code, '近公交' AS item_value, 22 AS seq
) AS seed
JOIN sys_dict d ON d.code = seed.code AND d.deleted = 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict_item i WHERE i.dict_id = d.id AND i.value = seed.item_value AND i.deleted = 0
);
