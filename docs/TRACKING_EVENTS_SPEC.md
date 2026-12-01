# Đặc tả Sự kiện Tracking (BI / Firebase Analytics) — Panda Kit

Tài liệu này mô tả đầy đủ toàn bộ sự kiện (events) và tham số (params) được phát qua `PandaKitAnalytics` từ 5 module (`:kit-rate`, `:kit-reminder`, `:kit-update`, `:kit-permission`, `:kit-feedback`) và các sự kiện chuẩn của Host App (`:kit-core`).

---

## 1. Quy chuẩn & Ràng buộc Google Analytics 4 (GA4)

`PandaKitAnalytics` tự động chuẩn hoá dữ liệu trước khi gửi tới mọi tracker và trước khi chuyển đổi qua `params.toAndroidBundle()`:

| Ràng buộc | Giá trị giới hạn | Cơ chế xử lý của `PandaKitAnalytics` |
| :--- | :--- | :--- |
| Độ dài tên Event | `<= 40` ký tự | Chuẩn hoá `[a-z0-9_]`, bắt đầu bằng chữ cái (thêm `e_` nếu cần) và cắt tối đa 40 ký tự. |
| Tiền tố cấm của GA4 | `firebase_`, `google_`, `ga_` | Tự động thêm tiền tố `app_` nếu tên event bắt đầu bằng các chuỗi cấm. |
| Độ dài tên Param Key | `<= 40` ký tự | Chuẩn hoá `[a-z0-9_]`, bắt đầu bằng chữ cái (thêm `p_` nếu cần) và cắt tối đa 40 ký tự. |
| Độ dài giá trị `String` | `<= 100` ký tự | `toAndroidBundle()` cắt tự động về tối đa 100 ký tự. |
| Số lượng Param / Event | `<= 25` params | Giới hạn tối đa 25 cặp key-value cho mỗi Bundle. |
| Ánh xạ kiểu dữ liệu trong `Bundle` | `String`, `Long`, `Double` | `Int`/`Long` -> `Long`; `Float`/`Double` -> `Double`; `Boolean` -> `"true"` / `"false"` (`String`); kiểu khác -> `toString()`. |
| Bộ nhớ đệm Breadcrumb | Tối đa `50` event | `PandaKitAnalytics.getRecentEvents()` lưu ring buffer 50 event gần nhất (bật mặc định qua `isBreadcrumbHistoryEnabled = true`). |

---

## 2. Debug Live trên thiết bị thật / Emulator (`PandaTracking`)

Khi bật `PandaKit.setup { isDebugLogging = true }` (hoặc `PandaKitLog.isEnabled = true`), mọi sự kiện đi qua `PandaKitAnalytics` sẽ được in ra Logcat dưới tag `PandaTracking`.

```bash
adb logcat -s PandaTracking
```

Ví dụ output trên Logcat:

```text
D/PandaTracking: screen_view {screen_name=panda_playground_home, screen_class=MainActivity}
D/PandaTracking: ui_click {element_name=apply_force_update, screen_name=panda_playground_home}
D/PandaTracking: panda_update_dialog_shown {priority_mode=force, latest_version_code=205, installed_version_code=100, ui_mode=default_xml}
```

---

## 3. Core Host Events (`:kit-core`)

Các sự kiện chuẩn hoá dành cho Host App thông qua `PandaKitAnalytics.trackScreen(...)`, `PandaKitAnalytics.trackClick(...)`, và `PandaKitAnalytics.trackError(...)`:

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type`) |
| :--- | :---: | :--- | :--- |
| `screen_view` | 11 | Gọi `PandaKitAnalytics.trackScreen(screenName, screenClass, extraParams)` | `screen_name` (`String`), `screen_class` (`String`, tuỳ chọn), + `extraParams` |
| `ui_click` | 8 | Gọi `PandaKitAnalytics.trackClick(elementName, screenName, extraParams)` | `element_name` (`String`), `screen_name` (`String`, tuỳ chọn), + `extraParams` |
| `sdk_error` | 9 | Gọi `PandaKitAnalytics.trackError(source, errorCode, message)` | `source` (`String`, tuỳ chọn), `error_code` (`String`, tuỳ chọn), `message` (`String`, tuỳ chọn) |

---

## 4. `:kit-rate` Events (Tiền tố mặc định: `panda_rate`)

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type` & giá trị) |
| :--- | :---: | :--- | :--- |
| `panda_rate_dialog_shown` | 23 | Hộp thoại Rate hiển thị thành công | `initial_stars` (`Int`), `ui_mode` (`String`: `"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`) |
| `panda_rate_star_click` | 21 | Người dùng chọn mức sao mới (`1..5`) | `selected_stars` (`Int`), `previous_stars` (`Int`) |
| `panda_rate_submit_click` | 23 | Người dùng bấm nút gửi đánh giá | `selected_stars` (`Int`), `routed_to_store` (`Boolean`), `store_mode` (`String`), `ui_mode` (`String`) |
| `panda_rate_cancel_click` | 23 | Người dùng đóng/huỷ hộp thoại Rate | `selected_stars` (`Int`), `dismiss_source` (`String`: `"cancel_button"` \| `"back_press"` \| `"touch_outside"`), `dismiss_count` (`Int`), `ui_mode` (`String`) |
| `panda_rate_skipped` | 18 | Bỏ qua khi gọi `showIfEligible(...)` | `reason` (`String`: `"already_rated"` \| `"disabled"` \| `"max_dismiss_count_reached"` \| `"cooldown_active"` \| `"activity_not_ready"` \| `"dialog_already_showing"`) |
| `panda_rate_store_result` | 23 | Luồng In-App Review / Play Store hoàn tất | `flow_type` (`String`: `"in_app_review"` \| `"play_store_listing"`), `is_success` (`Boolean`) |

---

## 5. `:kit-reminder` Events (Tiền tố mặc định: `panda_reminder`)

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type` & giá trị) |
| :--- | :---: | :--- | :--- |
| `panda_reminder_scheduled` | 24 | Đặt lịch thành công trên `AlarmManager` | `schedule_id` (`Int`), `trigger_at_ms` (`Long`), `source` (`String`: `"local"` \| `"remote_v2"`) |
| `panda_reminder_displayed` | 24 | Hiển thị thông báo nhắc nhở thành công | `schedule_id` (`Int`), `event` (`String`), `display_type` (`String`: `"full_screen"` \| `"notification_only"`), `full_screen_launched` (`Boolean`) |
| `panda_reminder_fullscreen_shown` | 31 | Màn hình khoá `FullscreenReminderActivity` hiển thị | `schedule_id` (`Int`), `event` (`String`), `ui_mode` (`String`: `"default_xml"` \| `"custom_xml"` \| `"custom_renderer"`) |
| `panda_reminder_cta_click` | 24 | Người dùng bấm nút hành động chính (CTA) | `schedule_id` (`Int`), `event` (`String`), `content_lock_type` (`String`), `ui_mode` (`String`) |
| `panda_reminder_dismiss_click` | 28 | Người dùng đóng hoặc bấm Back trên màn hình khoá | `schedule_id` (`Int`), `event` (`String`), `dismiss_source` (`String`: `"close_button"` \| `"back_press"`) |
| `panda_reminder_skipped_cap` | 26 | Chạm trần số lần hiển thị trong ngày (V2) | `displayed_today` (`Int`), `max_per_day` (`Int`) |

---

## 6. `:kit-update` Events (Tiền tố mặc định: `panda_update`)

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type` & giá trị) |
| :--- | :---: | :--- | :--- |
| `panda_update_remote_config_applied` | 34 | Nạp JSON Remote Config thành công | `is_enabled` (`Boolean`), `min_version_code` (`Long`), `latest_version_code` (`Long`), `mode` (`String`: `"off"` \| `"auto"` \| `"option"` \| `"flexible"` \| `"force"`), `app_launch_interval` (`Int`) |
| `panda_update_dialog_shown` | 25 | Hộp thoại Update hiển thị thành công | `priority_mode` (`String`: `"flexible"` \| `"force"`), `latest_version_code` (`Long`), `installed_version_code` (`Long`), `ui_mode` (`String`: `"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`) |
| `panda_update_cta_click` | 22 | Người dùng bấm nút Cập nhật | `priority_mode` (`String`: `"flexible"` \| `"force"`), `delivery_mode` (`String`), `routed_to_store` (`Boolean`), `ui_mode` (`String`) |
| `panda_update_cancel_click` | 25 | Người dùng bỏ qua hộp thoại Update | `dismiss_source` (`String`: `"later_button"` \| `"back_press"` \| `"touch_outside"`), `dismiss_count` (`Int`), `latest_version_code` (`Long`), `ui_mode` (`String`) |
| `panda_update_skipped` | 20 | Bỏ qua khi gọi `checkAndShow(...)` | `reason` (`String`: `"disabled"` \| `"up_to_date"` \| `"version_skipped"` \| `"launch_interval_not_reached"` \| `"max_dismiss_count_reached"` \| `"cooldown_active"` \| `"activity_not_ready"` \| `"dialog_already_showing"`) |
| `panda_update_flexible_downloaded` | 32 | Gói cập nhật nền Flexible tải hoàn tất | `latest_version_code` (`Long`) |
| `panda_update_store_result` | 25 | Luồng Play In-App Update / mở Store hoàn tất | `flow_type` (`String`: `"play_in_app_immediate"` \| `"play_in_app_flexible"` \| `"play_store_listing"`), `is_success` (`Boolean`) |

---

## 7. `:kit-permission` Events (Tiền tố mặc định: `panda_permission`)

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type` & giá trị) |
| :--- | :---: | :--- | :--- |
| `panda_permission_disclosure_shown` | 33 | Hộp thoại Prominent Disclosure / Settings Rationale hiển thị | `permission_id` (`String`), `step` (`String`: `"prominent_disclosure"` \| `"settings_rationale"`) |
| `panda_permission_disclosure_accepted` | 36 | Người dùng đồng ý tiếp tục từ hộp thoại Disclosure | `permission_id` (`String`), `step` (`String`: `"prominent_disclosure"` \| `"settings_rationale"`) |
| `panda_permission_disclosure_cancelled` | 37 | Người dùng huỷ hộp thoại Disclosure | `permission_id` (`String`), `step` (`String`), `source` (`String`: `"cancel_button"` \| `"back_press"` \| `"touch_outside"`) |
| `panda_permission_settings_opened` | 32 | Điều hướng người dùng sang màn hình Settings | `permission_id` (`String`) |
| `panda_permission_auto_returned` | 30 | Tự động quay lại App khi bật quyền trong Settings | `permission_id` (`String`), `elapsed_ms` (`Long`) |
| `panda_permission_result_resolved` | 32 | Kết quả cuối cùng của yêu cầu xin quyền | `permission_id` (`String`), `status` (`String`: `"granted"` \| `"partial_granted"` \| `"denied"` \| `"permanently_denied"`), `auto_returned` (`Boolean`) |

---

## 8. `:kit-feedback` Events (Tiền tố mặc định: `panda_feedback`)

| Event Name | Độ dài | Điều kiện bắn | Params (`key`: `type` & giá trị) |
| :--- | :---: | :--- | :--- |
| `panda_feedback_shown` | 20 | Hộp thoại Feedback / Bug Report hiển thị | `reason_count` (`Int`), `ui_mode` (`String`: `"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`), `rating_stars` (`Int`, tuỳ chọn) |
| `panda_feedback_reason_toggled` | 29 | Người dùng chọn / bỏ chọn chip lý do | `reason_id` (`String`), `is_selected` (`Boolean`) |
| `panda_feedback_submitted` | 24 | Người dùng bấm nút gửi góp ý | `reason_count` (`Int`), `has_message` (`Boolean`), `include_device_info` (`Boolean`), `ui_mode` (`String`: `"default_xml"` \| `"custom_xml"` \| `"compose_renderer"` \| `"programmatic"`), `rating_stars` (`Int`, tuỳ chọn) |
| `panda_feedback_dispatched` | 25 | Gửi tới Webhook / Transport hoàn tất | `submission_id` (`String`), `destination_count` (`Int`), `is_success` (`Boolean`) |
| `panda_feedback_cancelled` | 24 | Người dùng đóng hộp thoại Feedback | `dismiss_source` (`String`: `"cancel_button"` \| `"back_press"` \| `"touch_outside"`), `rating_stars` (`Int`, tuỳ chọn) |
