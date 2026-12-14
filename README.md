# English Through Video

**Học tiếng Anh qua video, từ ngữ cảnh đến ôn tập.**

Đồ án cuối kỳ · Nhóm 12 · NT118.R15 · Trường Đại học Công nghệ Thông tin, ĐHQG-HCM

[![English Through Video – bản xem trước 60 giây](Video/Introduction/Intro-Preview.webp)](Video/Introduction/Intro-EnglishThroughVideo.mp4)

[**▶ Xem video giới thiệu (MP4, 38 giây)**](Video/Introduction/Intro-EnglishThroughVideo.mp4) · [Slide thuyết trình](Document/english-through-video.pdf) · [Hướng dẫn chạy](#chạy-backend)

## Tính năng

| Màn hình | Người dùng có thể |
| --- | --- |
| **Thư viện video** | Khám phá bài học và lọc video theo chủ đề. |
| **Bài học** | Phát video, đọc transcript, tra nghĩa trong ngữ cảnh và lưu từ vào sổ cá nhân. |
| **Ôn tập** | Luyện từ vựng và ngữ pháp của từng bài bằng flashcard hoặc trắc nghiệm. Sổ từ cá nhân có lịch ôn riêng. |
| **Tiến độ** | Theo dõi các bước đã hoàn thành trong bài và số ngày học liên tiếp. |
| **Web-admin** | Xem thống kê hoạt động, quản lý thư viện video, tải tài nguyên và xuất bản bài học. |

## Kiến trúc

```mermaid
flowchart LR
    Android["Android · Java / Media3"] --> API["FastAPI"]
    Admin["Web-admin"] --> API
    API --> DB[("PostgreSQL")]
    API --> Blob["Azure Blob Storage"]
```

FastAPI cung cấp API cho Android và phục vụ trang quản trị. PostgreSQL lưu tài khoản, nội dung học và tiến độ. Azure Blob Storage lưu video, ảnh thu nhỏ và phụ đề.

## Cấu trúc nộp bài

```text
Document/            # Slide thuyết trình
Source_Code/
├── Front-end/       # Android
└── Back-end/        # FastAPI, web-admin và migration
Video/
├── Introduction/
├── Front-end/
├── Back-end/
└── Reproducibility/
Others/              # Cấu hình triển khai và phụ đề mẫu
```

Các cấu hình systemd và reverse proxy nằm trong [Others/Deployment](Others/Deployment).

## Chạy backend

Cần Python 3.11, một PostgreSQL dành cho thử nghiệm và tài khoản Azure Blob Storage để kiểm tra luồng phát hoặc tải lên video đầy đủ.

Từ thư mục gốc, chạy trong PowerShell:

```powershell
cd Source_Code/Back-end
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
Copy-Item .env.example .env
```

Điền URL kết nối database, JWT secret và cấu hình Blob Storage trong `.env`. Để đăng nhập web-admin, thêm email của tài khoản đã đăng ký vào `ADMIN_EMAILS`. Mẫu cấu hình tắt gửi email. Bài kiểm thử đăng ký và đặt lại mật khẩu qua OTP cần cấu hình gửi email riêng.

```powershell
.\.venv\Scripts\python.exe -m alembic upgrade head
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

- **Swagger** · `http://127.0.0.1:8000/docs`
- **Kết nối PostgreSQL** · `http://127.0.0.1:8000/health/db`
- **Web-admin** · `http://127.0.0.1:8000/web-admin/`

Migration tạo schema. Để demo thư viện trên database mới, vào web-admin tạo và xuất bản ít nhất một bài có video, thumbnail và phụ đề tiếng Anh tương ứng.

## Chạy Android

1. Mở **Source_Code/Front-end** bằng Android Studio. Dự án dùng Android SDK 37, JDK 25 cho Gradle và chạy trên thiết bị từ API 24.
2. Đặt `API_BASE_URL=https://your-api.example.com` trong Gradle properties. Dùng địa chỉ HTTPS của backend mà emulator hoặc điện thoại có thể truy cập, chỉ gồm tên miền và cổng nếu có.
3. Đồng bộ Gradle, chọn thiết bị rồi bấm **Run**.

Build APK, chạy unit test và lint từ thư mục Android:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

## Luồng demo

1. **Web-admin** · xem thống kê và danh sách người dùng, tạo bản nháp, tải tài nguyên và xuất bản video.
2. **Android** · mở bài đã xuất bản, phát video, tra một từ trong transcript và lưu vào sổ cá nhân.
3. **Ôn tập** · thử flashcard và trắc nghiệm của bài đang xem, sau đó kiểm tra tiến độ.
4. **Backend** · kiểm tra health endpoint và gọi API qua Swagger. Tái lập luồng trên database thử nghiệm và tài nguyên Blob có quyền sử dụng.

Giữ `.env`, khóa dịch vụ và dữ liệu đăng nhập ngoài Git.
