# SkyFi Data Widget

App Android nhỏ gọn để xem **dung lượng data còn lại** của SIM SkyFi (SkyFi Mobile) mà không cần soạn SMS hay bấm USSD `*090*5#`.

- Widget 1x1 hình tròn (style Token Studio: nền tối gradient, vòng tiến độ champagne → bronze, số **MB** còn lại ở giữa). Chạm widget = làm mới ngay (hiện `…` khi đang tải), tự cập nhật nền mỗi 30 phút.
- Widget 2x1 (2 cột × 1 hàng, dạng ngang): bên trái là vòng tròn tiến độ + số MB còn lại, bên phải là đếm ngược **reset data** (`RESET SAU 29 ngày` + ngày `17/01/2027`). Chạm = làm mới ngay.
- Widget 4x2 đầy đủ: số MB còn lại, thanh tiến độ, tên gói, hạn gói và lần cập nhật cuối.
- Tự động cập nhật nền mỗi 30 phút khi có mạng (WorkManager) + nút làm mới ngay trên widget.
- Thông báo khi data còn ≤ 500 MB (1 lần cho mỗi chu kỳ gói).
- Không cần đăng nhập, không lưu mật khẩu/OTP, không xin quyền SMS/Điện thoại.

## Cách hoạt động

App gọi API mà ứng dụng chính thức của SkyFi dùng:

```
GET https://bss-api.skyfi.pro/api/bss/app/get-current-package/{msisdn}
```

- `msisdn` là số thuê bao **bỏ số 0 đầu và mã 84**, ví dụ `+84 129 876 5432` → `1298765432`.
- Response JSON (rút gọn):

```json
{
  "code": 200,
  "result": [{
    "packageName": "12SMT4G30",
    "fromDate": "18/12/2026 20:01:33",
    "toDate": "17/01/2027 20:01:32",
    "remainData": "4096",
    "totalData": "4096",
    "remainVoice": "0",
    "totalVoice": "0",
    "remainSms": "0",
    "totalSms": "0",
    "is_main": 1
  }]
}
```

- `remainData` / `totalData` có đơn vị **MB** (4 GB = 4096).

> Lưu ý: đây là API nội bộ của app SkyFi, không có xác thực và có thể thay đổi bất cứ lúc nào.
> Đừng spam request — app đã giới hạn poll 30 phút/lần.

## Cấu trúc

```
app/src/main/java/com/khoinguyen/skyfidata/
├── MainActivity.kt            # Màn hình nhập số + hiển thị kết quả
├── data/
│   ├── Msisdn.kt              # Chuẩn hoá số thuê bao
│   ├── PackageInfo.kt         # Model dữ liệu gói
│   ├── Prefs.kt               # SharedPreferences
│   ├── SkyFiApi.kt            # Gọi API + parse JSON
│   └── SyncScheduler.kt       # WorkManager (định kỳ + 1 lần)
├── work/RefreshWorker.kt      # Worker cập nhật dữ liệu & widget
├── widget/SkyFiWidgetProvider.kt
├── notify/Notifier.kt         # Thông báo khi data thấp
└── util/Formatters.kt
```

## Build

Yêu cầu: JDK 17, Android SDK (platform 35, build-tools 35.0.0).

```bash
# Tạo local.properties trỏ tới SDK (hoặc mở bằng Android Studio)
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Hoặc mở trực tiếp trong Android Studio (Ladybug trở lên) và bấm Run.

## Cài & dùng

1. Cài APK lên máy.
2. Mở **SkyFi Data**, nhập số thuê bao (vd `1298765432` hoặc `+84 129 876 5432`), bấm **Kiểm tra ngay**.
3. Bấm **Thêm widget 1x1**, **Thêm widget 2x1** hoặc **Thêm widget 4x2** (hoặc giữ màn hình chính → Tiện ích → SkyFi Data).
4. Chạm widget 1x1 để làm mới ngay. Với widget 4x2: chạm `↻` để làm mới, chạm phần còn lại để mở app.

## Giấy phép

MIT