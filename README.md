# Bóng Đá TV - Dự án Android TV Box (Android 7.0+)

Dự án ứng dụng xem bóng đá tối ưu cho **Android TV Box** và điều khiển từ xa (Remote D-Pad), hỗ trợ từ **Android 7.0 (API 24)** trở lên.

## Tính năng chính
- Tự động lấy danh sách trận đấu phân thành 3 mục: **Đang diễn ra**, **Sắp diễn ra**, **Lịch trình**.
- Tích hợp nút **Đổi tên miền** ngay trên màn hình Tivi phòng khi trang web đổi đuôi tên miền.
- Phát trực tiếp luồng video toàn màn hình bằng **Media3 ExoPlayer**, tự động kích hoạt nút Play và loại bỏ hoàn toàn khung bình luận chữ.

## Cách xuất file `.apk` tự động trên GitHub Actions
1. Giải nén toàn bộ file trong gói ZIP này (lưu ý giữ nguyên thư mục ẩn `.github/workflows/build-apk.yml`).
2. Đẩy toàn bộ mã nguồn lên một Repository trên GitHub của bạn.
3. Mở tab **Actions** trên GitHub -> bấm vào workflow **Build Android TV Box APK** -> chờ khoảng 2–3 phút để dấu tích xanh hiện lên -> kéo xuống mục **Artifacts** tải `BongDaTV-AndroidBox-APK` về giải nén lấy `app-debug.apk` cài vào TV Box.
