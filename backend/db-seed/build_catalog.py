"""Tạo danh mục sách TIẾNG VIỆT dùng cho demo (khoảng 70 đầu sách phổ biến) và dữ liệu gợi ý sách tương tự.

Chạy (cần pip install scikit-learn scipy):  python db-seed/build_catalog.py
Sinh ra:
  db-seed/catalog_vi.sql           2 danh mục mới (Khoa học, Lịch sử) + các sách id từ 101
  db-seed/catalog_similarities.sql gợi ý sách tương tự cho TẤT CẢ sách (cả 12 sách mẫu id 1 đến 12)
Nạp sau khi backend đã chạy một lần (Flyway đã tạo bảng):
  docker compose exec -T mysql mysql -uroot -proot bookstore < db-seed/catalog_vi.sql
  docker compose exec -T mysql mysql -uroot -proot bookstore < db-seed/catalog_similarities.sql

TRUNG THỰC: tên sách và tác giả là thông tin xuất bản công khai; mô tả do mình viết ngắn gọn (không chép từ nhà xuất bản);
GIÁ và TỒN KHO là số tự đặt để demo (cố định theo id), không phải giá thị trường. Không có ảnh bìa (frontend vẽ bìa bằng CSS),
admin có thể cập nhật ảnh bìa sau trong màn Quản lý sách.
"""
import re
from pathlib import Path

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import linear_kernel

OUT = Path(__file__).parent
CAT = {"Văn học": 1, "Kinh tế": 2, "Thiếu nhi": 3, "Kỹ năng sống": 4, "Công nghệ": 5, "Ngoại ngữ": 6, "Khoa học": 7, "Lịch sử": 8}
NEW_CATS = [(7, "Khoa học", "khoa-hoc"), (8, "Lịch sử", "lich-su")]
PRICE = {"Văn học": (62, 135), "Kinh tế": (85, 195), "Thiếu nhi": (45, 125), "Kỹ năng sống": (75, 165),
         "Công nghệ": (210, 560), "Ngoại ngữ": (120, 420), "Khoa học": (95, 220), "Lịch sử": (110, 260)}

# 12 sách mẫu đã có sẵn trong V2 (id 1 đến 12), chỉ dùng để tính độ tương đồng
SEED = [
    (1, "Nhà giả kim", "Paulo Coelho", "Văn học", "Hành trình của chàng chăn cừu Santiago băng qua sa mạc để tìm kho báu, và những bài học về việc lắng nghe trái tim mình."),
    (2, "Sapiens", "Yuval Noah Harari", "Kinh tế", "Lược sử loài người, từ những người săn bắt hái lượm đến xã hội hiện đại."),
    (3, "Đắc nhân tâm", "Dale Carnegie", "Kỹ năng sống", "Những nguyên tắc ứng xử giúp bạn được lòng người và xây dựng quan hệ bền vững."),
    (4, "Atomic Habits", "James Clear", "Kỹ năng sống", "Thay đổi nhỏ mỗi ngày tạo nên kết quả lớn: cách xây thói quen tốt và bỏ thói quen xấu."),
    (5, "Clean Code", "Robert C. Martin", "Công nghệ", "Nghệ thuật viết mã sạch, dễ đọc và dễ bảo trì cho lập trình viên."),
    (6, "Dế Mèn phiêu lưu ký", "Tô Hoài", "Thiếu nhi", "Cuộc phiêu lưu của chú dế mèn qua thế giới loài vật, tác phẩm kinh điển của văn học thiếu nhi Việt Nam."),
    (7, "Tôi thấy hoa vàng trên cỏ xanh", "Nguyễn Nhật Ánh", "Văn học", "Tuổi thơ miền quê với những rung động đầu đời trong trẻo."),
    (8, "Cho tôi xin một vé đi tuổi thơ", "Nguyễn Nhật Ánh", "Thiếu nhi", "Chuyến tàu trở về tuổi thơ, nơi mọi trò chơi đều là cả một thế giới."),
    (9, "Kinh tế học vỉa hè", "Steven D. Levitt", "Kinh tế", "Dùng kinh tế học để giải thích những điều bất ngờ trong đời sống hằng ngày."),
    (10, "English Grammar in Use", "Raymond Murphy", "Ngoại ngữ", "Giáo trình ngữ pháp tiếng Anh với bài tập thực hành cho người học trung cấp."),
    (11, "Tuổi thơ dữ dội", "Phùng Quán", "Văn học", "Câu chuyện về những thiếu niên trinh sát trong kháng chiến chống Pháp."),
    (12, "Học Python cơ bản", "Nhiều tác giả", "Công nghệ", "Làm quen lập trình Python từ con số 0 với ví dụ ngắn và bài tập."),
]

NEW = [  # (tên, tác giả, danh mục, mô tả ngắn)
    # Văn học Việt Nam
    ("Số đỏ", "Vũ Trọng Phụng", "Văn học", "Tiểu thuyết trào phúng về xã hội thành thị thời Pháp thuộc qua cuộc đổi đời của Xuân Tóc Đỏ."),
    ("Tắt đèn", "Ngô Tất Tố", "Văn học", "Bức tranh nông thôn Việt Nam trước Cách mạng qua số phận chị Dậu giữa nạn sưu thuế."),
    ("Chí Phèo", "Nam Cao", "Văn học", "Truyện ngắn về người nông dân bị đẩy vào con đường tha hóa và khát khao được làm người lương thiện."),
    ("Lão Hạc", "Nam Cao", "Văn học", "Truyện ngắn cảm động về tình cha con và lòng tự trọng của một lão nông nghèo."),
    ("Truyện Kiều", "Nguyễn Du", "Văn học", "Truyện thơ bằng chữ Nôm kể về cuộc đời đầy sóng gió của nàng Kiều."),
    ("Mắt biếc", "Nguyễn Nhật Ánh", "Văn học", "Chuyện tình đơn phương của Ngạn dành cho Hà Lan, gắn với làng quê và tuổi học trò."),
    ("Kính vạn hoa", "Nguyễn Nhật Ánh", "Thiếu nhi", "Bộ truyện về ba cậu bạn nhỏ và những chuyện thường ngày ở tuổi học trò."),
    ("Nỗi buồn chiến tranh", "Bảo Ninh", "Văn học", "Tiểu thuyết về ký ức của người lính sau chiến tranh, đan xen quá khứ và hiện tại."),
    ("Vang bóng một thời", "Nguyễn Tuân", "Văn học", "Tập truyện về những thú chơi tao nhã và con người tài hoa của một thời đã qua."),
    ("Cánh đồng bất tận", "Nguyễn Ngọc Tư", "Văn học", "Truyện về chuyến đi vạc vờ của một gia đình trên những cánh đồng miền Tây."),
    ("Tôi là Bêtô", "Nguyễn Nhật Ánh", "Thiếu nhi", "Câu chuyện kể bằng giọng của một chú chó tinh nghịch và gắn bó với chủ."),
    # Văn học nước ngoài
    ("Ông già và biển cả", "Ernest Hemingway", "Văn học", "Cuộc đấu bền bỉ giữa lão ngư dân Santiago và con cá kiếm khổng lồ."),
    ("Những người khốn khổ", "Victor Hugo", "Văn học", "Sử thi về Jean Valjean và hành trình chuộc lỗi giữa nước Pháp thế kỷ 19."),
    ("Cuốn theo chiều gió", "Margaret Mitchell", "Văn học", "Chuyện tình và sinh tồn của Scarlett O'Hara trong thời nội chiến nước Mỹ."),
    ("Rừng Na Uy", "Haruki Murakami", "Văn học", "Tiểu thuyết về tuổi trẻ, mất mát và tình yêu của chàng sinh viên Toru ở Tokyo."),
    ("Tội ác và hình phạt", "Fyodor Dostoevsky", "Văn học", "Tiểu thuyết tâm lý về chàng sinh viên Raskolnikov và sự dằn vặt sau một tội ác."),
    ("Sherlock Holmes", "Arthur Conan Doyle", "Văn học", "Những vụ án nổi tiếng của thám tử Sherlock Holmes và bác sĩ Watson."),
    # Thiếu nhi
    ("Hoàng tử bé", "Antoine de Saint-Exupéry", "Thiếu nhi", "Chuyện cổ tích dành cho người lớn về cậu hoàng tử nhỏ đến từ một tiểu hành tinh."),
    ("Totto-chan bên cửa sổ", "Tetsuko Kuroyanagi", "Thiếu nhi", "Hồi ký về ngôi trường Tomoe đặc biệt và cô bé Totto-chan hiếu động."),
    ("Không gia đình", "Hector Malot", "Thiếu nhi", "Hành trình lưu lạc của cậu bé Remi cùng gánh xiếc rong và những người bạn."),
    ("Harry Potter và Hòn đá Phù thủy", "J.K. Rowling", "Thiếu nhi", "Cậu bé Harry khám phá thế giới phù thủy trong năm đầu tại trường Hogwarts."),
    ("Nhật ký chú bé nhút nhát", "Jeff Kinney", "Thiếu nhi", "Nhật ký hài hước của cậu học trò Greg về những rắc rối ở trường và ở nhà."),
    ("Alice ở xứ sở thần tiên", "Lewis Carroll", "Thiếu nhi", "Cuộc phiêu lưu kỳ lạ của cô bé Alice sau khi rơi xuống hang thỏ."),
    ("Những cuộc phiêu lưu của Tom Sawyer", "Mark Twain", "Thiếu nhi", "Chuyện nghịch ngợm và phiêu lưu của cậu bé Tom bên dòng sông Mississippi."),
    # Kinh tế
    ("Cha giàu cha nghèo", "Robert Kiyosaki", "Kinh tế", "So sánh hai cách nghĩ về tiền bạc để bàn về tài chính cá nhân và đầu tư."),
    ("Nghĩ giàu làm giàu", "Napoleon Hill", "Kinh tế", "Những nguyên tắc về tư duy và kỷ luật của người thành công, tổng hợp từ nhiều doanh nhân."),
    ("Từ tốt đến vĩ đại", "Jim Collins", "Kinh tế", "Nghiên cứu vì sao một số công ty bứt phá từ tốt lên vĩ đại và bền vững."),
    ("Khởi nghiệp tinh gọn", "Eric Ries", "Kinh tế", "Phương pháp xây dựng và thử nghiệm sản phẩm nhanh, ít tốn kém cho doanh nghiệp mới."),
    ("Tư duy nhanh và chậm", "Daniel Kahneman", "Kinh tế", "Hai hệ thống tư duy chi phối quyết định của con người và những thiên kiến thường gặp."),
    ("Người giàu có nhất thành Babylon", "George S. Clason", "Kinh tế", "Những bài học tiết kiệm và tích lũy tài sản kể qua các dụ ngôn cổ."),
    ("Nhà đầu tư thông minh", "Benjamin Graham", "Kinh tế", "Nguyên tắc đầu tư giá trị và quản lý rủi ro, kinh điển của giới đầu tư."),
    ("Marketing căn bản", "Philip Kotler", "Kinh tế", "Giáo trình các khái niệm nền tảng của marketing hiện đại."),
    ("Bí mật tư duy triệu phú", "T. Harv Eker", "Kinh tế", "Cách niềm tin về tiền bạc hình thành từ nhỏ và ảnh hưởng đến thu nhập."),
    ("Từ số không đến số một", "Peter Thiel", "Kinh tế", "Góc nhìn về việc tạo ra điều mới và xây dựng công ty khởi nghiệp khác biệt."),
    # Kỹ năng sống
    ("7 thói quen của người thành đạt", "Stephen R. Covey", "Kỹ năng sống", "Bảy thói quen giúp cá nhân hiệu quả hơn trong công việc và cuộc sống."),
    ("Quẳng gánh lo đi và vui sống", "Dale Carnegie", "Kỹ năng sống", "Các cách thực tế để giảm lo âu và sống bình tâm hơn."),
    ("Nghệ thuật tinh tế của việc đếch quan tâm", "Mark Manson", "Kỹ năng sống", "Lời khuyên thẳng thắn về việc chọn điều đáng bận tâm trong cuộc sống."),
    ("Sức mạnh của thói quen", "Charles Duhigg", "Kỹ năng sống", "Cơ chế hình thành thói quen ở cá nhân, tổ chức và cách thay đổi chúng."),
    ("Tuổi trẻ đáng giá bao nhiêu", "Rosie Nguyễn", "Kỹ năng sống", "Chia sẻ trải nghiệm học tập, làm việc và đi nhiều nơi của một người trẻ."),
    ("Dám bị ghét", "Kishimi Ichiro, Koga Fumitake", "Kỹ năng sống", "Đối thoại dựa trên tâm lý học Adler về tự do và hạnh phúc."),
    ("Deep Work", "Cal Newport", "Kỹ năng sống", "Cách rèn luyện sự tập trung sâu để làm việc hiệu quả giữa thời đại xao nhãng."),
    ("Tâm lý học về tiền", "Morgan Housel", "Kỹ năng sống", "Những câu chuyện cho thấy hành vi và cảm xúc ảnh hưởng đến quyết định tiền bạc."),
    # Công nghệ
    ("Effective Java", "Joshua Bloch", "Công nghệ", "Tập hợp thực hành tốt để viết mã Java rõ ràng, an toàn và hiệu quả."),
    ("Head First Java", "Kathy Sierra, Bert Bates", "Công nghệ", "Giáo trình Java trình bày trực quan, dễ tiếp cận cho người mới."),
    ("Design Patterns", "Erich Gamma và cộng sự", "Công nghệ", "Các mẫu thiết kế hướng đối tượng phổ biến và cách áp dụng."),
    ("The Pragmatic Programmer", "Andrew Hunt, David Thomas", "Công nghệ", "Lời khuyên thực tế để trở thành lập trình viên chuyên nghiệp."),
    ("Refactoring", "Martin Fowler", "Công nghệ", "Danh mục kỹ thuật cải thiện cấu trúc mã nguồn mà không đổi hành vi."),
    ("Introduction to Algorithms", "Thomas H. Cormen và cộng sự", "Công nghệ", "Giáo trình thuật toán và cấu trúc dữ liệu được dùng rộng rãi ở đại học."),
    ("Hands-On Machine Learning", "Aurélien Géron", "Công nghệ", "Hướng dẫn học máy thực hành với Scikit-Learn và các thư viện học sâu."),
    ("Python Crash Course", "Eric Matthes", "Công nghệ", "Nhập môn Python qua bài học và dự án nhỏ."),
    ("Spring in Action", "Craig Walls", "Công nghệ", "Hướng dẫn xây dựng ứng dụng Java với Spring và Spring Boot."),
    ("You Don't Know JS", "Kyle Simpson", "Công nghệ", "Loạt sách đào sâu cách JavaScript thật sự hoạt động."),
    ("Code Complete", "Steve McConnell", "Công nghệ", "Cẩm nang thực hành xây dựng phần mềm chất lượng."),
    # Ngoại ngữ
    ("Essential Grammar in Use", "Raymond Murphy", "Ngoại ngữ", "Giáo trình ngữ pháp tiếng Anh cơ bản kèm bài tập."),
    ("Oxford Advanced Learner's Dictionary", "Oxford University Press", "Ngoại ngữ", "Từ điển Anh-Anh dành cho người học nâng cao."),
    ("Minna no Nihongo", "3A Corporation", "Ngoại ngữ", "Giáo trình tiếng Nhật sơ cấp được dùng phổ biến."),
    ("Giáo trình Hán ngữ", "Dương Ký Châu", "Ngoại ngữ", "Bộ giáo trình tiếng Trung cho người mới bắt đầu."),
    ("Korean Grammar in Use", "Ahn Jean-myung, Lee Kyung-ah", "Ngoại ngữ", "Giải thích ngữ pháp tiếng Hàn kèm ví dụ và bài tập."),
    ("Cambridge IELTS", "Cambridge University Press", "Ngoại ngữ", "Bộ đề thi thử IELTS thực tế để luyện kỹ năng."),
    # Khoa học
    ("Lược sử thời gian", "Stephen Hawking", "Khoa học", "Giải thích vũ trụ, hố đen và thời gian cho bạn đọc phổ thông."),
    ("Nguồn gốc các loài", "Charles Darwin", "Khoa học", "Tác phẩm đặt nền móng cho thuyết tiến hóa bằng chọn lọc tự nhiên."),
    ("Súng, vi trùng và thép", "Jared Diamond", "Khoa học", "Lý giải sự khác biệt phát triển giữa các xã hội trong lịch sử loài người."),
    ("Cosmos", "Carl Sagan", "Khoa học", "Hành trình khám phá vũ trụ và vị trí của con người trong đó."),
    # Lịch sử
    ("Việt Nam sử lược", "Trần Trọng Kim", "Lịch sử", "Bộ sử viết bằng chữ quốc ngữ trình bày lịch sử Việt Nam từ thượng cổ."),
    ("Đại Việt sử ký toàn thư", "Ngô Sĩ Liên và các sử thần", "Lịch sử", "Bộ quốc sử chép lịch sử Đại Việt qua nhiều triều đại."),
    ("Homo Deus", "Yuval Noah Harari", "Lịch sử", "Suy đoán về tương lai loài người khi công nghệ và dữ liệu lên ngôi."),
    ("21 bài học cho thế kỷ 21", "Yuval Noah Harari", "Lịch sử", "Những vấn đề lớn của thế giới hôm nay: công nghệ, chính trị, ý nghĩa sống."),
]


def q(s):
    return "'" + s.replace("\\", "\\\\").replace("'", "''") + "'"


def h(i, salt):
    return (i * 2654435761 + salt * 40503) % 1000003


rows = []
for i, (title, author, cat, desc) in enumerate(NEW):
    bid = 101 + i
    lo, hi = PRICE[cat]
    price = (lo + h(bid, 1) % (hi - lo + 1)) * 1000
    old = round(price * (1.10 + h(bid, 2) % 21 / 100) / 1000) * 1000
    stock = 0 if h(bid, 3) % 100 < 4 else 1 + h(bid, 4) % 60
    rating = round(3.9 + h(bid, 5) % 11 / 10, 1)        # 3.9 đến 4.9, số tự đặt để demo
    rows.append((bid, title, author, CAT[cat], desc, price, old, stock, rating, 5 + h(bid, 6) % 95))

with open(OUT / "catalog_vi.sql", "w", encoding="utf-8") as f:
    f.write("-- Sinh bởi build_catalog.py. Giá, tồn kho, điểm là số tự đặt để demo.\nSET NAMES utf8mb4;\n")
    f.write("DELETE FROM books WHERE id >= 101;\n")
    f.write("INSERT IGNORE INTO categories (id, name, slug) VALUES\n" + ",\n".join(f"  ({i}, {q(n)}, {q(s)})" for i, n, s in NEW_CATS) + ";\n")
    f.write("INSERT INTO books (id, title, author, category_id, description, price, old_price, stock, rating_avg, rating_count) VALUES\n")
    f.write(",\n".join("  (" + ", ".join([str(r[0]), q(r[1]), q(r[2]), str(r[3]), q(r[4]), str(r[5]), str(r[6]), str(r[7]), str(r[8]), str(r[9])]) + ")" for r in rows) + ";\n")

# ---- Gợi ý sách tương tự: TF-IDF trên (danh mục x3, tác giả x2, tên, mô tả), độ tương đồng cosine ----
allb = [(b[0], b[1], b[2], b[3], b[4]) for b in SEED] + [(r[0], r[1], r[2], [k for k, v in CAT.items() if v == r[3]][0], r[4]) for r in rows]
slug = lambda s: re.sub(r"\W+", "_", s.lower())
docs = [" ".join([f"cat_{slug(c)}"] * 3 + [f"auth_{slug(a)}"] * 2 + [t, d]) for (_, t, a, c, d) in allb]
tfidf = TfidfVectorizer(sublinear_tf=True, ngram_range=(1, 2), min_df=1).fit_transform(docs)
sim = linear_kernel(tfidf)
pairs = []
for i, b in enumerate(allb):
    order = [j for j in sim[i].argsort()[::-1] if j != i][:8]
    pairs += [(b[0], allb[j][0], round(float(sim[i][j]), 4)) for j in order]
with open(OUT / "catalog_similarities.sql", "w", encoding="utf-8") as f:
    f.write("-- Gợi ý sách tương tự (content-based, tự tính): mỗi sách 8 sách gần nhất.\nDELETE FROM book_similarities WHERE book_id < 1001;\n")
    for s in range(0, len(pairs), 400):
        f.write("INSERT INTO book_similarities (book_id, similar_book_id, score) VALUES\n" + ",\n".join(f"  ({p[0]}, {p[1]}, {p[2]})" for p in pairs[s:s + 400]) + ";\n")
print(f"{len(rows)} sách mới, {len(pairs)} cặp gợi ý (tổng {len(allb)} sách)")
if __name__ == "__main__":
    names = {b[0]: b[1] for b in allb}
    for probe in (7, 5, 3, 102, 1):
        top = sorted([p for p in pairs if p[0] == probe], key=lambda p: -p[2])[:4]
        print(names[probe], "->", [names[p[1]] for p in top])
