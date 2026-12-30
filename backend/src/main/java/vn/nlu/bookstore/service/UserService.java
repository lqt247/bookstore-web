package vn.nlu.bookstore.service;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.nlu.bookstore.dto.AuthDtos.UserDto;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.exception.ApiException;
import vn.nlu.bookstore.dto.UserDtos.*;
import vn.nlu.bookstore.entity.Address;
import vn.nlu.bookstore.repository.AddressRepository;

@Service
@Transactional
public class UserService {
    private final UserRepository users;
    private final AddressRepository addresses;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, AddressRepository addresses, PasswordEncoder encoder) {
        this.users = users; this.addresses = addresses; this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) { return UserDto.from(find(userId)); }

    public UserDto updateProfile(Long userId, UpdateProfileRequest req) {
        User u = find(userId);
        u.setFullName(req.name().trim());
        u.setPhone(req.phone());
        return UserDto.from(u);
    }

    public void changePassword(Long userId, ChangePasswordRequest req) {
        User u = find(userId);
        if (!encoder.matches(req.oldPassword(), u.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PASSWORD", "Mật khẩu hiện tại chưa đúng");
        }
        u.setPasswordHash(encoder.encode(req.newPassword()));
    }

    // ---------- Địa chỉ ----------

    @Transactional(readOnly = true)
    public List<AddressDto> listAddresses(Long userId) {
        return addresses.findByUserIdOrderByDefaultAddressDescIdAsc(userId).stream().map(AddressDto::from).toList();
    }

    public AddressDto createAddress(Long userId, AddressRequest req) {
        boolean first = addresses.findByUserIdOrderByDefaultAddressDescIdAsc(userId).isEmpty();
        boolean makeDefault = first || Boolean.TRUE.equals(req.isDefault());   // địa chỉ đầu tiên luôn là mặc định
        if (makeDefault) addresses.clearDefault(userId);
        Address a = new Address();
        a.setUserId(userId);
        a.setDefaultAddress(makeDefault);
        apply(a, req);
        return AddressDto.from(addresses.save(a));
    }

    public AddressDto updateAddress(Long userId, Long id, AddressRequest req) {
        Address a = findAddress(userId, id);
        if (Boolean.TRUE.equals(req.isDefault()) && !a.isDefaultAddress()) {
            addresses.clearDefault(userId);
            a = findAddress(userId, id);   // clearDefault làm sạch bộ nhớ đệm nên nạp lại
            a.setDefaultAddress(true);
        }
        apply(a, req);
        return AddressDto.from(a);
    }

    public void deleteAddress(Long userId, Long id) {
        Address a = findAddress(userId, id);
        boolean wasDefault = a.isDefaultAddress();
        addresses.delete(a);
        addresses.flush();
        if (wasDefault) {   // xóa địa chỉ mặc định thì chuyển mặc định sang địa chỉ còn lại đầu tiên
            addresses.findByUserIdOrderByDefaultAddressDescIdAsc(userId).stream().findFirst().ifPresent(n -> n.setDefaultAddress(true));
        }
    }

    private void apply(Address a, AddressRequest r) {
        a.setReceiverName(r.receiverName().trim());
        a.setPhone(r.phone());
        a.setLine1(r.line1().trim());
        a.setWard(r.ward());
        a.setDistrict(r.district());
        a.setCity(r.city().trim());
    }

    private Address findAddress(Long userId, Long id) {
        return addresses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Không tìm thấy địa chỉ"));
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
    }
}
