package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.AuthUser;
import vn.nlu.bookstore.dto.BookDto;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.CartService.CartItemDto;
import vn.nlu.bookstore.service.CartService;
import vn.nlu.bookstore.service.FavoriteService;

/** Giỏ hàng và yêu thích của người dùng đang đăng nhập. */
@RestController
@RequestMapping("/api/v1")
public class ShopController {
    public record QuantityRequest(@Min(1) @Max(99) int quantity) {}

    private final CartService cart;
    private final FavoriteService favorites;

    public ShopController(CartService cart, FavoriteService favorites) { this.cart = cart; this.favorites = favorites; }

    @GetMapping("/cart")
    public ApiResponse<List<CartItemDto>> getCart(@AuthenticationPrincipal AuthUser me) { return ApiResponse.ok(cart.list(me.id())); }

    @PutMapping("/cart/items/{bookId}")
    public ApiResponse<List<CartItemDto>> setItem(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookId,
                                                  @Valid @RequestBody QuantityRequest req) {
        return ApiResponse.ok(cart.setQuantity(me.id(), bookId, req.quantity()));
    }

    @DeleteMapping("/cart/items/{bookId}")
    public ApiResponse<List<CartItemDto>> removeItem(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookId) {
        return ApiResponse.ok(cart.remove(me.id(), bookId));
    }

    @DeleteMapping("/cart") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearCart(@AuthenticationPrincipal AuthUser me) { cart.clear(me.id()); }

    @GetMapping("/favorites")
    public ApiResponse<List<BookDto>> favorites(@AuthenticationPrincipal AuthUser me) { return ApiResponse.ok(favorites.list(me.id())); }

    @PutMapping("/favorites/{bookId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addFavorite(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookId) { favorites.add(me.id(), bookId); }

    @DeleteMapping("/favorites/{bookId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFavorite(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookId) { favorites.remove(me.id(), bookId); }
}
