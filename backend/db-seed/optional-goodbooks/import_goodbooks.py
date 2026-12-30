"""Nhập sách thật từ bộ Goodbooks-10k (GitHub: zygmuntz/goodbooks-10k) vào MySQL, kèm bảng độ tương đồng cho gợi ý.

Chạy (cần: pip install pandas scikit-learn):
    python db-seed/import_goodbooks.py [--n 400] [--cache db-seed/cache]
Sinh ra hai file SQL:
    db-seed/goodbooks_seed.sql         danh mục mới + N sách (id từ 1001)
    db-seed/goodbooks_similarities.sql độ tương đồng giữa các sách (dữ liệu cho GET /books/{id}/similar)
Nạp vào MySQL SAU KHI backend đã chạy một lần (để Flyway tạo bảng):
    docker compose exec -T mysql mysql -uroot -proot bookstore < db-seed/goodbooks_seed.sql
    docker compose exec -T mysql mysql -uroot -proot bookstore < db-seed/goodbooks_similarities.sql
Chạy lại thoải mái: file tự xóa các sách id >= 1001 trước khi chèn lại.

LƯU Ý TRUNG THỰC (ghi vào báo cáo):
  - Tên sách, tác giả, năm, điểm Goodreads, số lượt đánh giá, ảnh bìa là dữ liệu thật của Goodbooks-10k.
  - GIÁ BÁN, GIÁ GỐC, TỒN KHO không có trong bộ dữ liệu: script sinh số giả lập (cố định theo id) để demo.
  - Bộ dữ liệu không có mô tả sách: mô tả được ghép từ thông tin có thật (tác giả, năm, điểm, lượt đánh giá).
  - Ảnh bìa trỏ thẳng về Goodreads; khi triển khai thật nên tải về và đưa lên kho ảnh của shop (Cloudflare R2).
  - Danh mục suy ra từ nhãn (tag) người đọc gắn, nên chỉ là ước lượng.
"""
import argparse
import re
import urllib.request
from pathlib import Path

import pandas as pd
from sklearn.feature_extraction.text import TfidfTransformer
from sklearn.metrics.pairwise import linear_kernel
from scipy.sparse import csr_matrix

RAW = "https://raw.githubusercontent.com/zygmuntz/goodbooks-10k/master/"
ID_BASE = 1001                      # id sách nhập từ Goodbooks, tránh trùng 12 sách mẫu (1 đến 12)
FIRST_NEW_CATEGORY_ID = 7           # danh mục 1 đến 6 đã có trong V2

# Danh mục mới (id từ 7) và tag nào thì thuộc danh mục nào. Duyệt tag theo độ phổ biến của từng sách, gặp tag khớp trước thì lấy.
NEW_CATEGORIES = [("Giả tưởng", "gia-tuong"), ("Trinh thám", "trinh-tham"), ("Lãng mạn", "lang-man"),
                  ("Khoa học", "khoa-hoc"), ("Lịch sử", "lich-su")]
TAG_TO_CATEGORY = {
    "fantasy": "Giả tưởng", "science-fiction": "Giả tưởng", "sci-fi": "Giả tưởng", "urban-fantasy": "Giả tưởng", "dystopian": "Giả tưởng", "dystopia": "Giả tưởng",
    "mystery": "Trinh thám", "thriller": "Trinh thám", "crime": "Trinh thám", "horror": "Trinh thám",
    "romance": "Lãng mạn", "chick-lit": "Lãng mạn", "paranormal-romance": "Lãng mạn",
    "science": "Khoa học", "popular-science": "Khoa học",
    "history": "Lịch sử", "historical": "Lịch sử", "historical-fiction": "Lịch sử", "biography": "Lịch sử", "memoir": "Lịch sử",
    "childrens": "Thiếu nhi", "children": "Thiếu nhi", "children-s": "Thiếu nhi", "picture-books": "Thiếu nhi", "middle-grade": "Thiếu nhi",
    "self-help": "Kỹ năng sống", "psychology": "Kỹ năng sống", "personal-development": "Kỹ năng sống",
    "business": "Kinh tế", "economics": "Kinh tế",
    "classics": "Văn học", "classic": "Văn học", "literature": "Văn học", "fiction": "Văn học",
}
JUNK_TAGS = {"to-read", "currently-reading", "favorites", "favourites", "books-i-own", "owned", "owned-books", "default", "kindle", "library",
             "audiobook", "audiobooks", "audio", "ebook", "ebooks", "to-buy", "my-books", "i-own", "series", "book-club", "adult", "read-in-2015",
             "read-in-2014", "read-in-2016", "wish-list", "wishlist", "all-time-favorites", "re-read", "borrowed", "e-book", "own"}


def fetch(cache: Path, name: str) -> Path:
    cache.mkdir(parents=True, exist_ok=True)
    p = cache / name
    if not p.exists():
        print("Đang tải", name, "...")
        urllib.request.urlretrieve(RAW + name, p)
    return p


def sql(s) -> str:
    return "NULL" if s is None else "'" + str(s).replace("\\", "\\\\").replace("'", "''") + "'"


def fake_stat(book_id: int, lo: int, hi: int, salt: int) -> int:
    """Số giả lập nhưng cố định theo id (chạy lại cho cùng kết quả)."""
    return lo + ((book_id * 2654435761 + salt * 40503) % (hi - lo + 1))


def clean_title(t: str) -> str:
    return re.sub(r"\s*\([^)]*#\d+[^)]*\)\s*$", "", str(t)).strip()   # bỏ "(The Hunger Games, #1)"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--n", type=int, default=400)
    ap.add_argument("--cache", default="db-seed/cache")
    ap.add_argument("--out", default="db-seed")
    a = ap.parse_args()
    cache, out = Path(a.cache), Path(a.out)

    books = pd.read_csv(fetch(cache, "books.csv"))
    tags = pd.read_csv(fetch(cache, "tags.csv")).set_index("tag_id")["tag_name"]
    book_tags = pd.read_csv(fetch(cache, "book_tags.csv"))

    books = books[books["language_code"].isin(["eng", "en-US", "en-GB", "en-CA"]) & ~books["image_url"].str.contains("nophoto", na=False)]
    books = books.sort_values("ratings_count", ascending=False).head(a.n).reset_index(drop=True)
    gids = set(books["goodreads_book_id"])
    bt = book_tags[book_tags["goodreads_book_id"].isin(gids)].copy()
    bt["tag"] = bt["tag_id"].map(tags)
    bt = bt[~bt["tag"].isin(JUNK_TAGS)].sort_values(["goodreads_book_id", "count"], ascending=[True, False])

    cat_ids = {"Văn học": 1, "Kinh tế": 2, "Thiếu nhi": 3, "Kỹ năng sống": 4, "Công nghệ": 5, "Ngoại ngữ": 6}
    for i, (name, _) in enumerate(NEW_CATEGORIES):
        cat_ids[name] = FIRST_NEW_CATEGORY_ID + i

    def category_of(gid: int) -> int:
        for tag in bt[bt["goodreads_book_id"] == gid]["tag"].head(25):
            if tag in TAG_TO_CATEGORY:
                return cat_ids[TAG_TO_CATEGORY[tag]]
        return cat_ids["Văn học"]

    rows = []
    for i, r in books.iterrows():
        bid = ID_BASE + i
        author = ", ".join(str(r["authors"]).split(", ")[:2])
        year = int(r["original_publication_year"]) if pd.notna(r["original_publication_year"]) else None
        title = clean_title(r["title"])[:255]
        rating = round(min(float(r["average_rating"]), 5.0), 1)
        n_rate = int(r["work_ratings_count"])
        desc = f"{title} của {author}" + (f", xuất bản năm {year}" if year else "") + f". Điểm {rating}/5 từ {n_rate:,} lượt đánh giá trên Goodreads.".replace(",", ".")
        price = fake_stat(bid, 69, 289, 1) * 1000
        old = round(price * (1.12 + fake_stat(bid, 0, 20, 2) / 100) / 1000) * 1000
        stock = 0 if fake_stat(bid, 0, 99, 3) < 4 else fake_stat(bid, 1, 60, 4)   # khoảng 4% hết hàng
        rows.append((bid, title, author[:255], category_of(r["goodreads_book_id"]), desc, price, old, stock, r["image_url"], rating, n_rate))

    with open(out / "goodbooks_seed.sql", "w", encoding="utf-8") as f:
        f.write("-- Sinh bởi import_goodbooks.py. Giá và tồn kho là số GIẢ LẬP.\nSET NAMES utf8mb4;\n")
        f.write(f"DELETE FROM books WHERE id >= {ID_BASE};\n")
        f.write("INSERT IGNORE INTO categories (id, name, slug) VALUES\n" +
                ",\n".join(f"  ({FIRST_NEW_CATEGORY_ID + i}, {sql(n)}, {sql(s)})" for i, (n, s) in enumerate(NEW_CATEGORIES)) + ";\n")
        for start in range(0, len(rows), 100):
            f.write("INSERT INTO books (id, title, author, category_id, description, price, old_price, stock, cover_url, rating_avg, rating_count) VALUES\n")
            f.write(",\n".join("  (" + ", ".join([str(r[0]), sql(r[1]), sql(r[2]), str(r[3]), sql(r[4]), str(r[5]), str(r[6]), str(r[7]), sql(r[8]), str(r[9]), str(r[10])]) + ")"
                               for r in rows[start:start + 100]) + ";\n")

    # ---- Độ tương đồng nội dung: vector nhãn của mỗi sách, TF-IDF rồi cosine ----
    top = bt.groupby("goodreads_book_id").head(40)
    vocab = {t: i for i, t in enumerate(sorted(top["tag"].unique()))}
    idx = {g: i for i, g in enumerate(books["goodreads_book_id"])}
    m = csr_matrix(([float(c) for c in top["count"]],
                    ([idx[g] for g in top["goodreads_book_id"]], [vocab[t] for t in top["tag"]])), shape=(len(books), len(vocab)))
    tfidf = TfidfTransformer(sublinear_tf=True).fit_transform(m)
    sim = linear_kernel(tfidf)
    pairs = []
    for i in range(len(books)):
        order = [j for j in sim[i].argsort()[::-1] if j != i][:8]
        pairs += [(ID_BASE + i, ID_BASE + j, round(float(sim[i][j]), 4)) for j in order]
    with open(out / "goodbooks_similarities.sql", "w", encoding="utf-8") as f:
        f.write(f"-- Gợi ý sách tương tự (content-based): mỗi sách 8 sách gần nhất theo nhãn người đọc.\nDELETE FROM book_similarities WHERE book_id >= {ID_BASE};\n")
        for start in range(0, len(pairs), 400):
            f.write("INSERT INTO book_similarities (book_id, similar_book_id, score) VALUES\n" +
                    ",\n".join(f"  ({p[0]}, {p[1]}, {p[2]})" for p in pairs[start:start + 400]) + ";\n")
    print(f"Đã ghi {len(rows)} sách, {len(pairs)} cặp tương đồng vào {out}/")


if __name__ == "__main__":
    main()
