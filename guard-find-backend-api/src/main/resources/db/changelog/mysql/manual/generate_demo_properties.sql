-- 仅供开发/测试库手动执行，MySQL 8.0+。先完成 backend 的 Liquibase 迁移，再选中测试库执行整份脚本。
-- 运行后房源直接上架，地址、坐标、价格均为演示数据，封面使用项目的楼房插画。不要导入生产库。
-- 修改下列参数即可扩容。按演示地址补缺，重复执行不覆盖旧房源（含已下架和已软删除的房源）。
-- 要测试另一组联系人，可在首次执行前修改参数，或增加数量，仅新增的房源会使用新配置。
SET NAMES utf8mb4;
SET @demo_count = 20;             -- 1 至 200 的整数。每 20 套覆盖全部模板，默认两页。
SET @demo_owner_id = NULL;        -- 可选，填 gf_miniapp_user.id，如 10001。留空由后台管理。
SET @demo_contact_phone = NULL;   -- 可选，填带单引号的测试账号手机号，可以和房东不同。
SET @demo_cover = 'https://xbzw-web.oss-cn-shanghai.aliyuncs.com/assats/3d/building.png';

SET @demo_error = CASE
    WHEN @demo_count IS NULL OR NOT REGEXP_LIKE(CAST(@demo_count AS CHAR), '^([1-9][0-9]?|1[0-9]{2}|200)$')
        THEN '房源数量需为 1 至 200 的整数'
    WHEN @demo_owner_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM gf_miniapp_user WHERE id = @demo_owner_id AND deleted = 0 AND account_status = 1
    ) THEN '房东不存在或已停用'
    WHEN @demo_contact_phone IS NOT NULL AND NOT REGEXP_LIKE(@demo_contact_phone, '^1[3-9][0-9]{9}$')
        THEN '请填写有效的 11 位测试手机号'
END;

-- 单条 INSERT 原子写入。使用自增主键，演示编号仅用于识别和防重。
INSERT INTO gf_property (
    user_id, title, description, property_type, layout, area_sqm, floor_info, orientation, decoration,
    price, price_type, price_unit, rental_mode, community, available_from, recommended,
    city, district, region_code, address, public_latitude, public_longitude, location_label,
    facilities, images, contact_name, contact_phone, status, create_time
)
WITH RECURSIVE seq(n) AS (
    SELECT 1 WHERE @demo_error IS NULL
    UNION ALL SELECT n + 1 FROM seq WHERE n < @demo_count
),
-- 位置和线路名称与小程序一致，便于验证区域、板块、线路、站点和关键字组合筛选。
places(k, city, district, code, area_name, station, lat, lng, estate) AS (
    SELECT  1, '上海市', '浦东新区', '310115', '陆家嘴', '2号线陆家嘴站',       31.2396, 121.5023, '映江里'
    UNION ALL SELECT  2, '上海市', '浦东新区', '310115', '洋泾',   '6号线北洋泾路站',     31.2394, 121.5524, '白帆公寓'
    UNION ALL SELECT  3, '上海市', '浦东新区', '310115', '塘桥',   '4号线塘桥站',         31.2098, 121.5190, '春岸庭'
    UNION ALL SELECT  4, '上海市', '浦东新区', '310115', '张江',   '2号线张江高科站',     31.2029, 121.5874, '竹影园'
    UNION ALL SELECT  5, '上海市', '黄浦区',   '310101', '南京东路','2号线人民广场站',     31.2328, 121.4750, '拾光里'
    UNION ALL SELECT  6, '上海市', '黄浦区',   '310101', '外滩',   '10号线南京东路站',    31.2380, 121.4850, '枫桥公馆'
    UNION ALL SELECT  7, '上海市', '闵行区',   '310112', '莘庄',   '1号线莘庄站',         31.1112, 121.3855, '晴川苑'
    UNION ALL SELECT  8, '上海市', '闵行区',   '310112', '七宝',   '9号线七宝站',         31.1551, 121.3500, '听雨庭'
    UNION ALL SELECT  9, '上海市', '徐汇区',   '310104', '徐家汇', '1号线徐家汇站',       31.1942, 121.4375, '南园雅居'
    UNION ALL SELECT 10, '上海市', '静安区',   '310106', '静安寺', '7号线静安寺站',       31.2242, 121.4465, '澄光花园'
    UNION ALL SELECT 11, '上海市', '杨浦区',   '310110', '五角场', '10号线五角场站',      31.2990, 121.5140, '青云公寓'
    UNION ALL SELECT 12, '上海市', '虹口区',   '310109', '曲阳路', '8号线曲阳路站',       31.2768, 121.4970, '榆荫里'
    UNION ALL SELECT 13, '上海市', '长宁区',   '310105', '天山路', '2号线娄山关路站',     31.2112, 121.4038, '西窗庭'
    UNION ALL SELECT 14, '上海市', '嘉定区',   '310114', '南翔',   '11号线南翔站',        31.2968, 121.3233, '小满新居'
    UNION ALL SELECT 15, '上海市', '松江区',   '310117', '佘山',   '9号线佘山站',         31.1042, 121.2290, '林溪别院'
    UNION ALL SELECT 16, '上海市', '青浦区',   '310118', '朱家角', '17号线朱家角站',      31.1002, 121.0480, '栖湖苑'
    UNION ALL SELECT 17, '杭州市', '西湖区',   '330106', '文新',   '2号线文新站',         30.2888, 120.0999, '桂雨公寓'
    UNION ALL SELECT 18, '深圳市', '南山区',   '440305', '粤海',   '1号线高新园站',       22.5407, 113.9668, '星湾里'
    UNION ALL SELECT 19, '广州市', '天河区',   '440106', '天河路', '3号线体育西路站',     23.1312, 113.3210, '木棉小筑'
    UNION ALL SELECT 20, '北京市', '朝阳区',   '110105', '望京',   '15号线望京站',        39.9989, 116.4702, '云杉园'
),
-- 首轮覆盖不同月租档位和面积区间，另含单间、短租、出售、别墅及商铺。
units(k, kind, rent_mode, rooms, sqm, floor_no, facing, amount, wait_days, features) AS (
    SELECT  1, 'apartment', 'whole', '2室1厅1卫', 78, '15/18', '南北', 8800, 0, JSON_ARRAY('近地铁','带阳台','家具齐全')
    UNION ALL SELECT  2, 'house',     'shared', '2室1厅1卫',  23, '8/12',  '南',   2600,  5, JSON_ARRAY('近地铁','独立卫浴','拎包入住')
    UNION ALL SELECT  3, 'house',     'whole',  '3室2厅2卫', 109, '3/12',  '东南', 7200, 18, JSON_ARRAY('允许养宠','带阳台','有车位')
    UNION ALL SELECT  4, 'apartment', 'whole',  '1室1厅1卫',  42, '6/16',  '东',   4200,  0, JSON_ARRAY('拎包入住','家具齐全')
    UNION ALL SELECT  5, 'apartment', 'shared', '2室1厅1卫',  28, '17/20', '南北', 2800,  7, JSON_ARRAY('近地铁','拎包入住','独立卫浴')
    UNION ALL SELECT  6, 'apartment', 'short',  '1室0厅1卫',  32, '5/10',  '西南',  380,  0, JSON_ARRAY('独立卫浴','家具齐全')
    UNION ALL SELECT  7, 'house',     'whole',  '2室1厅1卫',  68, '2/6',   '北',   3600, 10, JSON_ARRAY('近地铁','允许养宠')
    UNION ALL SELECT  8, 'house',     'shared', '3室1厅1卫',  20, '5/6',   '西',   1800, 30, JSON_ARRAY('家具齐全','带阳台')
    UNION ALL SELECT  9, 'house',     'whole',  '4室2厅2卫', 138, '11/18', '南',  15600, 45, JSON_ARRAY('地暖','近地铁','有车位')
    UNION ALL SELECT 10, 'villa',     'whole',  '6室3厅4卫', 336, '1/3',   '南北',56800, 60, JSON_ARRAY('地暖','有车位','允许养宠')
    UNION ALL SELECT 11, 'apartment', 'room',   '1室0厅1卫',  26, '3/8',   '东北', 2300,  0, JSON_ARRAY('独立卫浴','近地铁')
    UNION ALL SELECT 12, 'house',     'whole',  '2室2厅1卫',  85, '6/15',  '西北', 5900,  9, JSON_ARRAY('近地铁','带阳台','地暖')
    UNION ALL SELECT 13, 'shop',      'whole',  '临街商铺',  125, '1/8',   '东',  23800, 15, JSON_ARRAY('近地铁','有车位')
    UNION ALL SELECT 14, 'house',     'shared', '3室2厅1卫',  16, '2/9',   '北',    960,  0, JSON_ARRAY('家具齐全')
    UNION ALL SELECT 15, 'villa',     'whole',  '5室2厅3卫', 235, '2/3',   '南',  29800, 35, JSON_ARRAY('有车位','带阳台','地暖')
    UNION ALL SELECT 16, 'house',     NULL,     '4室2厅2卫', 165, '8/9',   '西南',3860000,0, JSON_ARRAY('带阳台','有车位')
    UNION ALL SELECT 17, 'apartment', 'short',  '1室1厅1卫',  36, '3/12',  '南',    260,  0, JSON_ARRAY('拎包入住','允许养宠')
    UNION ALL SELECT 18, 'apartment', 'whole',  '1室1厅1卫',  48, '21/24', '东南', 6500,  5, JSON_ARRAY('家具齐全','近地铁')
    UNION ALL SELECT 19, 'house',     'shared', '2室1厅1卫',  25, '6/10',  '东',   2400,  0, JSON_ARRAY('带阳台','独立卫浴')
    UNION ALL SELECT 20, 'house',     'whole',  '3室2厅1卫', 118, '8/20',  '南北',12500, 26, JSON_ARRAY('近地铁','地暖','有车位')
),
samples AS (
    SELECT seq.n, p.*, CONCAT(p.city, p.district, p.area_name, ' · ', p.estate, ' · GF-DEMO-', LPAD(seq.n, 3, '0')) AS demo_address
    FROM seq JOIN places p ON p.k = MOD(seq.n - 1, 20) + 1
)
SELECT @demo_owner_id, CONCAT('【演示】', s.estate, ' · ', u.rooms, ' ', LPAD(s.n, 3, '0')),
       CONCAT('仅供测试，非真实房源。', s.area_name, '板块，', s.station, '。'),
       u.kind, u.rooms, u.sqm, u.floor_no, u.facing, '精装',
       u.amount + 10 * FLOOR((s.n - 1) / 20), IF(u.rent_mode IS NULL, 'sale', 'rent'),
       CASE WHEN u.rent_mode IS NULL THEN NULL WHEN u.rent_mode = 'short' THEN 'day' ELSE 'month' END,
       u.rent_mode, s.estate, DATE_ADD(CURDATE(), INTERVAL u.wait_days DAY), MOD(s.n, 4) = 1,
       s.city, s.district, s.code, s.demo_address, s.lat, s.lng, CONCAT('演示点 · ', s.station),
       u.features, JSON_ARRAY(@demo_cover), '演示管家', @demo_contact_phone, 2, DATE_SUB(NOW(), INTERVAL s.n MINUTE)
FROM samples s
JOIN units u ON u.k = s.k
LEFT JOIN gf_property old ON old.address = CAST(s.demo_address AS BINARY)
WHERE old.id IS NULL;

SELECT ROW_COUNT() AS inserted_count, COALESCE(@demo_error, '执行完成，已有演示地址自动跳过') AS result;
