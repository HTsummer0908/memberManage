# 测试机设备信息与 Root 方案记录（Samsung Galaxy Note 20 Ultra 5G）

> 记录时间：2026-12-21  
> 来源：USB 设备信息（`ioreg`）及系统「设置 → 关于手机 → 软件信息」截图识别

---

## 1. 设备硬件与连接标识

| 项目 | 值 |
| :--- | :--- |
| 机型 | Samsung Galaxy Note 20 Ultra 5G（骁龙 865+，开发代号 `c2q`） |
| 精确型号 | `SM-N9860` |
| USB 产品名 | `SAMSUNG_Android`（VID: `0x04e8` / `1256`，PID: `0x6860` / `26720`） |
| 设备序列号 | `R5CR40DSRGF`（11 位序列号，`R4` 对应出厂年月约为 2021 年 4 月） |

---

## 2. 当前系统软件信息（截图识别）

| 字段 | 识别结果 |
| :--- | :--- |
| **One UI 版本** | `5.1` |
| **Android 版本** | `13` |
| **Google Play 系统更新** | `2025年1月1日` |
| **基带版本** | `N9860ZCSDHYD1` |
| **内核版本** | `4.19.113-964403`（`#1 Mon Apr 21 16:19:34 KST 2025`） |
| **编译编号（PDA）** | `TP1A.220624.014.N9860ZCSDHYD1` |
| **Android 的 SE 状态** | `Enforcing`（`SEPF_SM-N9860_12_0001`，`Mon Apr 21 16:24:04 2025`） |
| **Knox 版本** | `Knox 3.9`（`Knox API level 36` / `Knox ML 1.3` / `DualDAR 1.5.0` / `HDM 2.0 - F`） |
| **运营商软件版本** | `SAOMC_SM-N9860_OZL_CHC_13_0013`<br>`CHC/CHC,CHC/TGY` |
| **安全软件版本** | `ASKS v6.9 Release 20240926`<br>`ADP v3.1 Release 20230510`<br>`FIPS BoringSSL v1.7` / `FIPS SKC v2.1` / `FIPS SCrypto v2.5`<br>`SMR Mar-2025 Release 1` |
| **Android 安全补丁级别** | `2025年3月1日` |

---

## 3. 关键识别结论（下载固件前务必核对）

1. **当前运行的是国行 `CHC` 固件，而非港版 `TGY` 固件**：
   - 从 `CHC/CHC,CHC/TGY` 可以看出，设备出厂地区为 **港版（`TGY`）**，但当前实际刷入并运行的是 **中国大陆国行官方固件（`CHC`，多 CSC 包 `OZL`）**。
   - **重要**：下载官方固件提取 `AP` 用 Magisk 修补时，应按当前系统选 **`SM-N9860` + `CHC`**（而不是 `TGY`），精准匹配版本为 **`N9860ZCSDHYD1`**（或更新同位国行版本如 `N9860ZCUDHZE1`）。
2. **Bootloader / Binary 版本位为 `D`（Level 13）**：
   - `N9860ZCS` **`D`** `HYD1` 中的第 9 位 `D` 代表 Binary 13。
   - 刷机时**不可降级**到 Binary 位低于 `D`（13）的旧版固件；`TGY` 若后续新版本已升级到 `E`（Binary 14），如切回港版需留意 Binary 不可回退的问题，保持 `CHC` 原版本直接修补是最稳妥的选择。
3. **非 GKI 内核（`4.19.113`）**：
   - 适合使用 **Magisk 修补官方完整 `AP` 包**；不适合直接刷入通用 GKI 版 KernelSU，也不建议刷 Google 类原生 / AOSP（会导致三星闭源 IMS / VoLTE 在大陆通话受影响，且丢失 S Pen 与原厂相机算法）。

---

## 4. 选定方案：保留 One UI 5.1 + Magisk Root

### 前置注意事项
- **数据清空两次**：解锁 Bootloader（BL）会清空一次数据；首次刷入修补后的 `AP` 配合 `CSC` 也会清空数据，务必提前全量备份。
- **Knox 永久熔断（`0x1`）**：解锁 BL 后不可逆转，Samsung Pay、安全文件夹、Samsung Pass 将永久不可用。
- **刷机环境（当前宿主机为 macOS）**：建议在 Windows 电脑或 Mac 上的 Windows 虚拟机（Parallels Desktop / VMware Fusion 开启 USB 直通）中使用 **三星 USB 驱动 + Odin3 v3.14.4**。

### 刷机与 Root 操作步骤
1. **下载官方固件**：
   - 在 SamFW / SamMobile（或跨平台工具 Bifrost）搜索 `SM-N9860`，地区选 **`CHC`**，下载 **`N9860ZCSDHYD1`** 官方五件套压缩包并解压得到 `BL_`、`AP_`、`CP_`、`CSC_`、`HOME_CSC_`。
2. **开启 OEM 解锁并解锁 Bootloader**：
   - 手机进入「设置 → 关于手机 → 软件信息」连点编译编号 7 次开启开发者选项，确认开启 **OEM 解锁**（若暂未显示，确保联网并手动检查一次更新）。
   - 关机并拔掉 USB 线，同时按住 **音量上（+）+ 音量下（-）** 插线进入警告界面，**长按音量上键（+）** 进入确认页面并确认解锁 BL。
   - 重启开机向导时**务必连网**（防止 VaultKeeper 回锁），并在开发者选项确认 **OEM 解锁** 呈已开启且灰色状态。
3. **使用 Magisk 修补 `AP` 固件**：
   - 安装最新版官方 **Magisk APK**（`topjohnwu/Magisk`）。
   - 将完整原版 **`AP_N9860ZCSDHYD1...tar.md5`** 传入手机存储（不要手动解压）。
   - 打开 Magisk →「安装」→「选择并修补一个文件」→ 选中 `AP_*.tar.md5` → 生成 `magisk_patched-*.tar` 后传回电脑。
4. **Odin 线刷（首次 Root 必须用 `CSC`）**：
   - 关机拔线，按住 **音量上 + 音量下** 插线，**短按音量上键（+）** 进入 Download Mode。
   - 在 Odin3 v3.14.4 中填入：
     - `BL`：原版 `BL_*.tar.md5`
     - `AP`：修补后的 `magisk_patched-*.tar`
     - `CP`：原版 `CP_*.tar.md5`
     - `CSC`：原版 **`CSC_OZL_*.tar.md5`**（**不要选 `HOME_CSC`**）
   - 点击 `Start` 刷入，完成后手机重启；如提示恢复出厂设置（Factory Data Reset），按提示确认。
5. **完成初始化**：
   - 开机联网后补装完整版 Magisk APK（若仅显示占位图标），打开 Magisk 按提示完成「修复运行环境」并重启一次即可。

---

## 5. Root 后推荐模块与进阶工具

- **防检测 / 隐藏 Root**：
  - Magisk 内开启 **Zygisk**（或安装 **Zygisk Next**）
  - **Shamiko**：配合 Magisk「配置排除列表」（勾选需要屏蔽检测的银行/支付/政务 App，但**不要打开**「遵守排除列表」）
  - **LSPosed + Hide My Applist（隐藏应用列表）**：按需屏蔽应用层包名检测
  - **Play Integrity Fix**：按需用于海外服务设备完整性校验
- **后台控制与系统精简**：
  - **Hail（雹） / Ice Box（冰箱）**（Root 模式冻结后台应用）
  - **Thanox**（自启、唤醒、权限与情景控制）
  - **App Manager**（开源系统组件分析与禁用）
- **性能、网络与备份**：
  - **Scene**（调度与温控/功耗监控）
  - **AdAway**（Root 系统级 Hosts 去广告）
  - **Move Certificates / MagiskTrustUserCerts**（Android 13 抓包 HTTPS 用户证书同步至系统区）
  - **Swift Backup / Neo Backup**（应用 + 数据完整备份）
