# English Through Video

Ứng dụng Android hỗ trợ học tiếng Anh qua video, kết hợp phụ đề, tra cứu từ vựng, flashcard và theo dõi tiến độ. Dự án gồm ứng dụng dành cho người học, API FastAPI và trang web quản trị nội dung.

## Chức năng chính

- **Android:** xem video, theo dõi phụ đề, chọn từ để tra cứu và lưu vào từ điển, ôn tập bằng flashcard, xem tiến độ học và làm quiz.
- **Web quản trị:** xem thống kê và danh sách người dùng, quản lý video, nội dung và từ vựng theo quyền được cấp.
- **Backend:** cung cấp API đăng nhập và các chức năng học tập, kết nối PostgreSQL, Azure Blob Storage và các dịch vụ cấu hình bổ sung.

## Cấu trúc mã nguồn

```text
Document/          # Slide thuyết trình
Source_Code/
├── Front-end/     # Android
└── Back-end/      # FastAPI
Video/
├── Introduction/
├── Front-end/
├── Back-end/
└── Reproducibility/
Others/            # Cấu hình triển khai và thông tin liên quan
```

Các thư mục Document và Video hiện mới có hướng dẫn, chưa có file PPT hoặc video demo.

Bản mã được sắp xếp để nộp nằm trong [`Source_Code`](Source_Code/). Mở `Source_Code/Front-end` bằng Android Studio.

## Yêu cầu

- Android Studio, Android SDK API 37 và thiết bị Android API 24 trở lên hoặc emulator tương ứng.
- JDK 25 cho Gradle daemon theo cấu hình dự án; Android Studio có thể tải toolchain cần thiết.
- Python 3.11, PostgreSQL và Azure Blob Storage để chạy backend đầy đủ.
- URL backend HTTPS mà thiết bị Android có thể truy cập.

## Chạy backend trên Windows

Mở PowerShell tại thư mục repository:

```powershell
cd Source_Code/Back-end
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
# Chuyển requirements sang UTF-8 vì tệp trong dự án dùng UTF-16.
python -c "from pathlib import Path; p=Path('requirements.txt'); b=p.read_bytes(); Path('requirements.utf8.tmp').write_text(b.decode('utf-16' if b.startswith((b'\xff\xfe', b'\xfe\xff')) else 'utf-8-sig'), encoding='utf-8')"
python -m pip install -r requirements.utf8.tmp
Remove-Item requirements.utf8.tmp
```

Tạo tệp `.env` trong `Source_Code/Back-end` với thông tin của môi trường của bạn:

```dotenv
APP_ENVIRONMENT=development
DATABASE_URL=postgresql://USER:PASSWORD@HOST:5432/DATABASE
DIRECT_DATABASE_URL=postgresql://USER:PASSWORD@HOST:5432/DATABASE
JWT_SECRET_KEY=replace-with-a-random-secret
AZURE_STORAGE_ACCOUNT_NAME=your-storage-account
AZURE_STORAGE_ACCOUNT_KEY=your-storage-key
AZURE_STORAGE_CONTAINER_VIDEOS=videos
AZURE_STORAGE_CONTAINER_THUMBNAILS=thumbnails
AZURE_STORAGE_CONTAINER_SUBTITLES=subtitles
ADMIN_EMAILS=admin@example.com
EMAIL_DELIVERY_MODE=disabled
```

Thay tất cả giá trị mẫu bằng thông tin hợp lệ. `DIRECT_DATABASE_URL` được Alembic sử dụng; tài khoản trong `ADMIN_EMAILS` phải được đăng ký trong ứng dụng và khớp email để truy cập quản trị. Nếu cần email OTP hoặc Azure Translator, cấu hình thêm SMTP và các biến `AZURE_TRANSLATOR_KEY`, `AZURE_TRANSLATOR_ENDPOINT` theo `app/core/config.py`. Không đưa `.env` hoặc khóa lên GitHub.

Sau khi chuẩn bị cơ sở dữ liệu thử nghiệm và kiểm tra migration phù hợp với trạng thái cơ sở dữ liệu:

```powershell
python -m alembic upgrade head
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

- API documentation: `http://127.0.0.1:8000/docs`
- Kiểm tra API: `http://127.0.0.1:8000/health`
- Kiểm tra kết nối database: `http://127.0.0.1:8000/health/db`
- Web quản trị: `http://127.0.0.1:8000/web-admin/`

Các lệnh migration làm thay đổi schema của database đã cấu hình; dùng database thử nghiệm khi tái lập và sao lưu trước khi thao tác với dữ liệu thật. Database trống cần có dữ liệu video, phụ đề và tài nguyên Blob phù hợp để demo đầy đủ.

## Chạy ứng dụng Android

1. Trong Android Studio, chọn **Open** và mở `Source_Code/Front-end`.
2. Cài Android SDK được yêu cầu, chờ Gradle đồng bộ. Kiểm tra Gradle JDK nếu gặp lỗi đồng bộ.
3. Trong `gradle.properties`, đặt `API_BASE_URL=https://your-backend.example.com` thành địa chỉ backend HTTPS có thể truy cập từ điện thoại. Giá trị phải là origin, không kèm đường dẫn. Không đặt API key vào ứng dụng.
4. Chọn emulator hoặc thiết bị thật đã bật USB debugging, sau đó bấm **Run**.
5. Đăng ký hoặc đăng nhập; tài khoản có email nằm trong `ADMIN_EMAILS` có thể đăng nhập web quản trị bằng chính mật khẩu tài khoản đó.

> Backend chạy trên `127.0.0.1` của máy tính không tự truy cập được từ điện thoại. Bản Android hiện yêu cầu URL HTTPS; cần cung cấp endpoint HTTPS phù hợp cho thiết bị.

## Kiểm thử

Tại `Source_Code/Front-end` trong PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Tại `Source_Code/Back-end`, sau khi cài thêm công cụ kiểm thử và cấu hình môi trường:

```powershell
python -m pip install pytest pytest-cov httpx
python -m pytest tests -q
```

Một số bài kiểm thử cần PostgreSQL hoặc fixture riêng và có thể bị bỏ qua khi chưa cấu hình. Lint được cấu hình không làm thất bại build khi có cảnh báo; xem báo cáo trong `app/build/reports/`. Kiểm thử đơn vị không thay thế demo trên thiết bị thật và kiểm tra kết nối dịch vụ.

## Lưu ý khi tái lập

Mã nguồn không bao gồm mật khẩu, khóa Azure, dữ liệu cơ sở dữ liệu hay nội dung video. Để tái lập đầy đủ cần cung cấp môi trường riêng, dữ liệu và các tài nguyên có quyền sử dụng. Không dùng trực tiếp database production để thử migration hoặc kiểm thử xóa/sửa dữ liệu.
