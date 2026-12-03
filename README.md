# ⚡ Tecymisut Lite — Ultra-Lightweight Android Music Player

Phiên bản riêng tối ưu **siêu cấp cho điện thoại Android siêu yếu** (RAM 1GB–2GB, máy đời cũ từ **Android 6.0 / API 23**, hỗ trợ cả chip **32-bit `armeabi-v7a`** lẫn **64-bit `arm64-v8a`**).

## Tải về ngay
- **Link APK trực tiếp (bản mới nhất):** https://github.com/LilCal1609/Tecymisut-Lite/releases/latest/download/Tecymisut-Lite.apk
- **Trang tải gọn nhẹ:** https://lilcal1609.github.io/Tecymisut-Lite/

## Đã cắt giảm & tối ưu gì cho máy siêu yếu?
| Hạng mục | Tecymisut bản đầy đủ | Tecymisut Lite |
|---|---|---|
| Hệ điều hành tối thiểu | Android 8.0 (API 26) | **Android 6.0 (API 23)** |
| Kiến trúc CPU | Chỉ 64-bit (`arm64-v8a`) | **32-bit (`armeabi-v7a`) + 64-bit (`arm64-v8a`)** |
| Engine giải mã YouTube | NewPipe + Rhino JS (~30 MB RAM) | **OkHttp thuần InnerTube ANDROID (~200ms, 0 MB Rhino)** |
| Bộ đệm ExoPlayer | Mặc định (~32 MB RAM, 2.5s start) | **Khoá trần 4 MB RAM, phát sau 500ms, tắt giải mã video** |
| Ảnh bìa (Coil) | ARGB_8888 đầy đủ | **RGB_565 (giảm 50% RAM ảnh), trần 8 MB RAM + nút ẩn ảnh 1GB RAM** |
| Hiệu ứng GPU | Liquid Glass, Blur, Vinyl 60fps Canvas | **OLED phẳng 0 Blur · 0 GPU overdraw · 0 vòng lặp 60fps** |
| Gói cài đặt riêng | `com.tecymisut.player` | **`com.tecymisut.lite`** (cài song song không đụng bản chính) |

## Tính năng cốt lõi giữ nguyên đầy đủ
- Phát nhạc trực tuyến YouTube Music (tìm kiếm, gợi ý gõ nhanh, đề xuất nhạc Việt) + quét nhạc offline trên máy (MP3/M4A/FLAC).
- Phát nền chuẩn `MediaSessionService` (màn hình khoá, thanh thông báo, nút tai nghe).
- Lời bài hát đồng bộ (LRCLIB), Hàng đợi, Hẹn giờ tắt nhạc, Chuyển bài mượt mờ dần 5 giây cuối.
- Playlist đầy đủ: tạo mới, **Thêm nhanh 1 chạm**, mở xem bài bên trong và **bỏ chọn bài (`✕`)**, phát khoá chặt trong playlist/yêu thích không nhảy bài ngoài.
- Tự động kiểm tra & cài đè cập nhật ngay trong app.
