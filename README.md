# 蓝牙键盘鼠标 · Bluetooth Keyboard & Mouse

把 Android 手机变成一台**标准蓝牙 HID 键盘 + 相对鼠标**。电脑、平板、Android TV 等主机只需要在系统蓝牙设置中配对，**主机端无需安装任何软件**。

本应用通过 Android 的 `BluetoothHidDevice`（API 28+）注册一个组合 HID 设备：

- **Keyboard**：Report ID 1，标准 6KRO 键盘 + 修饰键 + LED 输出
- **Mouse**：Report ID 2，5 键相对鼠标 + 垂直滚轮

APK 由 GitHub Actions 自动编译，仓库不保存构建产物。

---

## 功能

### 普通模式

- 六排屏幕键盘：顶部 Esc / F1–F12 功能键行 + 字母、数字、符号、方向键、Enter、Tab、退格等
- 相对触摸板：单指移动、**长按 300ms 后移动 = 按住左键拖动**、双指滚动、双指轻点右键、三指轻点中键
- 触摸板下方新增 **左键 / 中键 / 右键** 按键条；中键单击为中键点击，在中键上滑动则进入滚轮模式，手指滑出按钮范围也会持续滚动直到离开屏幕
- 键盘 / 触摸板可分别开启或关闭（至少保留一个）
- 触摸板可放在键盘的**上 / 下 / 左 / 右**
- 键盘保持固定宽高比，不会被拉伸变形
- 键盘与触摸板同时显示时：接触触摸板的一边紧贴触摸板，其对边贴住工作区外缘；键盘在另一方向居中
- 键盘尺寸滑杆改变键盘占位，从而移动分割线；鼠标按键条悬浮在触摸板底部，不隔开键盘与触摸板
- 单个“键盘大小”滑杆（60% – 140%）用于移动键盘/触摸板的**分割线**：向键盘方向移动则键盘区变大，向触摸板方向移动则触摸板区变大
- 只显示键盘或只显示触摸板时，布局面板中隐藏“键盘大小”滑杆
- 触摸板灵敏度可调
- 布局和比例持久化，旋转屏幕后仍然适用

### 悬浮模式

- 进入后**触摸板铺满全屏**
- 所有浮动控件位于触摸板上层，可任意摆放
- 默认包含一个可移动的 **“⚙ 设置”** 控件
- **长按控件 = 持续按住该按键**（类似键盘长按，系统可自动连发），不再进入编辑布局
- 在设置面板打开“编辑浮动控件”后，可拖动控件调整位置；单击控件编辑名称/键值/删除
- **添加控件时先创建一个不绑定任何键值的空白控件**，再通过编辑菜单配置
- 编辑布局时单击控件打开“编辑控件”菜单：左下角“关闭”放弃修改，右下角“确定”应用
- 可修改控件名称；“更改键值”支持**单键**和**组合键**
- 单键页使用全屏自带键盘，键盘右侧固定“鼠标”区：左键 / 右键 / 中键 / 滚↑ / 滚↓，点按即绑定并返回编辑菜单
- 所有弹窗均采用与设置面板一致的全宽圆角底部面板样式
- 组合键页预留屏幕 15% 显示按键卡片，键盘占满剩余空间；键盘右侧“鼠标”区提供左键 / 右键 / 中键
- 组合键卡片显示为 `A + B + 空格`（无 `|`），每张卡片右上角 × 可删除该键或鼠标动作
- 删除控件需在菜单中标记并点“确定”后生效
- “⚙ 设置”与“⌨ 键盘”控件固定保留、不可改名/改键/删除：
  - 设置：单击打开设置面板
  - 键盘：单击调起**手机系统输入法**，ASCII 输入内容通过 HID 发送到主机
  - 标准 HID 键盘无法直接发送中文候选；需要中文时请使用主界面的键盘把拼音发送给主机输入法
- 默认的“左键/右键”是普通可编辑控件，分别绑定鼠标左键/右键动作
- 自动吸附边界，位置按屏幕比例保存
- 屏幕键盘以浮层显示，仍位于浮动控件下方

### 连接管理

- 一键开启 300 秒可发现模式
- 列出已配对设备，点击即可主动连接
- 连接状态、主机名称实时显示
- 断开 / 注销 HID 设备
- 完整的中文配对与使用说明

---

## 安装

1. 从 [Releases](https://github.com/KDJCPM/Bluetooth-Keyboard-Mouse/releases) 下载最新 APK，或在 Actions 构建产物中下载。
2. 在手机上允许“安装未知应用”并安装。
3. 打开应用，授予“附近的设备”权限（Android 12+）。
4. 保持应用在前台，点“连接” → “允许被发现”。
5. 在电脑 / 平板 / Android TV 的蓝牙设置中搜索手机并配对。
6. 在应用内选择已配对主机，或直接从主机端连接。

> 第一次连接前不要让应用被系统杀死。HID 配置文件只有在应用完成注册后才会出现在主机的配对结果中。

---

## 兼容性

- **最低系统**：Android 9（API 28），因为 `BluetoothHidDevice` 从 API 28 开始提供
- 手机厂商必须保留 `BluetoothHidDevice` 配置文件；部分定制 ROM 可能裁掉
- 主机端不需要任何客户端，支持标准蓝牙 HID 的系统均可（Windows、macOS、Linux、Android、iPadOS 等）
- 个别 Android TV 需要在“蓝牙配件 / 添加设备”中配对
- 使用期间屏幕保持常亮

---

## 权限

| 权限 | 用途 |
| --- | --- |
| `BLUETOOTH_CONNECT` | 注册 HID 设备、读取已配对设备、发送报告 |
| `BLUETOOTH_ADVERTISE` | 让手机进入可发现模式 |
| `BLUETOOTH` / `BLUETOOTH_ADMIN`（≤ Android 11） | 旧系统蓝牙访问 |

应用**没有申请 `INTERNET` 权限**，完全离线运行。

---

## 技术结构

```
app/src/main/java/com/kdjcp/btinput/
├── MainActivity.java          普通模式 UI、布局设置、连接管理
├── FloatingActivity.java      全屏触摸板 + 浮动控件模式、控件编辑菜单
├── KeyCaptureActivity.java    单键 / 组合键全屏捕获页
├── core/
│   ├── HidManager.java        BluetoothHidDevice 注册、SDP、回调和连接状态
│   ├── HidInput.java          HID 报告构造（键盘 8 字节 / 鼠标 4 字节）
│   ├── HidKeys.java           HID Usage ID 映射
│   ├── FloatingControl.java   浮动控件模型与 JSON 序列化
│   └── Prefs.java             布局、比例、灵敏度、悬浮控件持久化
└── ui/
    ├── HidKeyboardView.java   自绘六排键盘（Esc/F 行、粘滞修饰键、长按连发、按键捕获）
    ├── HidImeEditText.java    系统输入法到 HID 的桥接编辑器
    ├── MouseButtonBar.java    普通模式触摸板下方的左/中/右键与中键滚动
    ├── FloatingControlView.java 长按=持续按键、编辑模式拖动
    ├── TouchpadView.java      相对移动、双指滚动、点击手势
    ├── SplitPaneLayout.java   四向分区布局
    ├── FloatingLayer.java     悬浮控件层
    ├── FloatingControlView.java 可拖动控件
    ├── SheetDialog.java       深色圆角底部面板
    └── Ui.java                程序化设计系统
```

报告描述符同时声明 Keyboard 和 Mouse 两个 Application Collection，使用 `SUBCLASS1_COMBO` 注册。主机不需要驱动或客户端。

---

## 构建

仓库使用 GitHub Actions，工作流见 [`.github/workflows/android.yml`](.github/workflows/android.yml)。

每次推送到 `main` 会自动：

1. 安装 JDK 17 与 Android SDK 35
2. 执行 `./gradlew assembleDebug`
3. 上传 `Bluetooth-Keyboard-Mouse-v1.7.0-debug.apk` 构建产物
4. 更新滚动预发布 Release `latest-build`

也可以在 Actions 页面手动运行 `workflow_dispatch`。本地构建不是必需的。

仓库内的 `keystore/debug.keystore` 是固定的 **调试签名**（密码公开），用于让连续的滚动构建可以覆盖安装；它不是发布签名，也不应复用于上架商店的正式版本。

---

## 设计参考

- 普通模式的分区布局与设置组织参考了上传的 **io.appground.blek** 应用。
- 悬浮模式的自由摆放、编辑模式、归一化坐标和“控件永远位于内容上层”的交互，参考了 [SuperTurtleDev/anland](https://github.com/SuperTurtleDev/anland) `legacy` 分支中的 Android HUD 浮动控件（`consumers/anland_v5/android_consumer/app/src/main/java/com/anland/consumer/hud/`）。该 HUD 与 Anland 的 Linux 输入事件、显示协议及 GPLv3 代码强耦合，无法直接作为独立组件复用；因此本项目面向 Bluetooth HID 场景重写了等价的浮动控件层，保留其核心交互而不引入其显示栈。

## 悬浮控件实现说明

`legacy` 分支里的 HUD 使用 `HudButton` / `HudLayout` 做归一化坐标，`HudOverlayView` 负责编辑模式、拖动和吸附，`DefaultHudLayout2` 提供默认的“设置”等控件。本项目的对应实现是：

| anland legacy HUD | 本项目 |
| --- | --- |
| `HudButton`（位置、尺寸、颜色、动作） | `FloatingControl` |
| `HudOverlayView`（编辑/拖动/吸附） | `FloatingLayer` + `FloatingControlView` |
| `DefaultHudLayout2` 默认布局 | `FloatingControl.defaults()` |
| `HudHost`（向桌面注入输入） | `HidInput`（向主机发送 HID 报告） |

因此交互模型一致，但输入后端从 Linux evdev 换成了 Android `BluetoothHidDevice`。

---

## License

MIT
