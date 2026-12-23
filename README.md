# Panda Kit — Modular Android SDK Toolkit

**Panda Kit** là bộ thư viện Android nội bộ chuẩn hoá (Modular SDK) dành cho hệ sinh thái ứng dụng **Panda**, được thiết kế theo triết lý **Zero-Crash • Zero-ANR • Zero-Leak • Zero-Bloat** và tương thích hoàn toàn với **R8 Full Mode (`isMinifyEnabled = true`)**, **Explicit API Mode**, cả **XML Views** lẫn **Jetpack Compose**, cùng **Android 7.0 – Android 16 (`minSdk 24` – `targetSdk 36`)**.

---

## 1. Cấu trúc Kiến trúc (17 Module Thư viện + `:sample`)

Core `:kit-rate`, `:kit-feedback`, `:kit-reminder`, `:kit-update`, và `:kit-permission` được giữ **100% thuần Android Views (Zero Compose Bloat)** để các dự án thuần XML không bị kéo theo runtime Compose. Các dự án dùng Jetpack Compose chỉ cần gắn thêm module cầu nối `:kit-rate-compose`, `:kit-feedback-compose`, `:kit-reminder-compose`, `:kit-update-compose`, hoặc `:kit-permission-compose`.

| Module | Artifact Maven | Vai trò |
| :--- | :--- | :--- |
| `:kit-core` | `com.panda.kit:kit-core` | Tầng nền tảng dùng chung: `PandaKitResult<T>`, `PandaKitError`, `safePandaCatching`, `PandaKitLog` / `PandaKitLogger`, và bộ định tuyến sự kiện tập trung `PandaKitAnalytics` (`toAndroidBundle()`). Không phụ thuộc thư viện ngoài. |
| `:kit-rate` | `com.panda.kit:kit-rate` | SDK hộp thoại **Rate App 1–5 sao** (thuần XML mặc định, siêu nhẹ) với giao diện **5 trạng thái biểu cảm động chuẩn `Rate.png`** (mặt khóc / buồn / ngầu / vui / mắt trái tim + mũi tên cong `"The best we can get :)"` + nút pill chuyển sắc `"Rate us"` / `"Rate on Google Play"` + nút `✕` nổi phía dưới). Gọn nhẹ tuyệt đối (**không dùng mode / không dùng Remote Config** — chỉ gọi `showDialog` & `showIfEligible`), điều hướng thông minh sang **Google Play In-App Review / Play Store** và **Đa ngôn ngữ tự động 100% theo ngôn ngữ App** (dựng sẵn 17 gói `strings.xml` + `localeProvider` + `@StringRes`). |
| `:kit-rate-compose` | `com.panda.kit:kit-rate-compose` | Tiện ích mở rộng **Jetpack Compose** cho `:kit-rate`: cung cấp `PandaRateCompose.useDefaultComposeDialog()` (render chuẩn giao diện 5 biểu cảm `Rate.png` bằng Compose), `setDialogContent { state, actions -> ... }` và `clearDialogContent()`. |
| `:kit-rate-testing` | `com.panda.kit:kit-rate-testing` | Cung cấp `FakePandaRate` (triển khai `PandaRateController`) với `simulateUserStarChange`, `simulateUserSubmit`, `simulateUserCancel` khớp đúng thứ tự callback thực tế để chạy JVM Unit Test tức thì. |
| `:kit-feedback` | `com.panda.kit:kit-feedback` | SDK **Low-Rating Shield & Bug Report** (thuần XML mặc định, zero-bloat): tự động gắn vào `PandaRate` khi `bindToPandaRate = true` để hứng góp ý `1–3★` nội bộ trước khi lên Play Store, thu thập lý do (chip), lời nhắn, thông số thiết bị thực tế (`FeedbackDeviceMetadata`), và đẩy bất đồng bộ tới **Telegram, Slack, Discord, Firestore, REST Webhook** hoặc `FeedbackTransport` tuỳ biến. |
| `:kit-feedback-compose` | `com.panda.kit:kit-feedback-compose` | Tiện ích mở rộng **Jetpack Compose** cho `:kit-feedback`: cung cấp `PandaFeedbackCompose.useDefaultComposeSheet()`, `setDialogContent { state, actions -> ... }` và `clearDialogContent()`. |
| `:kit-feedback-testing` | `com.panda.kit:kit-feedback-testing` | Cung cấp `FakePandaFeedback` (triển khai `PandaFeedbackController`) với `simulateUserToggleReason`, `simulateUserMessage`, `simulateUserSubmit`, `simulateUserCancel` để kiểm thử JVM Unit Test luồng `PandaRate` -> `PandaFeedback` tức thì. |
| `:kit-reminder` | `com.panda.kit:kit-reminder` | SDK lập lịch **Lockscreen Fullscreen Reminder** & **Heads-Up Notification** thế hệ mới (thay thế `LockScreenSDK` / `reminderlockscreen`). Hỗ trợ Remote Config **V2 Smart Rotation (JSON Object)**, tự khôi phục sau Reboot/Update, `PandaReminderStyle`, ghi đè XML (`customFullscreenLayoutResId` + `PandaReminderXmlBinder`), `PandaReminderCallbacks` và `PandaReminderIntentFactory`. |
| `:kit-reminder-compose` | `com.panda.kit:kit-reminder-compose` | Tiện ích mở rộng **Jetpack Compose** cho `:kit-reminder`: cung cấp `PandaReminderCompose.setFullscreenContent { model, actions -> ... }`, `useDefaultComposeFullscreen()` và `clearFullscreenContent()`. |
| `:kit-reminder-testing` | `com.panda.kit:kit-reminder-testing` | Cung cấp `FakePandaReminder` (triển khai `PandaReminderController`) giúp viết JVM Unit Test cho lịch nhắc, quyền hệ thống, renderer và callbacks mà không cần `AlarmManager` thật. |
| `:kit-update` | `com.panda.kit:kit-update` | SDK quản lý **App Update** hỗ trợ **Force Update (`FORCE` — khoá cứng tuyệt đối)**, **Option Update (`OPTION` — cho phép đóng & lặp theo chu kỳ N lần vào App)**, **Tắt Update (`OFF`)**, **Tự động (`AUTO`, giống `OPTION`)**, và **Đa ngôn ngữ tự động 100% theo ngôn ngữ App** (dựng sẵn 15+ ngôn ngữ quốc tế + `localeProvider` + `@StringRes` + Remote Config `"i18n"`). |
| `:kit-update-compose` | `com.panda.kit:kit-update-compose` | Tiện ích mở rộng **Jetpack Compose** cho `:kit-update`: cung cấp `PandaUpdateCompose.setDialogContent { state, actions -> ... }`, `useDefaultComposeDialog()` và `clearDialogContent()`. |
| `:kit-update-testing` | `com.panda.kit:kit-update-testing` | Cung cấp `FakePandaUpdate` (triển khai `PandaUpdateController`) với `simulateUserUpdateClick`, `simulateUserCancel`, `simulateFlexibleUpdateDownloaded` để kiểm thử JVM Unit Test cho mọi kịch bản Force / Option Update, `"i18n"`, chu kỳ N lần mở App & Cooldown. |
| `:kit-permission` | `com.panda.kit:kit-permission` | SDK xin quyền Android thống nhất cho cả **Runtime Permissions** (`Notifications`, `Camera`, `MediaVisual` hỗ trợ Android 14 `PARTIAL_GRANTED`, ...) lẫn **Special Settings Access** (`AllFilesAccess`, `UsageStats`, `SystemOverlay`, `ExactAlarm`, `FullScreenIntent`, ...). Tích hợp **Prominent Disclosure** (XML/Compose), **Auto-Return từ Settings**, xử lý `PERMANENTLY_DENIED`, và **Đa ngôn ngữ tự động** theo ngôn ngữ App. |
| `:kit-permission-compose` | `com.panda.kit:kit-permission-compose` | Tiện ích mở rộng **Jetpack Compose** cho `:kit-permission`: cung cấp `PandaPermissionCompose.useDefaultComposeDialog()`, `setDialogContent { state, actions -> ... }`, `clearDialogContent()`, và hook `rememberPandaPermissionState(...)`. |
| `:kit-permission-testing` | `com.panda.kit:kit-permission-testing` | Cung cấp `FakePandaPermission` (triển khai `PandaPermissionController`) với `setStatus`, `setNextRequestOutcome`, `simulateUserConfirm`, `simulateUserCancel` để kiểm thử JVM Unit Test mọi luồng quyền & Auto-Return. |
| `:panda-kit-bom` | `com.panda.kit:panda-kit-bom` | **Bill of Materials (BOM)** đồng bộ phiên bản cho toàn bộ các module trong Panda Kit. |
| `:sample` | *(Demo App)* | Ứng dụng Playground kiểm thử trực quan: chuyển đổi ngôn ngữ App tức thì (`Tiếng Việt` / `English` / `Español` / `日本語`) đồng bộ cho cả `:kit-update` lẫn `:kit-rate`, giao diện Rate 5 biểu cảm `Rate.png` (XML & Compose), Force Update vs Option Update (chu kỳ 3 lần mở App + `"i18n"`), Custom XML / Compose Override, 5s Lockscreen / Heads-Up, Live `PandaKitAnalytics` Log và bản build R8 `minified`. |

---

## 2. Cách tích hợp Panda Kit vào dự án Android

### Cách A: Sử dụng BOM qua MavenLocal hoặc GitHub Packages (Khuyên dùng cho Production)

**Bước 1:** Khai báo repository trong `settings.gradle.kts` của Host App:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        mavenLocal() // Dùng khi phát triển & publish thử ở máy local

        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/vinhvox/Panda-Kit")
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                    .orNull
                password = providers.gradleProperty("gpr.token")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orNull
            }
        }
    }
}
```

**Bước 2:** Khai báo dependency trong `app/build.gradle.kts` theo đúng kiến trúc của từng dự án:

```kotlin
dependencies {
    // Quản lý phiên bản tập trung bằng BOM
    implementation(platform("com.panda.kit:panda-kit-bom:0.2.0"))

    // 1. Core SDK (bắt buộc cho cả dự án XML lẫn Compose)
    implementation("com.panda.kit:kit-rate")
    implementation("com.panda.kit:kit-feedback")
    implementation("com.panda.kit:kit-reminder")
    implementation("com.panda.kit:kit-update")
    implementation("com.panda.kit:kit-permission")

    // 2. Tuỳ chọn: Chỉ thêm nếu App muốn render giao diện Rate / Feedback / Lockscreen / Update / Permission bằng Jetpack Compose
    implementation("com.panda.kit:kit-rate-compose")
    implementation("com.panda.kit:kit-feedback-compose")
    implementation("com.panda.kit:kit-reminder-compose")
    implementation("com.panda.kit:kit-update-compose")
    implementation("com.panda.kit:kit-permission-compose")

    // 3. Hỗ trợ viết JVM Unit Test với FakePandaRate, FakePandaFeedback, FakePandaReminder, FakePandaUpdate & FakePandaPermission
    testImplementation("com.panda.kit:kit-rate-testing")
    testImplementation("com.panda.kit:kit-feedback-testing")
    testImplementation("com.panda.kit:kit-reminder-testing")
    testImplementation("com.panda.kit:kit-update-testing")
    testImplementation("com.panda.kit:kit-permission-testing")
}
```

> **Mẹo phát hành nội bộ:**
> - Publish nhanh ra máy local (`~/.m2`): `./gradlew publishToMavenLocal`
> - Chạy toàn bộ Unit Test và publish lên GitHub Packages: `./gradlew publishRelease`

### Phát hành (Publish) Panda Kit lên GitHub Packages

1. **Tạo GitHub Classic Token (`PAT`):** vào *GitHub → Settings → Developer settings → Personal access tokens → Tokens (classic)* và cấp quyền `write:packages` + `read:packages` (thêm `repo` nếu repository ở chế độ Private).
2. **Cấu hình thông tin xác thực (chọn 1 trong 3 cách):**
   - **Cách 1 — `local.properties` ở thư mục gốc dự án** (đã `.gitignore`, tiện nhất cho từng project):
     ```properties
     gpr.user=vinhvox
     gpr.token=ghp_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
     ```
   - **Cách 2 — `~/.gradle/gradle.properties`** (dùng chung cho mọi project trên máy):
     ```properties
     gpr.user=vinhvox
     gpr.token=ghp_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
     ```
   - **Cách 3 — Biến môi trường hoặc GitHub CLI trong terminal:**
     ```bash
     GH_TOKEN=$(gh auth token) ./gradlew publishRelease
     ```
3. **Các lệnh Gradle Publish:**
   - `./gradlew publishRelease` — Chạy toàn bộ Unit Test trên 16 module rồi publish 16 AAR (`+ sources.jar`) và `panda-kit-bom` lên GitHub Packages.
   - `./gradlew publishToGitHubPackages` (hoặc `./gradlew publish`) — Publish thẳng lên GitHub Packages (bỏ qua bước chạy lại test).
   - `./gradlew publishRelease -PPANDAKIT_VERSION=0.2.0` — Ghi đè version trực tiếp từ CLI.
   - `./gradlew publishToMavenLocal` — Publish ra `~/.m2` để test nhanh ở máy local.
4. **Tự động trên GitHub Actions:** Tạo GitHub Release (tag `vX.Y.Z`) hoặc bấm **Run workflow** trong tab *Actions → Publish Panda Kit to GitHub Packages* (dùng sẵn `GITHUB_TOKEN`, không cần tạo PAT).

### Cách B: Sử dụng Gradle Composite Build (`includeBuild`)

Khi phát triển song song ở máy local, thêm vào `settings.gradle.kts` của Host App:

```kotlin
includeBuild("../Panda Kit")
```

---

## ⚡ Quick Start trong 30 giây (Cấu hình tối giản ~10 dòng code)

Không cần lặp lại cấu hình ở từng module — chỉ cần **1 khối `PandaKit.setup`** trong `Application.onCreate()` để chia sẻ màu thương hiệu, ngôn ngữ, tracking và hook tạm dừng AppOpen Ad cho cả `:kit-rate`, `:kit-reminder`, `:kit-update` và `:kit-permission`:

```kotlin
// 1. Trong MyApplication.onCreate()
PandaKit.setup {
    isDebugLogging = BuildConfig.DEBUG
    brandColor = Color.parseColor("#10B981")
    languageTag { AppLanguagePrefs.currentTag() }
    onBeforeExternalFlow = { AdManager.pauseNextAppOpenAd() }
    onAnalyticsBundle { event, bundle -> firebaseAnalytics.logEvent(event, bundle) }
}

// Đồng bộ Remote Config (tự bỏ qua an toàn nếu chuỗi JSON rỗng hoặc null)
PandaUpdate.syncRemoteConfig(this) { remoteConfig.getString("panda_update_config") }
PandaReminder.syncRemoteConfig(this, targetActivity = HomeActivity::class.java) {
    remoteConfig.getString("panda_reminder_config")
}

// Bật lá chắn Feedback 1–3★ tự động & gửi thẳng về nhóm Telegram (chỉ 1 dòng)
PandaFeedback.configure(this) {
    telegram(botToken = BuildConfig.TG_BOT_TOKEN, chatId = BuildConfig.TG_CHAT_ID)
}
```

```kotlin
// 2. Trong HomeActivity.onCreate()
PandaUpdate.bindTo(this)
PandaReminder.observeLaunchPayload(this) { payload ->
    analytics.logEvent("open_from_reminder", bundleOf("id" to payload.scheduleId, "event" to payload.event))
}
```

> **Tuỳ biến nhanh từng kit khi cần:** Gọi `PandaRate.configure(this) { brandColor(...); minStarsForStoreReview = 4 }`, `PandaUpdate.configure(this) { brandColor(...); appLaunchInterval = 3 }`, `PandaReminder.configure(this) { brandColor(...); targetActivityClass = HomeActivity::class.java }`, hoặc `PandaPermission.configure(this) { defaultDisclosurePolicy = DisclosurePolicy.AUTO; isAutoReturnFromSettingsEnabled = true }` để ghi đè riêng mà vẫn kế thừa cấu hình chung từ `PandaKit.setup`.

---

## 3. Hỗ trợ cả XML & Jetpack Compose + Ghi đè giao diện (UI Override 3 Cấp độ)

Mỗi sản phẩm Panda (Cleaner, PDF, Antivirus, Scanner, Gallery...) có bộ nhận diện thương hiệu khác nhau. Panda Kit giữ nguyên **100% máy trạng thái, chống double-click, chặn nút Back ở Force Update, xử lý quyền, lưu trữ & điều hướng Play Store**, đồng thời cho phép mỗi App tuỳ biến giao diện theo **3 cấp độ linh hoạt**:

### Cấp độ 1: Giữ Layout chuẩn của SDK, đổi màu sắc & icon qua `Style` (Nhanh nhất)

Không cần viết lại layout XML hay Compose — chỉ cần truyền mã màu/icon thương hiệu vào `PandaRateStyle`, `PandaReminderStyle`, hoặc `PandaUpdateStyle`:

```kotlin
import android.graphics.Color
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.PandaRateStyle
import com.panda.kit.rate.pandaRateConfig
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.PandaReminderStyle
import com.panda.kit.reminder.pandaReminderConfig
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.PandaUpdateStyle
import com.panda.kit.update.pandaUpdateConfig

// 1. Đổi màu hộp thoại Rate App theo màu chủ đạo của từng App
PandaRate.configure(
    context = this,
    config = pandaRateConfig {
        style = PandaRateStyle(
            dialogSurfaceColor = Color.parseColor("#111827"),
            dialogBorderColor = Color.parseColor("#3310B981"),
            titleTextColor = Color.WHITE,
            descriptionTextColor = Color.parseColor("#9CA3AF"),
            primaryButtonColor = Color.parseColor("#10B981"),
            primaryButtonTextColor = Color.parseColor("#042F2E"),
            filledStarDrawableResId = R.drawable.ic_brand_star_filled,
            outlineStarDrawableResId = R.drawable.ic_brand_star_outline,
        )
    },
)

// 2. Đổi màu thẻ nhắc nhở Lockscreen Fullscreen
PandaReminder.configure(
    context = this,
    config = pandaReminderConfig {
        targetActivityClass = HomeActivity::class.java
        style = PandaReminderStyle(
            cardBackgroundColor = Color.parseColor("#1E293B"),
            titleTextColor = Color.WHITE,
            contentTextColor = Color.parseColor("#CBD5E1"),
            ctaBackgroundColor = Color.parseColor("#3B82F6"),
            ctaTextColor = Color.WHITE,
        )
    },
)

// 3. Đổi màu hộp thoại App Update (Force / Flexible)
PandaUpdate.configure(
    context = this,
    config = pandaUpdateConfig {
        style = PandaUpdateStyle(
            dialogSurfaceColor = Color.parseColor("#0F172A"),
            dialogBorderColor = Color.parseColor("#663B82F6"),
            badgeBackgroundColor = Color.parseColor("#263B82F6"),
            badgeTextColor = Color.parseColor("#60A5FA"),
            titleTextColor = Color.WHITE,
            descriptionTextColor = Color.parseColor("#94A3B8"),
            primaryButtonColor = Color.parseColor("#3B82F6"),
            primaryButtonTextColor = Color.WHITE,
        )
    },
)
```

---

### Cấp độ 2: Ghi đè bằng file `XML Layout` riêng + `XmlBinder` (Dành cho App thuần XML)

Khi Designer thiết kế bố cục XML hoàn toàn mới, bạn truyền `customDialogLayoutResId` / `customFullscreenLayoutResId` kèm `XmlBinder` để nhận dữ liệu (`RateUiState` / `ReminderUiModel` / `UpdateUiState`) và gắn sự kiện bấm (`RateUiActions` / `ReminderUiActions` / `UpdateUiActions`).

#### A. Custom XML cho `:kit-rate`

```kotlin
import android.widget.ImageView
import android.widget.TextView
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.PandaRateXmlBinder
import com.panda.kit.rate.RateDialogContent

val customRateXmlBinder = PandaRateXmlBinder { rootView, state, actions ->
    rootView.findViewById<TextView>(R.id.tv_custom_title)?.text = state.title
    rootView.findViewById<TextView>(R.id.tv_custom_desc)?.text = state.description
    rootView.findViewById<TextView>(R.id.tv_star_status)?.text = state.starStatusLabel

    val starIds = listOf(R.id.star_1, R.id.star_2, R.id.star_3, R.id.star_4, R.id.star_5)
    starIds.forEachIndexed { index, viewId ->
        val starNumber = index + 1
        rootView.findViewById<ImageView>(viewId)?.apply {
            isSelected = starNumber <= state.selectedStars
            setOnClickListener { actions.onSelectStars(starNumber) }
        }
    }

    rootView.findViewById<TextView>(R.id.btn_submit)?.apply {
        text = state.rateButtonText
        isEnabled = state.isSubmitEnabled
        alpha = if (state.isSubmitEnabled) 1f else 0.45f
        setOnClickListener { actions.onSubmitClick() }
    }
    rootView.findViewById<TextView>(R.id.btn_cancel)?.apply {
        text = state.cancelButtonText
        setOnClickListener { actions.onCancelClick() }
    }
}

PandaRate.showDialog(
    activity = this,
    contentOverride = RateDialogContent(
        initialSelectedStars = RateDialogContent.UNSELECTED_STARS,
        title = "Bạn đánh giá tính năng dọn rác thế nào?",
        description = "Chạm chọn 1-5 sao để gửi phản hồi cho đội ngũ phát triển.",
        rateButtonText = "Gửi đánh giá",
        cancelButtonText = "Để sau",
        customLayoutResId = R.layout.dialog_rate_cleaner_brand,
        xmlBinder = customRateXmlBinder,
    ),
)
```

#### B. Custom XML cho `:kit-reminder` (Màn hình khoá Fullscreen)

> **Mẹo tái sử dụng View ID:** Nếu file XML riêng của bạn đặt lại các ID chuẩn của SDK (`@id/pandakit_tv_title`, `@id/pandakit_tv_content`, `@id/pandakit_btn_cta`, `@id/pandakit_btn_close`, `@id/pandakit_iv_hero`, `@id/pandakit_iv_background`), SDK sẽ **tự động bind sẵn** dữ liệu, ảnh bất đồng bộ và nút bấm. Bạn chỉ cần viết thêm `xmlBinder` cho các View mở rộng đặc thù của App!

```kotlin
import android.widget.TextView
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.PandaReminderXmlBinder
import com.panda.kit.reminder.pandaReminderConfig

PandaReminder.configure(
    context = this,
    config = pandaReminderConfig {
        targetActivityClass = HomeActivity::class.java
        customFullscreenLayoutResId = R.layout.activity_lockscreen_custom_brand
        xmlBinder = PandaReminderXmlBinder { rootView, model, actions ->
            rootView.findViewById<TextView>(R.id.tv_lock_title)?.text = model.title
            rootView.findViewById<TextView>(R.id.tv_lock_body)?.text = model.content
            rootView.findViewById<TextView>(R.id.btn_lock_open)?.apply {
                text = model.buttonText
                setOnClickListener { actions.onOpenClick() }
            }
            rootView.findViewById<TextView>(R.id.btn_lock_dismiss)?.setOnClickListener {
                actions.onDismissClick()
            }
        }
    },
)
```

#### C. Custom XML cho `:kit-update` (Tự động dịch theo ngôn ngữ App & ẩn nút Huỷ khi ở chế độ `FORCE`)

```kotlin
import android.view.View
import android.widget.TextView
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.PandaUpdateXmlBinder
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdatePriorityMode

val customUpdateXmlBinder = PandaUpdateXmlBinder { rootView, state, actions ->
    rootView.findViewById<TextView>(R.id.tv_update_badge)?.text = state.badgeText
    rootView.findViewById<TextView>(R.id.tv_update_title)?.text = state.title
    rootView.findViewById<TextView>(R.id.tv_update_desc)?.text = state.description
    rootView.findViewById<TextView>(R.id.tv_update_version)?.text = state.versionLabel
    rootView.findViewById<TextView>(R.id.tv_update_changelog_header)?.text = state.whatsNewHeaderText
    rootView.findViewById<TextView>(R.id.tv_update_changelog)?.text =
        state.whatsNewItems.joinToString(separator = "\n") { item -> "• $item" }

    rootView.findViewById<TextView>(R.id.btn_update_now)?.apply {
        text = state.updateButtonText
        setOnClickListener { actions.onUpdateClick() }
    }
    rootView.findViewById<TextView>(R.id.btn_update_later)?.apply {
        visibility = if (state.isCancelable) View.VISIBLE else View.GONE
        text = state.laterButtonText
        setOnClickListener { if (state.isCancelable) actions.onCancelClick() }
    }
}

// Để trống title / description / CTA trong UpdateDialogContent để SDK tự động điền bản dịch theo ngôn ngữ của App!
PandaUpdate.showDialog(
    activity = this,
    priorityMode = UpdatePriorityMode.FLEXIBLE,
    contentOverride = UpdateDialogContent(
        logoResId = R.mipmap.ic_launcher,
        versionNameLabel = "2.5.0",
        customLayoutResId = R.layout.dialog_update_cleaner_brand,
        xmlBinder = customUpdateXmlBinder,
    ),
)
```

---

### Cấp độ 3: Ghi đè hoàn toàn bằng `@Composable` (`:kit-rate-compose`, `:kit-reminder-compose`, `:kit-update-compose`)

Dành cho các ứng dụng viết bằng **Jetpack Compose** muốn đồng bộ 100% Design System Compose của dự án:

```kotlin
import com.panda.kit.rate.compose.PandaRateCompose
import com.panda.kit.reminder.compose.PandaReminderCompose
import com.panda.kit.update.compose.PandaUpdateCompose

// 1. Ghi đè hộp thoại Rate App bằng Composable của Host App
PandaRateCompose.setDialogContent { state, actions ->
    MyBrandComposeRateDialog(
        title = state.title,
        description = state.description,
        selectedStars = state.selectedStars,
        isSubmitEnabled = state.isSubmitEnabled,
        onSelectStars = actions.onSelectStars,
        onSubmit = actions.onSubmitClick,
        onCancel = actions.onCancelClick,
    )
}

// 2. Ghi đè toàn bộ màn hình Lockscreen Fullscreen Reminder bằng Composable của Host App
// (model tự động cập nhật reactive khi ảnh heroBitmap / backgroundBitmap tải xong trên Dispatchers.IO!)
PandaReminderCompose.setFullscreenContent { model, actions ->
    MyBrandLockscreenComposable(
        title = model.title,
        content = model.content,
        buttonText = model.buttonText,
        heroBitmap = model.heroBitmap,
        onOpenClick = actions.onOpenClick,
        onDismissClick = actions.onDismissClick,
    )
}

// 3. Ghi đè hộp thoại App Update (Force / Flexible) bằng Composable của Host App
PandaUpdateCompose.setDialogContent { state, actions ->
    MyBrandComposeUpdateSheet(
        title = state.title,
        description = state.description,
        versionLabel = state.versionLabel,
        whatsNewItems = state.whatsNewItems,
        isCancelable = state.isCancelable, // false khi ở chế độ FORCE Update
        onUpdateClick = actions.onUpdateClick,
        onLaterClick = actions.onCancelClick,
    )
}

// Hoặc dùng mẫu Compose dựng sẵn của SDK / quay về XML mặc định bất kỳ lúc nào:
// PandaUpdateCompose.useDefaultComposeDialog()
// PandaUpdateCompose.clearDialogContent()
```

---

## 4. Click Callbacks & Điều hướng động (`Callbacks` & `IntentFactory`)

Ngoài `listener` lắng nghe sự kiện tổng quát, cả 3 kit đều cung cấp **Click Callbacks chi tiết** cho từng thao tác người dùng và cho phép **chặn/ghi đè luồng xử lý mặc định** khi cần:

### 4.1. `PandaRateCallbacks` trong `:kit-rate`

```kotlin
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.PandaRateCallbacks
import com.panda.kit.rate.pandaRateConfig

PandaRate.configure(
    context = this,
    config = pandaRateConfig {
        callbacks = PandaRateCallbacks(
            onDialogShown = {
                // Hộp thoại Rate vừa hiển thị thành công trên màn hình
            },
            onStarClicked = { selectedStars, previousStars ->
                // Người dùng chạm đổi số sao (ví dụ từ 5 -> 3 sao)
            },
            onRateClicked = { selectedStars, willRouteToStore ->
                // Trả về false -> để SDK tiếp tục chạy luồng mặc định (mở In-App Review / Store hoặc onLowRatingFeedback)
                // Trả về true  -> Host App tự xử lý hoàn toàn, SDK bỏ qua bước mở Store mặc định
                false
            },
            onCancelClicked = { dismissSource, selectedStars, dismissCount ->
                // dismissSource: CANCEL_BUTTON, BACK_PRESS, hoặc TOUCH_OUTSIDE
            },
            onStoreFlowFinished = { flowType, isSuccess ->
                // flowType: IN_APP_REVIEW hoặc PLAY_STORE_LISTING
            },
        )
    },
)
```

### 4.2. `PandaReminderCallbacks` & `PandaReminderIntentFactory` trong `:kit-reminder`

`PandaReminderIntentFactory` cho phép điều hướng linh hoạt từng thông báo/màn hình khoá vào đúng màn hình tính năng chuyên sâu (Deep-link / Feature Activity) dựa theo `payload.event` hoặc `payload.scheduleId`:

```kotlin
import android.content.Intent
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.PandaReminderCallbacks
import com.panda.kit.reminder.PandaReminderIntentFactory
import com.panda.kit.reminder.pandaReminderConfig

PandaReminder.configure(
    context = this,
    config = pandaReminderConfig {
        targetActivityClass = HomeActivity::class.java

        // Điều hướng động sang màn hình đích khác nhau tuỳ theo mã sự kiện (áp dụng cho cả Notification lẫn Lockscreen CTA)
        intentFactory = PandaReminderIntentFactory { context, payload ->
            when (payload.event) {
                "clean_junk_5s" -> Intent(context, JunkCleanActivity::class.java)
                "battery_saver" -> Intent(context, BatteryOptimizeActivity::class.java)
                else -> Intent(context, SplashActivity::class.java)
            }
        }

        callbacks = PandaReminderCallbacks(
            onNotificationPosted = { scheduleId, event, displayType ->
                // Notification đã được đẩy lên thanh trạng thái thành công
            },
            onFullscreenShown = { model ->
                // Màn hình khoá FullscreenReminderActivity vừa hiển thị
            },
            onCtaClicked = { model ->
                // Trả về false -> để SDK tự mở Activity theo intentFactory / targetActivityClass
                // Trả về true  -> Host App tự điều hướng riêng, SDK đóng Lockscreen ngay sau đó
                false
            },
            onDismissClicked = { model, source ->
                // source: ReminderDismissSource.CLOSE_BUTTON hoặc BACK_PRESS
            },
        )
    },
)
```

### 4.3. `PandaUpdateCallbacks` & `localeProvider` trong `:kit-update`

```kotlin
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.PandaUpdateCallbacks
import com.panda.kit.update.pandaUpdateConfig
import java.util.Locale

PandaUpdate.configure(
    context = this,
    config = pandaUpdateConfig {
        // Đồng bộ 100% ngôn ngữ hộp thoại Update theo ngôn ngữ người dùng chọn bên trong App (In-App Language Picker)
        localeProvider = { context ->
            Locale.forLanguageTag(AppPrefs.getLanguageCode(context))
        }

        onBeforeExternalFlow = {
            // Tạm ngưng App Open Ad trước khi chuyển sang Google Play / In-App Update
            // NextAds.skipNextAppOpen()
        }

        callbacks = PandaUpdateCallbacks(
            onDialogShown = { priorityMode ->
                // priorityMode: FLEXIBLE hoặc FORCE
            },
            onUpdateClicked = { priorityMode, willRouteToStore ->
                // Lưu ý: ở chế độ FORCE, hộp thoại LUÔN giữ khoá cứng trên màn hình kể cả sau khi mở Store
                // để người dùng không thể bấm Back từ Store về dùng lách tính năng của App!
                // Trả về false -> để SDK tự động điều hướng Google Play In-App Update / Store Listing
                // Trả về true  -> Host App tự xử lý luồng tải APK / Store riêng
                false
            },
            onCancelClicked = { dismissSource, dismissCount ->
                // dismissSource: LATER_BUTTON, BACK_PRESS, hoặc TOUCH_OUTSIDE (chỉ xảy ra ở chế độ OPTION / FLEXIBLE)
            },
            onFlexibleUpdateDownloaded = {
                // Bản cập nhật nền của Play Core đã tải xong -> có thể hiện Snackbar mời gọi PandaUpdate.completeFlexibleUpdate(context)
            },
            onStoreFlowFinished = { flowType, isSuccess ->
                // flowType: PLAY_IN_APP_IMMEDIATE, PLAY_IN_APP_FLEXIBLE, hoặc PLAY_STORE_LISTING
            },
        )
    },
)
```

---

## 5. Tracking Event tập trung (`PandaKitAnalytics` -> Firebase Analytics / AppsFlyer)

Thay vì phải lặp lại code bắn log ở từng màn hình, bạn chỉ cần gắn **1 lần duy nhất** `PandaKitAnalytics.setTracker` (hoặc `addTracker` cho nhiều nền tảng cùng lúc) tại `Application.onCreate()`. Toàn bộ sự kiện từ cả `:kit-rate`, `:kit-reminder`, `:kit-update`, `:kit-permission`, lẫn `:kit-feedback` sẽ tự động đổ về kèm hàm mở rộng `params.toAndroidBundle()`.

> 📋 Xem đặc tả BI / GA4 đầy đủ (tên event `<= 40` ký tự, kiểu dữ liệu tham số, ràng buộc GA4 và hướng dẫn debug) tại: [`docs/TRACKING_EVENTS_SPEC.md`](docs/TRACKING_EVENTS_SPEC.md).

```kotlin
import android.app.Application
import com.google.firebase.analytics.FirebaseAnalytics
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.toAndroidBundle

class MyPandaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val firebaseAnalytics = FirebaseAnalytics.getInstance(this)

        // Gắn kết nối 1 lần duy nhất cho toàn bộ Panda Kit
        PandaKitAnalytics.setTracker { eventName, params ->
            firebaseAnalytics.logEvent(eventName, params.toAndroidBundle())
        }

        // Có thể gắn thêm tracker thứ 2 (ví dụ AppsFlyer / Adjust / Log nội bộ) bằng addTracker(...)
        PandaKitAnalytics.addTracker { eventName, params ->
            // AppsFlyerLib.getInstance().logEvent(applicationContext, eventName, params)
        }
    }
}
```

### Tracking Host App & Debug Live (`trackScreen`, `trackClick`, `getRecentEvents`)

Ngoài các event tự động của SDK, Host App có thể dùng chung `PandaKitAnalytics` để bắn event chuẩn GA4 và kiểm tra lịch sử breadcrumb ngay trong quá trình debug / crash report:

```kotlin
// 1. Ghi nhận màn hình (bắn event `screen_view`)
PandaKitAnalytics.trackScreen(
    screenName = "panda_playground_home",
    screenClass = "MainActivity",
)

// 2. Ghi nhận thao tác chạm UI (bắn event `ui_click`)
PandaKitAnalytics.trackClick(
    elementName = "apply_force_update",
    screenName = "panda_playground_home",
    extraParams = mapOf("source" to "playground_card"),
)

// 3. Đọc tối đa 50 event gần nhất (ring buffer) để đính kèm bug report / kiểm thử
val breadcrumbs = PandaKitAnalytics.getRecentEvents()
```

Để xem trực tiếp toàn bộ event đang bắn trên thiết bị thật/emulator (khi `isDebugLogging = true`), chạy:

```bash
adb logcat -s PandaTracking
```

> **Tuỳ chỉnh tiền tố hoặc tắt/bật Analytics cho từng Kit:**
> - Trong `pandaRateConfig { ... }`: `isAnalyticsEnabled = true`, `analyticsEventPrefix = "panda_rate"` (có thể đổi thành `"cleaner_rate"`).
> - Trong `pandaReminderConfig { ... }`: `isAnalyticsEnabled = true`, `analyticsEventPrefix = "panda_reminder"` (có thể đổi thành `"cleaner_reminder"`).
> - Trong `pandaUpdateConfig { ... }`: `isAnalyticsEnabled = true`, `analyticsEventPrefix = "panda_update"` (có thể đổi thành `"cleaner_update"`).
> - Trong `pandaPermissionConfig { ... }`: `isAnalyticsEnabled = true`, `analyticsEventPrefix = "panda_permission"` (có thể đổi thành `"cleaner_permission"`).
> - Trong `pandaFeedbackConfig { ... }`: `isAnalyticsEnabled = true`, `analyticsEventPrefix = "panda_feedback"` (có thể đổi thành `"cleaner_feedback"`).

### 5.1. Bảng danh sách Event & Tham số mặc định của `:kit-rate`

*(Tiền tố mặc định: `panda_rate`)*

| Tên Event mặc định | Khi nào được bắn | Các tham số (`params`) đi kèm |
| :--- | :--- | :--- |
| `panda_rate_dialog_shown` | Hộp thoại Rate hiển thị thành công | `initial_stars` (`Int`), `ui_mode` (`"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`) |
| `panda_rate_star_click` | Người dùng chạm chọn mức sao mới (`1..5`) | `selected_stars` (`Int`), `previous_stars` (`Int`) |
| `panda_rate_submit_click` | Người dùng bấm nút gửi đánh giá (`Rate us` / `Rate on Google Play`) | `selected_stars` (`Int`), `routed_to_store` (`Boolean`), `store_mode` (`String`), `ui_mode` (`String`) |
| `panda_rate_cancel_click` | Người dùng đóng/bỏ qua hộp thoại Rate | `selected_stars` (`Int`), `dismiss_source` (`"cancel_button"` \| `"back_press"` \| `"touch_outside"`), `dismiss_count` (`Int`), `ui_mode` (`String`) |
| `panda_rate_skipped` | Bỏ qua khi gọi `showIfEligible(...)` hoặc không đủ điều kiện hiển thị | `reason` (`"already_rated"` \| `"disabled"` \| `"max_dismiss_count_reached"` \| `"cooldown_active"` \| `"activity_not_ready"` \| `"dialog_already_showing"`) |
| `panda_rate_store_result` | Luồng Google Play In-App Review / mở Play Store hoàn tất | `flow_type` (`"in_app_review"` \| `"play_store_listing"`), `is_success` (`Boolean`) |

### 5.2. Bảng danh sách Event & Tham số mặc định của `:kit-reminder`

*(Tiền tố mặc định: `panda_reminder`)*

| Tên Event mặc định | Khi nào được bắn | Các tham số (`params`) đi kèm |
| :--- | :--- | :--- |
| `panda_reminder_scheduled` | Đặt lịch hẹn giờ thành công trên `AlarmManager` | `schedule_id` (`Int`), `trigger_at_ms` (`Long`), `source` (`"local"` \| `"remote_v2"`) |
| `panda_reminder_displayed` | Đẩy thông báo nhắc nhở lên hệ thống thành công | `schedule_id` (`Int`), `event` (`String`), `display_type` (`"full_screen"` \| `"notification_only"`), `full_screen_launched` (`Boolean`) |
| `panda_reminder_fullscreen_shown` | Màn hình khoá `FullscreenReminderActivity` hiển thị | `schedule_id` (`Int`), `event` (`String`), `ui_mode` (`"default_xml"` \| `"custom_xml"` \| `"custom_renderer"`) |
| `panda_reminder_cta_click` | Người dùng bấm nút hành động chính (CTA) trên màn hình khoá | `schedule_id` (`Int`), `event` (`String`), `content_lock_type` (`String`), `ui_mode` (`String`) |
| `panda_reminder_dismiss_click` | Người dùng bấm nút Đóng hoặc Back trên màn hình khoá | `schedule_id` (`Int`), `event` (`String`), `dismiss_source` (`"close_button"` \| `"back_press"`) |
| `panda_reminder_skipped_cap` | Chạm trần số lần hiển thị tối đa trong ngày (V2 Smart Rotation) | `displayed_today` (`Int`), `max_per_day` (`Int`) |

### 5.3. Bảng danh sách Event & Tham số mặc định của `:kit-update`

*(Tiền tố mặc định: `panda_update`)*

| Tên Event mặc định | Khi nào được bắn | Các tham số (`params`) đi kèm |
| :--- | :--- | :--- |
| `panda_update_remote_config_applied` | Nạp chính sách JSON Remote Config thành công | `is_enabled` (`Boolean`), `mode` (`"off"` \| `"auto"` \| `"option"` \| `"flexible"` \| `"force"`), `app_launch_interval` (`Int`) |
| `panda_update_dialog_shown` | Hộp thoại Update hiển thị thành công | `priority_mode` (`"flexible"` \| `"force"`), `latest_version_code` (`Long`), `installed_version_code` (`Long`), `ui_mode` (`"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`) |
| `panda_update_cta_click` | Người dùng bấm nút Cập nhật (Update Now) | `priority_mode` (`"flexible"` \| `"force"`), `delivery_mode` (`String`), `routed_to_store` (`Boolean`), `ui_mode` (`String`) |
| `panda_update_cancel_click` | Người dùng bỏ qua hộp thoại Option / Flexible Update | `dismiss_source` (`"later_button"` \| `"back_press"` \| `"touch_outside"`), `dismiss_count` (`Int`), `latest_version_code` (`Long`), `ui_mode` (`String`) |
| `panda_update_skipped` | Bỏ qua khi gọi `checkAndShow(...)` | `reason` (`"disabled"` \| `"up_to_date"` \| `"version_skipped"` \| `"launch_interval_not_reached"` \| `"max_dismiss_count_reached"` \| `"cooldown_active"` \| `"activity_not_ready"` \| `"dialog_already_showing"` \| `"store_update_unavailable"`) |
| `panda_update_flexible_downloaded` | Gói cập nhật nền Play In-App Flexible tải hoàn tất | `latest_version_code` (`Long`) |
| `panda_update_store_result` | Luồng Google Play In-App Update / mở Store hoàn tất | `flow_type` (`"play_in_app_immediate"` \| `"play_in_app_flexible"` \| `"play_store_listing"`), `is_success` (`Boolean`) |

### 5.4. Bảng danh sách Event & Tham số mặc định của `:kit-permission`

*(Tiền tố mặc định: `panda_permission`)*

| Tên Event mặc định | Khi nào được bắn | Các tham số (`params`) đi kèm |
| :--- | :--- | :--- |
| `panda_permission_disclosure_shown` | Hộp thoại Prominent Disclosure / Settings Rationale hiển thị | `permission_id` (`String`), `step` (`"prominent_disclosure"` \| `"settings_rationale"`) |
| `panda_permission_disclosure_accepted` | Người dùng đồng ý tiếp tục từ hộp thoại Disclosure | `permission_id` (`String`), `step` (`"prominent_disclosure"` \| `"settings_rationale"`) |
| `panda_permission_disclosure_cancelled` | Người dùng huỷ hộp thoại Disclosure | `permission_id` (`String`), `step` (`String`), `source` (`"cancel_button"` \| `"back_press"` \| `"touch_outside"`) |
| `panda_permission_settings_opened` | Điều hướng người dùng sang trang Settings hệ thống | `permission_id` (`String`) |
| `panda_permission_auto_returned` | Tự động quay lại App ngay khi người dùng bật quyền trong Settings | `permission_id` (`String`), `elapsed_ms` (`Long`) |
| `panda_permission_result_resolved` | Kết quả cuối cùng của yêu cầu xin quyền được xác định | `permission_id` (`String`), `status` (`"granted"` \| `"partial_granted"` \| `"denied"` \| `"permanently_denied"`), `auto_returned` (`Boolean`) |

### 5.5. Bảng danh sách Event & Tham số mặc định của `:kit-feedback`

*(Tiền tố mặc định: `panda_feedback`)*

| Tên Event mặc định | Khi nào được bắn | Các tham số (`params`) đi kèm |
| :--- | :--- | :--- |
| `panda_feedback_shown` | Hộp thoại Feedback / Bug Report hiển thị | `reason_count` (`Int`), `ui_mode` (`"default_xml"` \| `"custom_xml"` \| `"compose_renderer"`), `rating_stars` (`Int`, tuỳ chọn) |
| `panda_feedback_reason_toggled` | Người dùng chọn / bỏ chọn chip lý do | `reason_id` (`String`), `is_selected` (`Boolean`) |
| `panda_feedback_submitted` | Người dùng bấm nút gửi góp ý | `reason_count` (`Int`), `has_message` (`Boolean`), `include_device_info` (`Boolean`), `ui_mode` (`"default_xml"` \| `"custom_xml"` \| `"compose_renderer"` \| `"programmatic"`), `rating_stars` (`Int`, tuỳ chọn) |
| `panda_feedback_dispatched` | Quá trình gửi tới các kênh Webhook / Transport hoàn tất | `submission_id` (`String`), `destination_count` (`Int`), `is_success` (`Boolean`) |
| `panda_feedback_cancelled` | Người dùng đóng hộp thoại Feedback | `dismiss_source` (`"cancel_button"` \| `"back_press"` \| `"touch_outside"`), `rating_stars` (`Int`, tuỳ chọn) |

---

## 6. Hướng dẫn sử dụng nhanh `:kit-rate`, `:kit-feedback`, `:kit-reminder`, `:kit-update` & `:kit-permission`

### 6.1. Hộp thoại Đánh giá 5 Biểu cảm (`Rate.png` UI) & Đa ngôn ngữ tự động với `:kit-rate`

- **Không có Mode / Không dùng Remote Config:** `:kit-rate` giữ API tinh gọn tuyệt đối chỉ với `PandaRate.showDialog(activity)` (mở trực tiếp, ví dụ từ mục *"Đánh giá ứng dụng"* trong Settings) và `PandaRate.showIfEligible(activity)` (tự động kiểm tra `hasRated`, `isEnabled`, `cooldownMillis` mặc định 24h, và `maxDismissCount` mặc định 3 lần).
- **Giao diện 5 Trạng thái Biểu cảm động chuẩn `Rate.png` (cho cả XML & Compose):** Khi để mặc định `defaultContent = RateDialogContent()` (`logoResId = 0`, không truyền cứng text), cả Default XML lẫn `PandaRateCompose.useDefaultComposeDialog()` tự động hiển thị giao diện `Rate.png`:
  - **5 khuôn mặt biểu cảm động** theo số sao `1..5` (khóc / buồn / đeo kính râm / cười / mắt trái tim) kèm tiêu đề & thông điệp đổi động tương ứng.
  - **Gợi ý `"The best we can get :)"` kèm mũi tên cong** trỏ trực tiếp vào ngôi sao thứ 5.
  - **Nút CTA hình viên thuốc chuyển sắc (Gradient Pill)** tự động đổi nhãn & luồng điều hướng: `1..3` sao hiển thị `"Rate us"` (thu thập góp ý nội bộ qua `onLowRatingFeedback`, không mở Store); `4..5` sao hiển thị `"Rate on Google Play"` (mở Google Play In-App Review / Play Store).
  - **Luôn cho phép đóng đúng chuẩn Google Play:** nút tròn nổi `✕` bên dưới hộp thoại, nút Back hệ thống, hoặc chạm ra vùng tối bên ngoài.
- **Đa ngôn ngữ tự động 100% theo ngôn ngữ App:** Tích hợp sẵn **17 gói ngôn ngữ (`strings.xml`)**, đồng bộ tức thì với bộ chọn ngôn ngữ nội bộ của App qua `localeProvider` và hỗ trợ truyền `@StringRes` (`titleResId`, `descriptionResId`, `rateButtonResId`, `cancelButtonResId`).

```kotlin
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateThemeMode
import com.panda.kit.rate.pandaRateConfig
import java.util.Locale

// 1. Khởi tạo trong Application.onCreate — đồng bộ ngôn ngữ App qua localeProvider & để trống RateDialogContent() để hiện UI Rate.png
PandaRate.configure(
    context = this,
    config = pandaRateConfig {
        themeMode = RateThemeMode.DARK
        localeProvider = { context ->
            Locale.forLanguageTag(AppPrefs.getLanguageCode(context))
        }
        defaultContent = RateDialogContent()
        onBeforeExternalFlow = {
            // Tạm ngưng App Open Ad trước khi mở Google Play In-App Review / Store
            // NextAds.skipNextAppOpen()
        }
        onLowRatingFeedback = { selectedStars ->
            // Ghi nhận góp ý nội bộ khi người dùng chọn 1..3 sao ("Rate us" — không mở Store)
        }
    },
)

// 2. Gọi hiển thị thông minh khi đủ điều kiện (chưa đánh giá, đang bật, hết thời gian cooldown, chưa vượt maxDismissCount)
PandaRate.showIfEligible(activity = this)

// 3. Mở trực tiếp hộp thoại Rate bất kỳ lúc nào (mặc định 5 sao — mặt mắt trái tim, hoặc truyền initialSelectedStars = 1)
PandaRate.showDialog(activity = this)
// PandaRate.showDialog(activity = this, contentOverride = RateDialogContent(initialSelectedStars = 1))

// 4. Tuỳ chọn (nếu dùng :kit-rate-compose): render cùng giao diện Rate.png bằng Jetpack Compose
// PandaRateCompose.useDefaultComposeDialog()
```

### 6.2. Áp dụng Remote Config & Lập lịch Local với `:kit-reminder`

Xem đặc tả JSON **V2 Smart Rotation (`JSON Object`)** chi tiết tại [docs/REMINDER_CONFIG_JSON.md](docs/REMINDER_CONFIG_JSON.md).

```kotlin
import com.panda.kit.core.fold
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderSchedule

// 1. Nạp cấu hình từ Firebase Remote Config (định dạng JSON Object V2 Smart Rotation)
PandaReminder.applyRemoteConfig(
    context = applicationContext,
    remoteConfigJson = firebaseRemoteConfig.getString("reminder_lockscreen_config"),
    targetActivity = HomeActivity::class.java,
).fold(
    onSuccess = { scheduledCount -> /* Đã lập lịch scheduledCount mốc */ },
    onFailure = { error -> /* Xử lý lỗi an toàn: error.code */ },
)

// 2. Lập lịch Local trực tiếp (afterDelay, Daily, Weekly, Monthly, IntervalDays)
PandaReminder.schedule(
    context = context,
    schedule = ReminderSchedule.afterDelay(
        id = 101,
        delayMillis = 5_000L,
        title = "Dọn rác bộ nhớ ngay!",
        content = "Thiết bị vừa phát hiện 1.4 GB bộ nhớ đệm có thể giải phóng.",
        buttonText = "Dọn ngay",
        event = "clean_junk_5s",
        displayType = ReminderDisplayType.FULL_SCREEN,
    ),
    targetActivity = HomeActivity::class.java,
)

// 3. Đọc dữ liệu mở App từ Reminder trong onCreate & onNewIntent của Activity đích
val payload = PandaReminder.readLaunchPayload(intent)
if (payload?.isFromReminder == true) {
    val eventName = payload.event
    val scheduleId = payload.scheduleId
}
```

### 6.3. Quản lý Force Update, Option Update & Đa ngôn ngữ tự động với `:kit-update`

Xem đặc tả đầy đủ về JSON Remote Config & Đa ngôn ngữ tại [docs/UPDATE_CONFIG_JSON.md](docs/UPDATE_CONFIG_JSON.md).

#### A. Hành vi chuẩn giữa `FORCE` Update và `OPTION` Update

- **Force Update (`"mode": "FORCE"`):**
  - **Không bao giờ đóng hộp thoại:** chặn cứng nút Back, chặn chạm ra ngoài, ẩn hoàn toàn nút `"Để sau"`.
  - **Không thể lách qua cổng chặn:** khi người dùng bấm `"Cập nhật ngay"`, SDK mở Google Play Store nhưng **vẫn giữ hộp thoại Force Update khoá cứng trên màn hình** (kết hợp `PandaUpdate.resumePendingUpdateIfNeeded(this)` trong `onResume()`). Nếu người dùng từ Store quay lại mà chưa cập nhật, họ tuyệt đối không thể vào sử dụng các tính năng của App.
- **Option Update (`"mode": "OPTION"` / `"FLEXIBLE"`):**
  - **Đóng thoải mái để dùng tiếp App:** người dùng có thể bấm `"Để sau"` (`Later`), nút Back hoặc chạm ra ngoài để đóng hộp thoại và tiếp tục sử dụng mọi tính năng của App bình thường.
  - Tự động nhắc lại đúng theo chu kỳ mở App `app_launch_interval` (`1` = lần nào vào App cũng hiện; `3` = cứ 3 lần vào App hiện 1 lần: Launch `#1`, `#4`, `#7`...).

> **Chỉ hiện dialog khi Google Play đã có bản mới cho thiết bị** (`shouldVerifyStoreAvailability = true`, mặc định): Play phát hành dần theo thiết bị nên bản phát hành mới có thể chưa tới máy người dùng. `checkAndShow` hỏi Play In-App Update API trước khi hiện; nếu Play chưa có bản mới thì bỏ qua (`store_update_unavailable`), **kể cả `FORCE`**, để người dùng không bị kẹt. Nếu không truy vấn được Play (mất kết nối, lỗi), `FORCE` chỉ chặn khi Play **đã từng báo** có bản mới hơn bản đang cài; `FLEXIBLE` bỏ qua.
> - Bản build không cài từ Google Play (debug, APK nội bộ) không được Play báo có bản mới. Để thử trọn luồng `checkAndShow` trên bản debug, đặt `debugStoreVersionCode = 999L` trong `PandaUpdate.configure { }`: SDK coi như Play đang có bản đó (chu kỳ, cooldown, Force vẫn áp dụng). Tuỳ chọn này **bị bỏ qua nếu app không debuggable**. Chỉ xem giao diện thì dùng `showDialog(...)`; unit test dùng `FakePandaUpdate.storeVersionCode`. Riêng `skipCurrentLatestVersion()` khi đang giả lập vẫn lưu số giả lập thành phiên bản bị bỏ qua: gọi `resetState()` trước khi cài bản release đè lên.
> - `checkAndShow` trả về `Success(true)` khi **bắt đầu** kiểm tra; kết quả thực tế nằm ở `UpdateEvent.Shown` / `UpdateEvent.Skipped`.
> - `showDialog(...)` và cấu hình `customStoreUrl` / package khác không qua bước kiểm tra này.

> **Phiên bản đích luôn lấy từ Google Play:** cấu hình không khai báo `versionCode` nào; mỗi bản release đều được nhắc (bỏ qua phiên bản, cooldown, chu kỳ mở App vẫn áp dụng cho Option). Không có ngưỡng phiên bản tối thiểu: `mode = FORCE` bắt buộc **mọi** bản release, `AUTO` giống `OPTION`. Cài ngoài Play, dùng `customStoreUrl` hoặc tắt `shouldVerifyStoreAvailability` thì `checkAndShow` không tự nhắc (dùng `showDialog(...)`). `evaluateEligibility(...)` (đồng bộ) dựa trên phiên bản Play báo lần gần nhất.

#### B. Đa ngôn ngữ tự động 100% theo Ngôn ngữ của App (15+ ngôn ngữ tích hợp sẵn)

- `:kit-update` dựng sẵn từ điển đa ngôn ngữ cho **15+ ngôn ngữ quốc tế**: `vi`, `en`, `es`, `pt`, `fr`, `de`, `ja`, `ko`, `zh-CN`, `zh-TW`, `hi`, `in`/`id`, `th`, `tr`, `ru`, `ar`.
- **Khuyến nghị số 1 trên Firebase Remote Config:** Chỉ gửi cấu hình phiên bản & cơ chế (`mode`, `app_launch_interval`) — **KHÔNG truyền cứng `title` / `description` tiếng Anh** ở root JSON để SDK tự động dịch 100% (`badge`, `title`, `description`, `whats_new_header`, `update_button_text`, `later_button_text`) theo ngôn ngữ hiện tại của App!
- Nếu muốn thay đổi thông điệp / `whats_new` động đa ngôn ngữ từ xa, hãy dùng object `"i18n": { "vi": {...}, "en": {...}, "es": {...}, "ja": {...} }`.
- Để đồng bộ với **Bộ chọn ngôn ngữ nội bộ của App (`In-App Language Picker`)**, cấu hình `localeProvider = { context -> Locale.forLanguageTag(AppPrefs.getLanguageCode(context)) }` và/hoặc truyền `@StringRes` (`titleResId`, `descriptionResId`, `updateButtonResId`, `laterButtonResId`) trong `UpdateDialogContent`.

#### C. Mẫu cấu hình JSON & Tích hợp Kotlin

```json
// 1. Force Update — chỉ gửi phiên bản & mode để tự động dịch 100% theo ngôn ngữ App và khoá cứng cổng chặn
{"mode": "FORCE", "latest_version_name": "2.5.0"}

// 2. Option Update — cho phép đóng; nhắc mỗi 3 lần vào App + tuỳ chọn whats_new đa ngôn ngữ qua "i18n"
{
  "mode": "OPTION",
  "latest_version_name": "2.5.0",
  "app_launch_interval": 3,
  "i18n": {
    "vi": {"whats_new": ["Tăng tốc độ quét 40%", "Tối ưu pin trên Android 16"]},
    "en": {"whats_new": ["40% faster scan engine", "Android 16 battery optimization"]}
  }
}

// 3. Tắt Update — vô hiệu hoá hoàn toàn hộp thoại cập nhật
{"mode": "OFF"}
```

```kotlin
import com.panda.kit.core.fold
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode

// 1. Đồng bộ chính sách từ Firebase Remote Config (thường đặt sau khi fetchAndActivate thành công)
PandaUpdate.applyRemoteConfig(
    context = applicationContext,
    remoteConfigJson = firebaseRemoteConfig.getString("panda_update_policy"),
).fold(
    onSuccess = { policy -> /* Đã lưu UpdatePolicy (mode=${policy.mode}, interval=${policy.appLaunchIntervalOverride}) */ },
    onFailure = { error -> /* JSON rỗng hoặc lỗi cú pháp được cô lập an toàn: error.code */ },
)

// Hoặc cấu hình trực tiếp bằng Kotlin DSL nếu không dùng JSON (để trống title/description để tự dịch theo ngôn ngữ App):
// - Force Update:  PandaUpdate.setPolicy(context, UpdatePolicy.forceUpdate(latestVersionName = "2.5.0"))
// - Option Update: PandaUpdate.setPolicy(context, UpdatePolicy.optionUpdate(appLaunchInterval = 3))
// - Tắt Update:    PandaUpdate.setPolicy(context, UpdatePolicy.disabled())

// 2. Kiểm tra điều kiện mỗi lần người dùng mở App tại HomeActivity.onCreate():
// (Dùng savedInstanceState == null để xoay màn hình không bị tính thêm 1 lần mở App mới)
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
        PandaUpdate.checkAndShow(activity = this)
    }
}

// 3. Đặt trong HomeActivity.onResume() để:
// - Tiếp tục luồng Google Play Immediate Update đang dở dang nếu người dùng thoát giữa chừng
// - Giữ vững cổng chặn FORCE Update nếu người dùng quay về từ Play Store mà chưa cập nhật
override fun onResume() {
    super.onResume()
    PandaUpdate.resumePendingUpdateIfNeeded(this)
}

// 4. Mở trực tiếp hộp thoại Update bất kỳ lúc nào (ví dụ từ mục "Kiểm tra cập nhật" trong Settings)
PandaUpdate.showDialog(
    activity = this,
    priorityMode = UpdatePriorityMode.FLEXIBLE,
)
```

### 6.4. Xin quyền Runtime, Special Access, Prominent Disclosure & Auto-Return với `:kit-permission`

- **Một API duy nhất cho cả Runtime & Special Access:** Hỗ trợ đầy đủ quyền Runtime (`Notifications`, `Camera`, `MediaVisual` với trạng thái `PARTIAL_GRANTED` trên Android 14+, ...) và quyền đặc biệt qua Settings (`AllFilesAccess`, `UsageStats`, `SystemOverlay`, `ExactAlarm`, `FullScreenIntent`, `IgnoreBatteryOptimizations`, ...).
- **Prominent Disclosure chuẩn Google Play (`DisclosurePolicy`):** Chế độ `AUTO` tự động hiển thị hộp thoại giải thích (XML hoặc Compose) cho các quyền Special Access hoặc khi cần giải trình (`shouldShowRequestPermissionRationale`), `ALWAYS` luôn hiển thị trước khi xin, và `NEVER` đi thẳng tới hệ thống.
- **Auto-Return thông minh từ màn hình Settings:** Khi `isAutoReturnFromSettingsEnabled = true`, SDK tự động theo dõi trạng thái cấp quyền trong lúc người dùng thao tác ở Settings và đưa người dùng quay lại Activity ngay khi quyền được bật (kèm cờ `result.wasAutoReturnedFromSettings = true`).

```kotlin
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.PandaPermission
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionThemeMode
import com.panda.kit.permission.compose.PandaPermissionCompose
import com.panda.kit.permission.compose.rememberPandaPermissionState

// 1. Cấu hình (tuỳ chọn, tự động kế thừa languageTag & analytics từ PandaKit.setup)
PandaPermission.configure(this) {
    themeMode = PermissionThemeMode.SYSTEM
    defaultDisclosurePolicy = DisclosurePolicy.AUTO
    isAutoReturnFromSettingsEnabled = true
}

// 2. Xin quyền Runtime (ví dụ Photos & Videos, hỗ trợ PARTIAL_GRANTED trên Android 14+)
PandaPermission.request(
    activity = this,
    permission = PandaPermissionType.MediaVisual,
) { result ->
    if (result.isGranted) {
        // GRANTED hoặc PARTIAL_GRANTED
    }
}

// 3. Xin quyền Special Access kèm Prominent Disclosure (XML mặc định hoặc Default Compose) & Auto-Return
PandaPermissionCompose.useDefaultComposeDialog() // hoặc clearDialogContent() để dùng XML
PandaPermission.request(
    activity = this,
    permission = PandaPermissionType.AllFilesAccess,
    disclosurePolicy = DisclosurePolicy.ALWAYS,
) { result ->
    // result.wasAutoReturnedFromSettings == true nếu vừa tự động quay lại từ Settings
}

// 4. Trong Jetpack Compose: tự động cập nhật trạng thái khi ON_RESUME
@Composable
fun StoragePermissionRow() {
    val permissionState = rememberPandaPermissionState(
        permission = PandaPermissionType.AllFilesAccess,
        disclosurePolicy = DisclosurePolicy.AUTO,
    )
    if (!permissionState.isGranted) {
        // Gọi permissionState.launchRequest() khi người dùng bấm nút
    }
}
```

### 6.5. Thu thập Feedback `1–3★`, Bug Report & Gửi Webhook đa kênh với `:kit-feedback`

- **Lá chắn `1–3★` tự động (`bindToPandaRate = true`):** Chỉ cần cấu hình `PandaFeedback.configure(this) { ... }` (mặc định `bindToPandaRate = true`), mỗi khi người dùng chấm `1..3` sao trong `:kit-rate`, `PandaFeedback` tự động bật sheet góp ý nội bộ và bỏ qua Play Store.
- **Đẩy đa kênh không cần backend riêng:** Hỗ trợ sẵn **Telegram Bot**, **Slack Webhook**, **Discord Webhook**, **Firebase Firestore REST API**, **Custom REST Webhook**, hoặc tự xử lý qua `FeedbackTransport { submission -> ... }`.
- **Metadata thiết bị thực tế:** Tự động đính kèm model, Android version, API level, RAM trống/tổng, bộ nhớ trống, version App & locale (người dùng có thể tắt/bật toggle ngay trên sheet).

```kotlin
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.FeedbackThemeMode
import com.panda.kit.feedback.FeedbackTransport
import com.panda.kit.feedback.PandaFeedback
import com.panda.kit.feedback.compose.PandaFeedbackCompose

// 1. Cấu hình tại Application.onCreate() — tự động nối với PandaRate (1–3★)
PandaFeedback.configure(this) {
    themeMode = FeedbackThemeMode.SYSTEM
    bindToPandaRate = true

    // Gửi đồng thời tới nhiều kênh (tuỳ chọn 1 hoặc nhiều)
    telegram(botToken = BuildConfig.TG_BOT_TOKEN, chatId = BuildConfig.TG_CHAT_ID)
    slack(webhookUrl = BuildConfig.SLACK_WEBHOOK_URL)
    discord(webhookUrl = BuildConfig.DISCORD_WEBHOOK_URL)
    firestore(projectId = "my-panda-app", collectionName = "app_feedback", apiKey = BuildConfig.FIREBASE_API_KEY)
    webhook(endpointUrl = "https://api.myapp.com/v1/feedback", headers = mapOf("X-Api-Key" to BuildConfig.API_KEY))

    // Hoặc xử lý tuỳ biến (ví dụ: lưu local / gọi Retrofit nội bộ)
    customTransport = FeedbackTransport { submission ->
        // submission.ratingStars, submission.selectedReasonIds, submission.message, submission.deviceMetadata
        PandaKitResult.Success(Unit)
    }
}

// 2. Mở trực tiếp từ màn hình Settings -> "Report a Bug" (ratingStars = null)
PandaFeedbackCompose.useDefaultComposeSheet() // hoặc clearDialogContent() để dùng XML mặc định
PandaFeedback.showDialog(activity = this, ratingStars = null)
```

---

## 7. Hướng dẫn Migration từ `LockScreenSDK` (`reminderlockscreen`) sang `PandaReminder`

| Tác vụ | `LockScreenSDK` cũ (`reminderlockscreen`) | `PandaReminder` mới (`:kit-reminder`) |
| :--- | :--- | :--- |
| Khởi tạo từ Remote Config | `LockScreenSDK.init(context, json, HomeActivity::class.java)` | `PandaReminder.init(context, json, HomeActivity::class.java)` hoặc `PandaReminder.applyRemoteConfig(...)` |
| Cấu hình icon, tên kênh, giao diện | Sửa trực tiếp resource/source trong module copy-paste | `PandaReminder.configure(context, pandaReminderConfig { ... })` + `PandaReminderCompose` |
| Kiểm tra mở từ Lockscreen | `intent.getBooleanExtra("isFromLockScreen", false)` | Giữ tương thích 100% key cũ **HOẶC** gọi `PandaReminder.readLaunchPayload(intent)` |
| Lấy tên sự kiện tracking | `intent.getStringExtra("event")` | Giữ tương thích 100% key cũ **HOẶC** `payload.event` + tự động bắn qua `PandaKitAnalytics` |
| Định dạng JSON Remote Config | Mảng V1 `[...]` hoặc Object V2 `{...}` | Chỉ hỗ trợ **JSON Object V2 Smart Rotation `{...}`** (mảng V1 `[...]` cũ bị từ chối an toàn với mã lỗi `INVALID_JSON`, và mọi alarm V1 cũ trên thiết bị nâng cấp sẽ tự động được huỷ) |

---

## 8. Lưu ý về Chính sách Google Play (`USE_FULL_SCREEN_INTENT`)

Kể từ **Android 14 (API 34)**, quyền `android.permission.USE_FULL_SCREEN_INTENT` chỉ được tự động cấp cho nhóm ứng dụng Báo thức / Gọi điện hoặc ứng dụng đã khai báo biểu mẫu hợp lệ trên Play Console:

- **Trường hợp 1 (App giữ tính năng nhắc nhở toàn màn hình khoá):** Khai báo mục **Full-screen intent permission** trên Play Console và kiểm tra `PandaReminder.canUseFullScreenIntent(context)` trên Android 14+. Khi chưa cấp quyền, SDK tự động hạ cấp về **Heads-Up Notification** an toàn.
- **Trường hợp 2 (App chỉ dùng Heads-Up Notification, không khai báo quyền Fullscreen):** Thêm dòng gỡ quyền vào `app/src/main/AndroidManifest.xml` của Host App:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission
        android:name="android.permission.USE_FULL_SCREEN_INTENT"
        tools:node="remove" />

</manifest>
```

---

## 9. Chạy ứng dụng Demo (`:sample`) & Kiểm thử

```bash
# Chạy toàn bộ Unit Test trên các module thư viện được publish
./gradlew testPublishedModules

# Biên dịch bản Debug của ứng dụng Playground (XML + Compose Override + Live Analytics)
./gradlew :sample:assembleDebug

# Biên dịch bản Minified (bật R8 full shrinking + obfuscation) để kiểm chứng consumer-rules.pro
./gradlew :sample:assembleMinified
```
