-- V2: dữ liệu mẫu khớp với src/data/books.js của frontend (12 sách, 6 danh mục).
-- Dữ liệu thật (Goodbooks-10k) sẽ nạp bằng script riêng ở tuần sau, không nhét vào đây.

INSERT INTO categories (id, name, slug) VALUES
  (1, 'Văn học', 'van-hoc'),
  (2, 'Kinh tế', 'kinh-te'),
  (3, 'Thiếu nhi', 'thieu-nhi'),
  (4, 'Kỹ năng sống', 'ky-nang-song'),
  (5, 'Công nghệ', 'cong-nghe'),
  (6, 'Ngoại ngữ', 'ngoai-ngu');

INSERT INTO books (id, title, author, category_id, description, price, old_price, stock, rating_avg, rating_count) VALUES
  (1, 'Nhà giả kim', 'Paulo Coelho', 1, 'Hành trình của chàng chăn cừu Santiago băng qua sa mạc để tìm kho báu, và những bài học về việc lắng nghe trái tim mình.', 79000, 95000, 24, 4.8, 33),
  (2, 'Sapiens', 'Yuval Noah Harari', 2, 'Lược sử loài người, từ những người săn bắt hái lượm đến xã hội hiện đại.', 189000, 230000, 4, 4.7, 46),
  (3, 'Đắc nhân tâm', 'Dale Carnegie', 4, 'Những nguyên tắc ứng xử giúp bạn được lòng người và xây dựng quan hệ bền vững.', 86000, 108000, 40, 4.6, 59),
  (4, 'Atomic Habits', 'James Clear', 4, 'Thay đổi nhỏ mỗi ngày tạo nên kết quả lớn: cách xây thói quen tốt và bỏ thói quen xấu.', 145000, 179000, 2, 4.8, 72),
  (5, 'Clean Code', 'Robert C. Martin', 5, 'Nghệ thuật viết mã sạch, dễ đọc và dễ bảo trì cho lập trình viên.', 320000, 399000, 3, 4.7, 85),
  (6, 'Dế Mèn phiêu lưu ký', 'Tô Hoài', 3, 'Cuộc phiêu lưu của chú dế mèn qua thế giới loài vật, tác phẩm kinh điển của văn học thiếu nhi Việt Nam.', 65000, 82000, 30, 4.5, 98),
  (7, 'Tôi thấy hoa vàng trên cỏ xanh', 'Nguyễn Nhật Ánh', 1, 'Tuổi thơ miền quê với những rung động đầu đời trong trẻo.', 98000, 125000, 18, 4.6, 111),
  (8, 'Cho tôi xin một vé đi tuổi thơ', 'Nguyễn Nhật Ánh', 3, 'Chuyến tàu trở về tuổi thơ, nơi mọi trò chơi đều là cả một thế giới.', 84000, 108000, 15, 4.5, 124),
  (9, 'Kinh tế học vỉa hè', 'Steven D. Levitt', 2, 'Dùng kinh tế học để giải thích những điều bất ngờ trong đời sống hằng ngày.', 120000, 150000, 0, 4.3, 137),
  (10, 'English Grammar in Use', 'Raymond Murphy', 6, 'Giáo trình ngữ pháp tiếng Anh với bài tập thực hành cho người học trung cấp.', 175000, 210000, 22, 4.7, 150),
  (11, 'Tuổi thơ dữ dội', 'Phùng Quán', 1, 'Câu chuyện về những thiếu niên trinh sát trong kháng chiến chống Pháp.', 110000, 135000, 9, 4.6, 163),
  (12, 'Học Python cơ bản', 'Nhiều tác giả', 5, 'Làm quen lập trình Python từ con số 0 với ví dụ ngắn và bài tập.', 135000, 160000, 12, 4.2, 176);
