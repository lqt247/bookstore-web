package vn.nlu.bookstore.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import vn.nlu.bookstore.entity.User;
import vn.nlu.bookstore.enums.Role;
import vn.nlu.bookstore.repository.UserRepository;
import vn.nlu.bookstore.service.AuthService;

/** Lần chạy đầu, nếu chưa có admin nào thì tạo một tài khoản admin (thông tin ở application.yml, nên đổi khi triển khai). */
@Component
public class AdminSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder,
                       @Value("${app.admin.email}") String email, @Value("${app.admin.password}") String password) {
        this.users = users; this.encoder = encoder; this.email = email; this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) return;
        User admin = new User();
        admin.setEmail(AuthService.normalize(email));
        admin.setFullName("Quản trị viên");
        admin.setPasswordHash(encoder.encode(password));
        admin.setRole(Role.ADMIN);
        admin.setEmailVerified(true);
        users.save(admin);
        log.info("Đã tạo tài khoản admin: {}", admin.getEmail());
    }
}
