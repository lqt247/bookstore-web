package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.service.ChatService;

@RestController
@RequestMapping("/api/v1")
public class ChatController {
    public record ChatRequest(@NotBlank(message = "Vui lòng nhập câu hỏi") @Size(max = 500, message = "Câu hỏi tối đa 500 ký tự") String message) {}

    private final ChatService chat;

    public ChatController(ChatService chat) { this.chat = chat; }

    /** Công khai (khách chưa đăng nhập cũng hỏi được). POST /api/v1/chat {message} -> {intent, confidence, answer, books[]} */
    @PostMapping("/chat")
    public ApiResponse<Map<String, Object>> ask(@Valid @RequestBody ChatRequest req) {
        return ApiResponse.ok(chat.ask(req.message()));
    }
}
