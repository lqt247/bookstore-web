package vn.nlu.bookstore.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.nlu.bookstore.dto.ApiResponse;
import vn.nlu.bookstore.util.Times;
import vn.nlu.bookstore.dto.OrderDtos.*;
import vn.nlu.bookstore.entity.Voucher;
import vn.nlu.bookstore.service.VoucherService;

@RestController
@RequestMapping("/api/v1/admin/vouchers")
public class AdminVoucherController {
    private final VoucherService service;

    public AdminVoucherController(VoucherService service) { this.service = service; }

    @GetMapping
    public ApiResponse<List<VoucherDto>> list() { return ApiResponse.ok(service.listAll().stream().map(VoucherDto::from).toList()); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<VoucherDto> create(@Valid @RequestBody VoucherRequest req) {
        return ApiResponse.ok(VoucherDto.from(service.save(apply(new Voucher(), req))));
    }

    @PutMapping("/{id}")
    public ApiResponse<VoucherDto> update(@PathVariable Long id, @Valid @RequestBody VoucherRequest req) {
        return ApiResponse.ok(VoucherDto.from(service.save(apply(service.find(id), req))));
    }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { service.delete(id); }

    private static Voucher apply(Voucher v, VoucherRequest r) {
        v.setCode(r.code());
        v.setDescription(r.description());
        v.setDiscountType(r.discountType());
        v.setDiscountValue(r.discountValue());
        v.setMinOrder(r.minOrder());
        v.setMaxDiscount(r.maxDiscount());
        v.setUsageLimit(r.usageLimit());
        v.setStartsAt(Times.toUtc(r.startsAt()));
        v.setExpiresAt(Times.toUtc(r.expiresAt()));
        v.setActive(r.active() == null || r.active());
        return v;
    }
}
