# 后端环境锁与 `.env` 加密说明（含解除方法）

为防止后端服务与 API 密钥被随意复制到其他机器或域名运行，服务端已启用两层可逆保护：

1. **运行环境锁 + Host 白名单（`app/core/env_lock.py`）**
   - 启动时校验当前机器的 SHA-256 指纹（基于 `hostname + /etc/machine-id`），未授权机器直接拒绝启动。
   - HTTP 请求中间件校验 `Host` 请求头，非白名单域名/IP 直接返回 `403 Forbidden`。
2. **`.env` 密钥加密工具（`scripts/env_vault.py`）**
   - 使用 `Fernet`（AES-128-CBC + HMAC-SHA256）+ `PBKDF2HMAC` 将 `.env` 加密为 `.env.enc`（`chmod 600`）。
   - 支持 `--machine-bound`（绑定当前机器指纹，拷贝到其他机器无法解密）或 `--key <口令>`（便携加密）。

---

## 常用命令

```bash
# 查看当前机器指纹
python scripts/env_vault.py fingerprint

# 将 .env 加密为 .env.enc（绑定本机）
python scripts/env_vault.py encrypt --machine-bound

# 用口令加密（便于备份迁移）
python scripts/env_vault.py encrypt --key "你的强口令"
```

---

## 解除方法（3 种任选）

### 方法 1：一键关闭环境锁（最快，推荐调试/迁移时用）
在 `.env` 中修改或添加：
```env
ENV_LOCK_ENABLED=false
```
然后重启服务：
```bash
systemctl restart class-agent   # 云服务器
```

### 方法 2：为新机器/新域名放行（保留锁定）
1. 在新机器运行 `python scripts/env_vault.py fingerprint` 获取指纹；
2. 在 `.env` 中追加：
```env
ENV_LOCK_ALLOWED_FINGERPRINTS=旧指纹,新指纹
ENV_LOCK_ALLOWED_HOSTS=127.0.0.1,localhost,::1,10.0.2.2,新服务器IP或域名
```
3. 重启服务。

### 方法 3：解密还原 `.env.enc`
```bash
# 机器绑定加密的还原（必须在原授权机器上执行）
python scripts/env_vault.py decrypt --machine-bound

# 口令加密的还原（任意机器均可）
python scripts/env_vault.py decrypt --key "你的强口令"
```
