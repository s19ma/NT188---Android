# English Through Video

Ứng dụng Android học tiếng Anh qua video và phụ đề. Đồ án Nhóm 12 môn NT118.R15 tại UIT. Người học có thể xem video, tra nghĩa từ trong câu, lưu từ mới và ôn lại bằng flashcard hoặc quiz.

## Tính năng

- Phát video kèm phụ đề đồng bộ thời gian và tua lại câu đang học.
- Tra và lưu từ cùng ngữ cảnh, ôn flashcard theo lịch và theo dõi tiến độ.
- Quản trị viên quản lý thư viện video, nhập phụ đề SRT và cập nhật trạng thái xuất bản.

## Kiến trúc

| Thành phần | Vai trò |
| --- | --- |
| [Android](DoAn) | Giao diện học tập, trình phát Media3, phụ đề và điều hướng bài học |
| [Backend](backend) | FastAPI cung cấp REST API cho ứng dụng |
| PostgreSQL | Lưu tài khoản, dữ liệu bài học, từ vựng và tiến độ |
| Azure Blob Storage | Lưu tệp video và cung cấp đường dẫn phát |

Mở thư mục `DoAn/` trong Android Studio để xem mã ứng dụng. Các thư viện Python của API được khai báo trong [backend/requirements.txt](backend/requirements.txt). Môi trường chạy đầy đủ cần cấu hình cơ sở dữ liệu, API và lưu trữ cho từng bản triển khai.

[Xem slide đồ án (PDF)](docs/english-through-video.pdf)
