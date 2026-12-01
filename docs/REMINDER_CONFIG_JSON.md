# Đặc tả Cấu hình JSON Remote Config cho `:kit-reminder`

`:kit-reminder` nhận cấu hình từ Firebase Remote Config (hoặc API riêng) thông qua `PandaReminder.init(...)` hoặc `PandaReminder.applyRemoteConfig(...)` theo **định dạng duy nhất V2 Smart Rotation (`JSON Object {...}`)** — cơ chế xoay vòng nội dung thông minh theo khung giờ vàng (`target_hours`), khoảng cách tối thiểu giữa các lần nhắc (`repeat_interval_minutes`), và trần hiển thị tối đa mỗi ngày (`max_display_per_day`).

---

## 1. Cấu trúc JSON V2 — Xoay vòng thông minh (`JSON Object`)

Khi chuỗi JSON là một `JSON Object {...}`, SDK kích hoạt bộ điều phối **V2 Smart Rotation** giúp kiểm soát tần suất hiển thị mỗi ngày và tự động luân phiên kho nội dung.

### 1.1. Bảng mô tả các trường cấp cao nhất (Root Object)

| Tên trường | Kiểu dữ liệu | Bắt buộc | Mặc định | Mô tả chi tiết |
| :--- | :---: | :---: | :---: | :--- |
| `enabled` | `Boolean` | Có | `true` | Công tắc tổng (`false` hoặc `contents` rỗng sẽ huỷ toàn bộ lịch nhắc V2 ngay lập tức). |
| `max_display_per_day` | `Int` | Không | `5` | Số lần hiển thị **tối đa trong 1 ngày lịch** (`yyyy-MM-dd` theo múi giờ máy). Khi chạm ngưỡng, SDK phát `ReminderEvent.SkippedDailyCap` và dời sang ngày kế tiếp. |
| `repeat_interval_minutes` | `Int` | Không | `60` | Khoảng cách tối thiểu (tính bằng phút, `>= 1`) giữa 2 lần nhắc liên tiếp. |
| `target_hours` | `Array<Int>` | Không | `[]` | Danh sách các khung giờ ưu tiên trong ngày (`0` – `23`) được phép hiển thị nhắc nhở (để trống nếu cho phép mọi khung giờ theo `repeat_interval_minutes`). |
| `contents` | `Array<Object>` | Có | `[]` | Danh sách kho nội dung (Content Pool) được SDK tự động xoay vòng qua từng lần hiển thị. |

### 1.2. Bảng mô tả phần tử trong `contents`

| Tên trường | Kiểu dữ liệu | Bắt buộc | Mặc định | Mô tả chi tiết |
| :--- | :---: | :---: | :---: | :--- |
| `id` | `Int` | Không | `index + 1` | Mã định danh nội dung để đối chiếu Analytics. |
| `title` | `String` | Có | `""` | Tiêu đề nhắc nhở. |
| `content` | `String` | Có | `""` | Nội dung thông điệp. |
| `button_text` *(hoặc `buttonText` / `buttonContent`)* | `String` | Không | `"Open"` | Nhãn nút bấm CTA. |
| `image_url` *(hoặc `imageUrl` / `image`)* | `String` | Không | `""` | URL hình minh hoạ (tuỳ chọn). |
| `background_url` *(hoặc `backgroundUrl` / `background`)* | `String` | Không | `""` | URL ảnh nền màn hình khoá (tuỳ chọn). |
| `event` | `String` | Không | `""` | Mã sự kiện tracking khi hiển thị / mở / đóng. |
| `display_type` *(hoặc `displayType`)* | `String` | Không | `"FULL_SCREEN"` | `"FULL_SCREEN"` hoặc `"NOTIFICATION_ONLY"` riêng cho mẫu nội dung này. |

### 1.3. Mẫu JSON V2 sẵn sàng Copy lên Firebase Remote Config

```json
{
  "enabled": true,
  "max_display_per_day": 3,
  "repeat_interval_minutes": 120,
  "target_hours": [9, 13, 20],
  "contents": [
    {
      "id": 201,
      "title": "Giải phóng bộ nhớ đệm ngay!",
      "content": "Chỉ 1 chạm để thu hồi dung lượng tạm thời giúp máy chạy mượt hơn.",
      "button_text": "Dọn ngay",
      "image_url": "",
      "background_url": "",
      "event": "rem_v2_rot_storage_clean",
      "display_type": "FULL_SCREEN"
    },
    {
      "id": 202,
      "title": "Tối ưu ứng dụng chạy nền",
      "content": "Giúp thiết bị mát hơn và kéo dài thời lượng pin trong ngày.",
      "button_text": "Kiểm tra",
      "image_url": "",
      "background_url": "",
      "event": "rem_v2_rot_battery_saver",
      "display_type": "NOTIFICATION_ONLY"
    },
    {
      "id": 203,
      "title": "Sắp xếp thư viện ảnh gọn gàng",
      "content": "Tìm nhanh các bức ảnh mờ hoặc chụp trùng chỉ trong vài giây.",
      "button_text": "Xem ngay",
      "image_url": "",
      "background_url": "",
      "event": "rem_v2_rot_photo_cleaner",
      "display_type": "FULL_SCREEN"
    }
  ]
}
```

### 1.4. Mẫu JSON Kill-Switch khẩn cấp (V2)

Khi cần tạm dừng toàn bộ chiến dịch nhắc nhở từ xa mà không cần phát hành bản cập nhật App mới:

```json
{
  "enabled": false,
  "contents": []
}
```

---

## 2. Cơ chế An toàn & Chống Crash khi Parse JSON

- **Bỏ qua khoá lạ (`ignoreUnknownKeys = true`):** Bạn có thể bổ sung trường mới trên Remote Config cho các bản App tương lai mà không sợ làm crash các phiên bản App cũ đang chạy ngoài thị trường.
- **Không bao giờ ném ngoại lệ ra Host App:** Mọi gốc JSON không phải `JSON Object` (bao gồm cả mảng V1 `[...]` cũ), hoặc chuỗi Remote Config bị rỗng, cắt cụt, sai cú pháp JSON đều trả về an toàn `PandaKitResult.Failure(PandaKitError(code = INVALID_JSON, ...))` và giữ nguyên trạng thái ổn định của ứng dụng.
- **Giới hạn giá trị hợp lệ (`coerceIn`):** Các khung giờ trong `target_hours` (`0..23`), `repeat_interval_minutes` (`>= 1`) và `max_display_per_day` đều được chuẩn hoá tự động trong biên an toàn.
