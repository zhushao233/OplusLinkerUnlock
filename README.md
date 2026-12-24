# 设备互联键鼠解锁（LSPosed 模块）

针对 `com.oplus.linker`（设备互联 / OPSynergy）ColorOS 17 新版本新增的手机端键鼠共享门禁。

> 本模块是 [ReubenChe/OPPO-Mouse-Sharing](https://github.com/ReubenChe/OPPO-Mouse-Sharing) 的配套修复模块，搭配它使用。
>
> `OPPO-Mouse-Sharing` 负责电脑端复用 OPPO 互联的原生协同接口，本模块负责解除新版手机端 `设备互联`（`com.oplus.linker` 17.25.x）新增的键鼠共享门禁。两者是互补关系，不是替代关系：只装电脑端助手、新版手机端仍会拒绝共享；只启用本模块、也需要电脑端助手来发起键鼠共享。

## 下载

- [GitHub Releases](https://github.com/zhushao233/OplusLinkerUnlock/releases)
- [仓库源码](https://github.com/zhushao233/OplusLinkerUnlock)

## 结论

对比 `17.7.30`（可用）与 `17.25.6`（手机更新后版本）：

- 旧版没有 `isLocalDeviceSupportKMShare()` 这一层门禁。
- 新版新增：
  - `com.oplus.linker.keymouselink.utils.CommonUtils.isLocalDeviceSupportKMShare(Context)`
  - `KmsCoreManager.initKmsLink()/startKmsLink()` 检查该值
  - `KmsMsgSyncImpl.handleReceiveData()`、`KmsInputManager.onKmsConnected()` 等也检查该值
- 该值最终落到 `defpackage.l10.l(Context)`。新版这里多了一个折叠屏条件：
  - `jy0.g()` = `oplus.hardware.type.fold && !oplus.software.fold_remap_display_disabled`
  - 再加上 `!l10.t()`（ability_level）、反射检查、`com.oplus.linker.kmslink.disable`、`OplusBuild.getOplusOSVERSION() > 37`
- 普通直板手机在 `jy0.g()` 这里直接为 false，于是：
  - 手机不再向 PC 声明 `ScreenShareAbility=2000`
  - KMS 服务拒绝/忽略键鼠数据

所以 PC 端的 `OPPO-Mouse-Sharing` 无论怎么改都绕不过——门禁在手机的 `com.oplus.linker` 进程内。

## 本模块做了什么

在 `com.oplus.linker` 的所有进程中 hook 以下方法，直接返回 `true`：

| 类 / 方法 | 作用 |
| --- | --- |
| `defpackage.l10.l(Context)` | 本地设备“支持 KM 共享”的总判定；同时让手机向 PC 声明 KM 能力 |
| `com.oplus.linker.keymouselink.utils.CommonUtils.isLocalDeviceSupportKMShare(Context)` | KMS 门禁静态入口 |
| `com.oplus.linker.keymouselink.utils.CommonUtils.isLocalDeviceSupportKMShare()` | KMS 门禁实例入口 |
| `com.oplus.linker.keymouselink.utils.CommonUtils$Companion.isLocalDeviceSupportKMShare(Context)` | Kotlin Companion 实际实现 |

若 `l10.l` 类名在后续版本中变化，会退回 hook `defpackage.jy0.g()`（折叠屏 feature 判定），仅作为兜底。

没有 hook `l10.k(Context)`，所以只解锁键鼠共享（`ScreenShareAbility=2000`），不强行声明屏幕扩展/镜像能力（`3000`/`1000`）。

## 构建

要求：Android SDK 37 build-tools、JDK 21、Gradle 9.6（项目自带 wrapper）。

```powershell
$env:JAVA_HOME='C:\Program Files\Zulu\zulu-21'
.\gradlew.bat :app:assembleDebug
```

产物：

```
app/build/outputs/apk/debug/app-debug.apk
```

`META-INF/xposed/module.prop` 已设置 `staticScope=true`，`scope.list` 为 `com.oplus.linker`；安装后在 LSPosed 中启用模块即可，通常无需手动勾选作用域。

## 安装与验证

> v1.0.1 起模块移除了启动 Activity，安装后不会出现桌面图标或 APP 界面，只在 LSPosed 管理器中管理。

1. 安装 Release 中的 `OplusLinkerUnlock-v1.0.1.apk`。
2. LSPosed 管理器 → 模块 → 启用“设备互联键鼠解锁”；确认作用域含 `设备互联 (com.oplus.linker)`。
3. 强制停止“设备互联”，重启手机（保证 `:app`、`:service` 等进程都重新注入）。
4. 电脑端用 OPPO 互联连接手机，运行 `OPPO-Mouse-sharing` 助手；此时应能勾选/启用键鼠共享。
5. 可查看日志：

```powershell
adb logcat -s OplusLinkerUnlock OplusLinkerUnlock:V
```

或看 LSPosed 日志里本模块的 `hooked ...` 输出。

## 已知限制

- 这是对 OPPO 私有实现的 hook，类名会被混淆；当前按 `com.oplus.linker 17.25.6` 编写。后续更新若改变类名/调用链，模块可能失效。
- 若手机端 hook 成功后 PC 端仍提示失败，请把电脑端 OPPO 互联从 `17.100.11` 退回 `17.100.10`（`OPPO-Mouse-Sharing` 只实机验证过 `17.100.10`）。
- 若 `start_screen_share` 仍有服务端校验，则可能需要同时研究服务端返回/账号侧策略；当前版本没有看到除本地 `l10.l` 之外的关键门禁。
