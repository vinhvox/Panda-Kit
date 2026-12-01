# Đặc tả Cấu hình JSON Remote Config & Đa Ngôn Ngữ cho `:kit-update`

`:kit-update` cho phép điều khiển chiến dịch **Cập nhật ứng dụng từ xa (Remote App Update Policy)** thông qua Firebase Remote Config (hoặc REST API riêng) bằng hàm `PandaUpdate.applyRemoteConfig(context, remoteConfigJson)`.

---

## 1. Bốn cơ chế Update cốt lõi & Sự khác biệt tuyệt đối giữa `FORCE` và `OPTION`

Ngay từ trường `"mode"`, bạn có thể điều khiển tức thì hành vi hộp thoại cập nhật:

1. **Tắt Update (`"mode": "OFF"` hoặc `"enabled": false`)**
   - Vô hiệu hoá hoàn toàn hộp thoại cập nhật trên toàn bộ thiết bị (`UpdateSkipReason.DISABLED`).
2. **Option Update — Cho phép đóng & dùng tiếp App (`"mode": "OPTION"` + `"app_launch_interval"`)**
   - **Người dùng ĐƯỢC PHÉP đóng hộp thoại bình thường** (bấm nút `"Để sau"` / `"Later"`, bấm nút Back hệ thống, hoặc chạm ra vùng tối bên ngoài) và **tiếp tục sử dụng toàn bộ tính năng của App không bị gián đoạn**.
   - Khi người dùng bấm nút `"Cập nhật ngay"`, hộp thoại đóng gọn gàng và chuyển sang Google Play Store / In-App Update.
   - Hỗ trợ cấu hình **chu kỳ số lần mở App (`app_launch_interval`)**:
     - `"app_launch_interval": 1` *(mặc định)* -> **Lần nào vào App cũng hiện** hộp thoại nhắc cập nhật.
     - `"app_launch_interval": 3` -> Lần đầu phát hiện bản mới (**Launch #1**) hiện ngay; bỏ qua **Launch #2** & **Launch #3** (`UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED`); đến **Launch #4** hiện lại (chu kỳ `1, 4, 7, 10...`).
3. **Force Update — Cổng chặn bắt buộc không thể lách qua (`"mode": "FORCE"`)**
   - **Người dùng KHÔNG THỂ đóng hộp thoại dưới mọi hình thức**:
     - Khoá cứng nút Back hệ thống.
     - Khoá cứng thao tác chạm ra bên ngoài hộp thoại.
     - Ẩn hoàn toàn nút phụ `"Để sau"` (`state.isCancelable = false`).
     - **Giữ khoá cứng ngay cả khi bấm sang Google Play Store**: khi bấm `"Cập nhật ngay"`, SDK mở trang Google Play Store nhưng **giữ nguyên hộp thoại Force Update không đóng** (đồng thời `PandaUpdate.resumePendingUpdateIfNeeded(this)` trong `onResume()` tự động dựng lại cổng chặn nếu Activity được tạo mới). Nếu người dùng chuyển sang Store rồi bấm quay lại mà chưa cập nhật APK mới, họ **vẫn bị chặn tại cổng Force Update và không thể lách vào sử dụng tính năng của App**.
4. **Hybrid Threshold (`"mode": "AUTO"`)**
   - Kết hợp tự động cả hai ngưỡng trên cùng 1 JSON: thiết bị quá cũ (`installedVersionCode < min_supported_version_code`) bị chặn cứng bởi **Force Update**; thiết bị cũ vừa (`min_supported_version_code <= installedVersionCode < latest_version_code`) nhận **Option Update** có thể đóng bình thường theo chu kỳ `app_launch_interval`.

| Tiêu chí hành vi | `OPTION` / `FLEXIBLE` (Cập nhật tuỳ chọn) | `FORCE` (Cập nhật bắt buộc) |
| :--- | :--- | :--- |
| Nút phụ `"Để sau"` / `"Later"` | Hiển thị đầy đủ (`isCancelable = true`) | **Ẩn hoàn toàn** (`isCancelable = false`) |
| Nút Back & Chạm ra ngoài | Đóng hộp thoại, vào dùng App bình thường | **Bị chặn hoàn toàn** |
| Khi bấm `"Cập nhật ngay"` mở Store | Đóng hộp thoại & mở Google Play | Mở Google Play nhưng **GIỮ HỘP THOẠI LUÔN MỞ** |
| Quay về từ Store khi chưa cập nhật | Tiếp tục dùng mọi tính năng của App | **Vẫn bị khoá ở cổng Force Update** (không thể lách) |
| Tần suất hiển thị khi mở App | Theo chu kỳ `app_launch_interval` (`1, 4, 7...`) | **Mọi lần mở App & `onResume()`** cho tới khi nâng cấp |

---

## 2. Đa ngôn ngữ tự động 100% theo Ngôn ngữ của App (`Localization`)

### 2.1. Hỗ trợ sẵn bộ từ điển đa ngôn ngữ nội bộ (15+ ngôn ngữ quốc tế)

`:kit-update` tích hợp sẵn bộ chuỗi dịch chuẩn xác cho cả chế độ `OPTION` lẫn `FORCE` (`badge`, `title`, `description`, `whats_new_header`, `update_button_text`, `later_button_text`) trên các ngôn ngữ phổ biến toàn cầu:

- `vi` (Tiếng Việt), `en` (English), `es` (Español), `pt` (Português), `fr` (Français), `de` (Deutsch), `ja` (日本語), `ko` (한국어), `zh-CN` (简体中文), `zh-TW` (繁體中文), `hi` (हिन्दी), `in`/`id` (Bahasa Indonesia), `th` (ไทย), `tr` (Türkçe), `ru` (Русский), `ar` (العربية — hỗ trợ RTL).

### 2.2. Nguyên tắc vàng trên Remote Config: KHÔNG gửi cứng chữ tiếng Anh đơn ngữ

> **Quan trọng:** Nếu bạn truyền cứng `"title": "Update Available"` bằng tiếng Anh ở cấp cao nhất của JSON Remote Config, chuỗi tiếng Anh đó sẽ ghi đè lên mọi ngôn ngữ khác khiến người dùng chọn Tiếng Việt, Tiếng Nhật, Tiếng Tây Ban Nha... đều nhìn thấy chữ tiếng Anh!

Để hộp thoại Update **luôn hiển thị 100% đúng ngôn ngữ đang chọn trong App**:

- **Cách 1 (Khuyên dùng nhất — Gọn nhẹ tuyệt đối):** Chỉ cấu hình thông số phiên bản và `"mode"` trên JSON Remote Config (**bỏ trống `title`, `description`, `update_button_text`, `later_button_text`**). SDK sẽ tự động lấy 100% văn bản theo ngôn ngữ hiện tại của App!
- **Cách 2 (Nội dung động đa ngôn ngữ từ xa — `"i18n"`):** Khi muốn tuỳ biến `whats_new` hoặc thông điệp chiến dịch riêng cho từng ngôn ngữ trên Firebase Remote Config, hãy khai báo trong object `"i18n": { "vi": {...}, "en": {...}, "es": {...}, "ja": {...} }`.
- **Cách 3 (Khoá bảo vệ từ phía App):** Bật `shouldIgnoreRemoteTextOverrides = true` trong `pandaUpdateConfig { ... }` nếu muốn ép SDK luôn dùng bản dịch chuẩn trong App/SDK và bỏ qua mọi trường text đơn ngữ vô tình cấu hình trên Remote Config.

### 2.3. Đồng bộ với Bộ chọn ngôn ngữ riêng trong App (`In-App Language Picker`)

Nhiều ứng dụng cho phép người dùng chọn ngôn ngữ riêng bên trong màn hình Language/Settings (khác với ngôn ngữ hệ thống của điện thoại). Chỉ cần truyền `localeProvider` (và tuỳ chọn `@StringRes` riêng của Host App) khi cấu hình `PandaUpdate`:

```kotlin
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.pandaUpdateConfig
import java.util.Locale

PandaUpdate.configure(
    context = this,
    config = pandaUpdateConfig {
        // 1. Đồng bộ tức thì với ngôn ngữ người dùng đang chọn trong App (vi, en, es, ja, ...)
        localeProvider = { context ->
            Locale.forLanguageTag(AppLanguagePrefs.getSelectedLanguageCode(context))
        }

        // 2. KHÔNG truyền cứng chuỗi tiếng Anh vào defaultContent!
        // Để trống để dùng bộ 15+ ngôn ngữ dựng sẵn của SDK, HOẶC truyền @StringRes của Host App:
        defaultContent = UpdateDialogContent(
            logoResId = R.mipmap.ic_launcher,
            // Tuỳ chọn: dùng @StringRes trong res/values-<lang>/strings.xml của Host App nếu muốn đổi câu chữ riêng
            // titleResId = R.string.app_update_optional_title,
            // forceTitleResId = R.string.app_update_force_title,
            // descriptionResId = R.string.app_update_optional_desc,
            // forceDescriptionResId = R.string.app_update_force_desc,
            // updateButtonResId = R.string.app_update_cta,
            // laterButtonResId = R.string.app_update_later,
        )
    },
)
```

---

## 3. Bảng mô tả các trường dữ liệu JSON (`UpdatePolicy`)

| Tên trường | Kiểu dữ liệu | Bắt buộc | Mặc định | Mô tả chi tiết |
| :--- | :---: | :---: | :---: | :--- |
| `mode` | `String` | Không | `"AUTO"` | Chế độ hoạt động:<br>- `"OFF"`: Tắt hoàn toàn hộp thoại cập nhật (`UpdateSkipReason.DISABLED`).<br>- `"OPTION"` *(hoặc `"FLEXIBLE"`)*: Cập nhật tuỳ chọn (cho phép đóng để dùng tiếp App, lặp theo chu kỳ `app_launch_interval`).<br>- `"FORCE"`: Bắt buộc cập nhật — khoá Back, khoá chạm ngoài, ẩn nút bỏ qua và **giữ hộp thoại luôn mở kể cả khi bấm sang Store**.<br>- `"AUTO"`: Tự động bật `FORCE` nếu `< min_supported_version_code`, ngược lại bật `OPTION` nếu `< latest_version_code`. |
| `enabled` | `Boolean` | Không | `true` | Công tắc tổng từ xa (`false` tương đương `"mode": "OFF"`, tắt hoàn toàn hộp thoại cập nhật). |
| `latest_version_code` | `Long` | Không | `0` | Mã `versionCode` mới nhất trên Google Play Store. Nếu `installedVersionCode < latest_version_code`, SDK kích hoạt cập nhật theo `mode`. |
| `min_supported_version_code` | `Long` | Không | `0` | Phiên bản tối thiểu còn được hỗ trợ. Nếu `installedVersionCode < min_supported_version_code` (khi `mode != "OFF"`), người dùng luôn bị chặn bởi cổng **Force Update**. |
| `latest_version_name` | `String` | Không | `""` | Tên phiên bản hiển thị (ví dụ `"2.5.0"` -> hiển thị nhãn `"v2.5.0"` trên hộp thoại). |
| `app_launch_interval` | `Int` | Không | `null` *(1 lần)* | **Chu kỳ số lần mở App** giữa các lần hiện Option Update *(bí danh: `"show_every_n_launches"`, `"launch_interval"`)*:<br>- `1` *(mặc định)*: Lần nào vào App (`PandaUpdate.checkAndShow`) cũng hiện.<br>- `3`: Lần đầu có bản mới hiện ngay (Launch `#1`), sau đó cứ 3 lần vào App hiện 1 lần (Launch `#4`, `#7`, `#10`...).<br>*(Chế độ `FORCE` luôn bỏ qua chu kỳ này).* |
| `i18n` | `Object` | Không | `{}` | Bản đồ nội dung đa ngôn ngữ theo mã ngôn ngữ BCP-47 (`"vi"`, `"en"`, `"es"`, `"ja"`, `"pt"`, `"zh-CN"`, ...). Mỗi ngôn ngữ hỗ trợ các trường tuỳ chọn: `title`, `description`, `whats_new`, `update_button_text`, `later_button_text`. SDK tự động tra cứu khớp chính xác (`zh-CN`) -> khớp mã ngôn ngữ gốc (`zh`) -> fallback về `strings.xml` theo `localeProvider`. |
| `max_dismiss_count` | `Int` | Không | `null` *(0 = không giới hạn)* | Giới hạn số lần người dùng bấm đóng hộp thoại Option Update:<br>- Mặc định `0`: **Không giới hạn** số lần đóng (tiếp tục nhắc theo chu kỳ `app_launch_interval`).<br>- Đặt `> 0` (ví dụ `3`): Đóng đủ `3` lần sẽ dừng hẳn cho phiên bản hiện tại (`UpdateSkipReason.MAX_DISMISS_COUNT_REACHED`). |
| `cooldown_hours` | `Long` | Không | `null` *(0h)* | Thời gian nghỉ tối thiểu (tính bằng **giờ**) giữa 2 lần hiện Option Update. Mặc định `0` để chu kỳ đếm lần mở App (`app_launch_interval`) hoạt động chính xác ngay lập tức. |
| `delivery_mode` | `String` | Không | `null` *(theo Config)* | Ghi đè luồng chuyển tiếp Store:<br>- `"CUSTOM_DIALOG_THEN_STORE"`: Mở hộp thoại thương hiệu của App trước, bấm Update mới sang Google Play.<br>- `"PLAY_IN_APP_THEN_CUSTOM_DIALOG"`: Ưu tiên gọi Google Play In-App Update API, tự động fallback về hộp thoại của App nếu thiết bị không hỗ trợ.<br>- `"PLAY_STORE_DIRECT"`: Mở thẳng trang Google Play Listing.<br>- `"CALLBACK_ONLY"`: Chỉ bắn callback cho Host App tự xử lý. |
| `title`, `description`, `whats_new`, `update_button_text`, `later_button_text` | `String` / `Array` | Không | `""` / `[]` | Ghi đè văn bản đơn ngữ mặc định ở cấp root. **Khuyến nghị để trống** cho các ứng dụng đa ngôn ngữ (dùng bản dịch tự động của SDK hoặc dùng `"i18n"`). |
| `store_url` | `String` | Không | `""` | URL cửa hàng tuỳ chỉnh (nếu muốn điều hướng tới link cụ thể thay vì `market://details?id=...`). |
| `package_name` | `String` | Không | `""` | Ghi đè `applicationId` đích trên Google Play Store. |

---

## 4. Các mẫu JSON chuẩn Production sẵn sàng Copy lên Firebase Remote Config

### 4.1. Mẫu khuyên dùng #1 — Option Update tự động dịch 100% theo ngôn ngữ App

Không truyền cứng chuỗi tiếng Anh đơn ngữ — toàn bộ tiêu đề, mô tả, huy hiệu và 2 nút bấm sẽ tự động hiển thị bằng **Tiếng Việt, English, Español, 日本語, 한국어...** tuỳ theo ngôn ngữ App của từng người dùng:

#### A. Lần nào mở App cũng hiện (`"app_launch_interval": 1`)

```json
{
  "mode": "OPTION",
  "latest_version_code": 125,
  "latest_version_name": "2.5.0",
  "app_launch_interval": 1
}
```

#### B. Cứ 3 lần mở App hiện 1 lần + Changelog `"whats_new"` đa ngôn ngữ qua `"i18n"`

Lần đầu phát hiện bản `125` (**Launch #1**) hiện ngay -> người dùng bấm `"Để sau"` hoặc Back để dùng tiếp App -> **Launch #2** & **#3** tự động bỏ qua -> **Launch #4** hiện lại kèm danh sách tính năng mới đúng ngôn ngữ của App:

```json
{
  "mode": "OPTION",
  "latest_version_code": 125,
  "latest_version_name": "2.5.0",
  "app_launch_interval": 3,
  "delivery_mode": "CUSTOM_DIALOG_THEN_STORE",
  "i18n": {
    "vi": {
      "whats_new": [
        "Tăng tốc độ khởi động và dọn bộ nhớ đệm nhanh hơn 40%",
        "Tối ưu pin trên Android 15 & Android 16"
      ]
    },
    "en": {
      "whats_new": [
        "40% faster startup and cache cleanup engine",
        "Battery optimization for Android 15 & Android 16"
      ]
    },
    "es": {
      "whats_new": [
        "Inicio y limpieza de caché un 40% más rápidos",
        "Optimización de batería en Android 15 y Android 16"
      ]
    },
    "ja": {
      "whats_new": [
        "起動とキャッシュ削除の速度が40%向上",
        "Android 15およびAndroid 16でのバッテリー最適化"
      ]
    }
  }
}
```

---

### 4.2. Mẫu khuyên dùng #2 — Force Update (`"mode": "FORCE"` — Bắt buộc cập nhật, không thể đóng)

Dùng khi có bản vá bảo mật nghiêm trọng hoặc ngắt API cũ. Hộp thoại tự động hiển thị theo ngôn ngữ App, **khoá cứng nút Back, khoá chạm ra ngoài, ẩn nút `"Để sau"` và giữ nguyên cổng khoá ngay cả khi người dùng bấm mở Store rồi quay về mà chưa cập nhật**:

```json
{
  "mode": "FORCE",
  "min_supported_version_code": 125,
  "latest_version_code": 125,
  "latest_version_name": "2.5.0"
}
```

---

### 4.3. Mẫu khuyên dùng #3 — Tắt Update khẩn cấp (`"mode": "OFF"`)

Khi cần tạm dừng chiến dịch cập nhật ngay lập tức trên toàn bộ thiết bị:

```json
{
  "mode": "OFF"
}
```

---

### 4.4. Mẫu khuyên dùng #4 — Hybrid (`"mode": "AUTO"` — Ngưỡng kép tự động Force + Option)

Cùng **1 cấu hình JSON duy nhất** tự động phân luồng theo phiên bản đang cài của từng máy và tự dịch theo ngôn ngữ App:

- Máy có `versionCode < 110`: Bị khoá cứng bởi **Force Update** (không thể đóng hay lách qua).
- Máy có `110 <= versionCode < 125`: Hiện **Option Update** (đóng được bình thường để dùng App) theo chu kỳ **cứ 3 lần vào App hiện 1 lần**.
- Máy có `versionCode >= 125`: Đã ở bản mới nhất (`UP_TO_DATE`), không hiện hộp thoại.

```json
{
  "enabled": true,
  "mode": "AUTO",
  "min_supported_version_code": 110,
  "latest_version_code": 125,
  "latest_version_name": "2.5.0",
  "app_launch_interval": 3
}
```

---

## 5. Cơ chế An toàn & Chống Crash (`Zero-Crash Guarantees`)

- **Tương thích ngược & xuôi (`ignoreUnknownKeys`):** Mọi trường mới phát sinh trong tương lai trên Firebase Remote Config đều được bỏ qua an toàn, không bao giờ gây lỗi trên các bản APK cũ.
- **Không bao giờ ném Exception ra Host App:** Nếu chuỗi JSON rỗng, lỗi cú pháp hoặc sai kiểu dữ liệu, `PandaUpdate.applyRemoteConfig(...)` luôn trả về `PandaKitResult.Failure(PandaKitError(code = INVALID_JSON, ...))` và giữ nguyên chính sách hợp lệ gần nhất.
- **Chuẩn hoá biên giá trị tự động (`coerceAtLeast`):** `app_launch_interval` luôn được kẹp an toàn `>= 1`; các thông số `min_supported_version_code`, `latest_version_code`, `cooldown_hours`, và `max_dismiss_count` âm đều được kẹp biên `>= 0`; các phần tử rỗng trong mảng `whats_new` và `"i18n"` tự động được lọc sạch.
- **Reset bộ đếm tự động khi phát hành bản mới:** Khi `latest_version_code` trên Remote Config tăng lên phiên bản mới hơn, SDK tự động đặt lại `appLaunchCount = 0` và `dismissCount = 0` để bản phát hành mới luôn được thông báo ngay ở lần mở App đầu tiên.
- **Bền vững qua khởi động lại App:** Chính sách `UpdatePolicy` (bao gồm cả bản đồ `"i18n"`) và bộ đếm lần mở App được lưu bất đồng bộ vào `SharedPreferences` riêng của SDK (`.apply()` không chặn Main Thread), sẵn sàng kiểm tra tức thì ở lần mở App kế tiếp ngay cả khi mất mạng.
