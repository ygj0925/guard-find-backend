# 阿里云 OSS 房源图片配置

部署本次管理端和后端代码后，在管理端打开 **系统管理 → 系统配置 → 存储配置 → 新增**。直达路由为 `/system/config?tab=storage`。账号需要存储列表和新增权限。本次沿用现有存储表，无需执行建表或初始化 SQL。

## 1. 准备 Bucket 和授权

在阿里云控制台确认 Bucket 名称和所属地域。以下示例沿用小程序静态资源使用的上海桶 `xbzw-web`，也可以换成独立的图片桶。

- 在 RAM 创建专用凭据，按[阿里云 RAM 授权说明](https://help.aliyun.com/zh/oss/user-guide/access-control-base-on-ram-policy)限制访问范围。普通房源图上传需要向房源目录写入对象的 `oss:PutObject` 权限。若在后台管理、移动或删除对象，再按实际功能授权读取、删除、回收站等操作。不要使用主账号密钥。
- 默认对象路径为 `property/admin/{管理用户ID}/{日期}/` 和 `property/miniapp/{小程序用户ID}/{日期}/`。若已有其他存储占用顶层 `property` 目录，新对象会放进 `storage-{存储ID}/property/` 下。此时 RAM 和图片分发规则也要包含这个新前缀。存储 ID 可在存储列表接口的对应记录中查看。
- 公开房源图片需要能通过稳定的 HTTPS 链接在未登录时读取。推荐用单独的图片域名配合私有桶授权回源，限制可读前缀。不要把整个桶、回收站或其他业务文件公开。系统不自动调整 Bucket ACL，不生成长期有效的私有桶签名。
- 管理端和后端通过 HTTPS 传输。确认管理端 RSA 公钥与后端的私钥配对，生产环境使用独立的字段加密密钥。已有加密数据的环境须先做好密钥迁移，避免直接替换造成旧数据无法解密。不要把云密钥放入前端、截图、仓库或聊天。

## 2. 填写存储表单

| 字段 | 示例或填写说明 |
| --- | --- |
| 名称 | 阿里云房源图片 |
| 编码 | `aliyun_oss`，保存后不可修改 |
| 存储类型 | 对象存储（阿里云 OSS 等 S3 兼容服务） |
| Endpoint | `https://oss-cn-shanghai.aliyuncs.com`，只填地域地址，不带桶名或目录 |
| Bucket 名称 | `xbzw-web`，以你的控制台为准 |
| AccessKey ID / AccessKey Secret | 专用 RAM 用户的凭据。编辑时密钥留空会保留原值，变更 ID 必须输入配套密钥 |
| 访问域名 | 已绑定的 HTTPS 图片域名，例如 `https://img.example.com/`。仅当默认域名可直接读图时留空 |
| 启用回收站 | 按需要选择。启用时填写独立目录，例如 `.RECYCLE.BIN/`，保存后不可修改 |

后台支持标准地域 Endpoint 和 [S3 兼容 Endpoint](https://help.aliyun.com/zh/oss/developer-reference/use-aws-sdks-to-access-oss)。例如上海地域的写入请求会使用 `https://s3.oss-cn-shanghai.aliyuncs.com`，默认图片域名为 `https://xbzw-web.oss-cn-shanghai.aliyuncs.com/`。同地域且能访问阿里云内网的后端可填 `https://oss-cn-shanghai-internal.aliyuncs.com`，返回给用户的仍是公网地址。

访问域名只控制图片链接。若上传返回 [PublicEndpointForbidden](https://help.aliyun.com/zh/oss/publicendpointforbidden-error-when-upload-object)，请确认账号是否限制默认公网写入。同地域阿里云服务器可以改用内网 Endpoint。当前 S3 适配器不支持把自定义 CNAME 直接用作写入 Endpoint。

## 3. 选择生效范围

保存后确认该条记录为“启用”。两种配置任选其一。

- **只让房源图片走 OSS（推荐）**。保留系统原默认存储，给后端服务设置环境变量 `GUARDFIND_PROPERTY_IMAGE_STORAGE_CODE=aliyun_oss`，重启后端。它同时作用于后台和小程序的房源上传。指定的编码不存在或被禁用时上传会失败，不会悄悄改存其他位置。
- **将 OSS 用于所有跟随默认存储的上传**。留空上述环境变量，在管理端点击“设为默认”并确认。头像、文件管理等依赖系统默认存储的上传也会切换，需要相应授权。多实例部署请确保每个实例已加载新配置，必要时滚动重启。

## 4. 验证与回退

1. 在房源管理中新建或编辑一套测试房源，上传一张不超过 5 MB 的 JPG 或 PNG。确认 OSS 控制台能找到新对象和缩略图。
2. 用未登录的浏览器打开房源图片链接。若出现 403，检查图片域名、前缀读取权限、回源和防盗链规则。保存房源后再从小程序真机查看列表和详情。
3. 保存配置只校验表单，不会向 OSS 写测试文件。出现签名错误时，检查地域、桶名、AccessKey 是否配对和服务器时钟。若提示“私有密钥解密失败”，检查的是管理端和后端的 RSA 密钥对。
4. 回退时移除专用环境变量并重启，或将原存储重新设为默认。切换不会迁移旧文件或重写已保存的图片 URL，请保留旧域名和存储的读取能力。
