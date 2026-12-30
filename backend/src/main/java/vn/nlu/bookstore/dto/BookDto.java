package vn.nlu.bookstore.dto;

import vn.nlu.bookstore.entity.Book;

/** Dạng JSON của một cuốn sách trả cho frontend. Đổi tên field ở đây = đổi hợp đồng API, phải báo frontend. */
public record BookDto(
        Long id,
        String title,
        String author,
        Long categoryId,
        String category,
        String categorySlug,
        int price,
        Integer oldPrice,
        double rating,
        int ratingCount,
        int stock,
        String coverUrl,
        String description,
        String publisher,
        Integer publishYear,
        Integer pages) {

    public static BookDto from(Book b) {
        return new BookDto(b.getId(), b.getTitle(), b.getAuthor(),
                b.getCategory().getId(), b.getCategory().getName(), b.getCategory().getSlug(),
                b.getPrice(), b.getOldPrice(), b.getRatingAvg().doubleValue(), b.getRatingCount(),
                b.getStock(), b.getCoverUrl(), b.getDescription(),
                b.getPublisher(), b.getPublishYear(), b.getPages());
    }
}
