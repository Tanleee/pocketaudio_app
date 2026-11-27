# PocketAudio — Ứng dụng Android điều khiển máy nghe nhạc ESP32 qua WiFi cục bộ

**PocketAudio** là ứng dụng Android gốc (Kotlin + Jetpack Compose + Material 3) thay thế giao diện web nội bộ của máy nghe nhạc tự chế (**ESP32 + ESP32-C3 + màn hình TFT ST7789 240×320**). Ứng dụng tự động tìm thiết bị trong mạng WiFi qua mDNS/NSD, điều khiển phát nhạc, quản lý thẻ nhớ SD, chuyển đổi nhạc sang **WAV 44.1 kHz 16-bit Mono** và cắt/chuyển ảnh nền sang **RGB565 240×320 (153.600 byte)** ngay trên điện thoại.

- **Không cần tài khoản / đăng nhập**
- **Không dùng Cloud / Firebase / ESP RainMaker / BLE**
- **Giao diện tiếng Anh, chế độ tối (Dark Theme `#262624` / `#30302E`, nhấn vàng Amber `#FBBF24`)**

---

## 1. Cách biên dịch & cài đặt (Build)

Yêu cầu:
- Android Studio Ladybug trở lên (hoặc JDK 17 + Android SDK 36).
- Thiết bị Android chạy **Android 8.0 (API 26)** trở lên.

Các lệnh Gradle:
```bash
# Biên dịch bản APK Debug
gradle :app:assembleDebug

# Chạy toàn bộ Unit Test (kiểm tra chuẩn hóa tên file, RGB565 153600 byte, WAV header 44 byte, JSON parser)
gradle :app:testDebugUnitTest
```

File APK sau khi build nằm tại: `app/build/outputs/apk/debug/app-debug.apk`.

---

## 2. Hướng dẫn sử dụng với thiết bị thật

1. **Kết nối WiFi**: Bật nguồn máy nghe nhạc PocketAudio và đảm bảo điện thoại đang kết nối **cùng mạng WiFi** với thiết bị.
2. **Tự động tìm thiết bị (NSD / mDNS)**:
   - Khi mở app, màn hình **Connect** tự động quét dịch vụ mDNS `_http._tcp` có tên chứa `"PocketAudio"` (cổng `80`), đồng thời thử địa chỉ IP đã lưu gần nhất và `http://musicplayer.local`.
   - Sau khi xác nhận qua `GET /api/status`, app tự động chuyển vào giao diện chính và lưu IP vào DataStore cho lần mở sau.
3. **Nhập IP thủ công (nếu mạng chặn mDNS)**:
   - Nhấn **"Enter IP manually"** trên màn hình Connect (hoặc trong **Settings**) và nhập địa chỉ IPv4 hiển thị trên màn hình TFT của máy nghe nhạc (ví dụ `192.168.1.50`).
4. **Điều khiển & Quản lý**:
   - **Tab Player**: Xem tên bài đang chạy (chữ chạy ngang), tiến trình `mm:ss / mm:ss`, nút Previous / Play-Pause / Stop / Next, thanh trượt **Volume (0–100)** và **Screen brightness (10–100)** (chống giật khi đang kéo).
   - **Tab Library**: Xem danh sách file `.wav` trên thẻ SD, kéo xuống để làm mới, lọc theo tên, chạm để phát ngay (`play_track`), hoặc xóa file (`delete_track`) kèm hộp thoại xác nhận.
   - **Tab Upload → Music**: Chọn một hoặc nhiều file âm thanh (`MP3`, `WAV`, `FLAC`, `M4A/AAC`, `OGG`). Hỗ trợ thanh trượt **Volume gain** (từ `0.10x` đến `1.50x`, bước `0.05`, mặc định **`0.50x`**, kèm nút **Reset** về `0.5` và tự lưu vào DataStore). App giải mã và chuyển đổi theo luồng (streaming) sang **WAV 44.100 Hz, 16-bit signed PCM, Mono, little-endian** (trộn xuống Mono → lấy mẫu lại 44.100 Hz → nhân hệ số `gain` → giới hạn trong `[-1.0, 1.0]` → xuất Int16 little-endian) trong `cacheDir`, kiểm tra dung lượng trống trên thẻ SD rồi tải lên qua `POST /api/upload/audio?name=<ten>.wav`.
   - **Tab Upload → Wallpaper**: Chọn ảnh từ thư viện (Photo Picker), kéo và chụm hai ngón tay để căn khung dọc **3:4 (240×320)**, bật/tắt **Floyd-Steinberg dithering**, xem trước ảnh 16-bit RGB565 và gửi đúng **153.600 byte** qua `POST /api/upload/wallpaper?name=<ten>`.

---

## 3. Cách bật Chế độ thử nghiệm (Demo Mode) khi không có mạch ESP32

Nếu bạn đang chạy ứng dụng trên trình giả lập (Android Emulator) hoặc chưa bật phần cứng ESP32:
1. Ngay tại màn hình **Connect**, nhấn nút **"Demo mode"** ở thẻ dưới cùng; **HOẶC**
2. Nhấn biểu tượng bánh răng **Settings** ở góc trên bên phải → bật công tắc **"Demo mode"**.

Khi **Demo mode** bật:
- Ứng dụng giả lập một thiết bị `PocketAudio ESP32 (Demo)` tại `192.168.1.88` với danh sách bài hát mẫu trên thẻ SD 16 GB, loa Bluetooth giả lập và thời gian phát nhạc tăng dần theo thời gian thực.
- Bạn có thể thử nghiệm đầy đủ các nút Play/Pause/Stop/Next/Previous, kéo thanh Volume & Brightness, xóa bài hát, cũng như chọn file nhạc/ảnh thật trên máy để kiểm tra luồng chuyển đổi WAV 44.1 kHz Mono, cắt ảnh RGB565 240×320 và thanh tiến trình tải lên.

---

## 4. Cây thư mục dự án

```text
.
├── README.md
├── metadata.json
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/pocketaudio/app/
        │   │   ├── MainActivity.kt
        │   │   ├── data/
        │   │   │   ├── NsdDiscoveryManager.kt
        │   │   │   ├── PocketAudioRepository.kt
        │   │   │   ├── SettingsDataStore.kt
        │   │   │   └── WifiNetworkBinder.kt
        │   │   ├── model/
        │   │   │   └── Models.kt
        │   │   ├── service/
        │   │   │   └── UploadForegroundService.kt
        │   │   ├── ui/
        │   │   │   ├── PocketAudioViewModel.kt
        │   │   │   ├── components/
        │   │   │   │   └── TopStatusHeader.kt
        │   │   │   ├── screens/
        │   │   │   │   ├── ConnectScreen.kt
        │   │   │   │   ├── LibraryScreen.kt
        │   │   │   │   ├── PlayerScreen.kt
        │   │   │   │   ├── SettingsScreen.kt
        │   │   │   │   └── UploadScreen.kt
        │   │   │   └── theme/
        │   │   │       └── PocketAudioTheme.kt
        │   │   └── util/
        │   │       ├── FileNameSanitizer.kt
        │   │       ├── JsonParsers.kt
        │   │       ├── WallpaperConverter.kt
        │   │       └── WavTranscoder.kt
        │   └── res/
        │       ├── drawable/
        │       │   ├── ic_launcher_background.xml
        │       │   ├── ic_launcher_fg_img.png
        │       │   ├── ic_launcher_foreground.xml
        │       │   ├── ic_launcher_monochrome.xml
        │       │   └── ic_launcher_monochrome_img.png
        │       ├── mipmap-anydpi-v26/
        │       │   ├── ic_launcher.xml
        │       │   └── ic_launcher_round.xml
        │       ├── mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
        │       │   ├── ic_launcher.png
        │       │   └── ic_launcher_round.png
        │       ├── values/
        │       │   ├── colors.xml
        │       │   ├── strings.xml
        │       │   └── themes.xml
        │       └── xml/
        │           └── network_security_config.xml
        └── test/java/com/example/
            ├── ExampleRobolectricTest.kt
            └── ExampleUnitTest.kt
```
