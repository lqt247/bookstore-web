package vn.nlu.bookstore.dto;

import vn.nlu.bookstore.entity.Category;

public record CategoryDto(Long id, String name, String slug) {
    public static CategoryDto from(Category c) {
        return new CategoryDto(c.getId(), c.getName(), c.getSlug());
    }
}
