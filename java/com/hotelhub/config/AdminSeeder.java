package com.hotelhub.config;

import com.hotelhub.common.Roles;
import com.hotelhub.model.Role;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.RoleRepository;
import com.hotelhub.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;
    private final String username;
    private final String password;
    private final String email;
    private final String deskUsername;
    private final String deskPassword;
    private final String deskEmail;

    public AdminSeeder(
            UserAccountRepository users,
            RoleRepository roles,
            PasswordEncoder passwords,
            @Value("${hotelhub.admin.username:admin}") String username,
            @Value("${hotelhub.admin.password:}") String password,
            @Value("${hotelhub.admin.email:admin@hotelhub.local}") String email,
            @Value("${hotelhub.desk.username:desk}") String deskUsername,
            @Value("${hotelhub.desk.password:}") String deskPassword,
            @Value("${hotelhub.desk.email:desk@hotelhub.local}") String deskEmail) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.username = username;
        this.password = password;
        this.email = email;
        this.deskUsername = deskUsername;
        this.deskPassword = deskPassword;
        this.deskEmail = deskEmail;
    }

    @Override
    @Transactional
    public void run(String... args) {
        boolean needAdmin = users.findByRoleRoleNameOrderByFullNameAsc(Roles.ADMINISTRATOR).isEmpty()
                && users.findByUsernameIgnoreCase(username).isEmpty();
        if (needAdmin && (password == null || password.isBlank())) {
            log.warn("No administrator account exists. Set HOTELHUB_ADMIN_PASSWORD to seed one.");
        } else if (needAdmin) {
            Role role = roles.findByRoleName(Roles.ADMINISTRATOR)
                    .orElseThrow(() -> new IllegalStateException("Administrator role is missing. Load hotelhub.sql first."));
            UserAccount admin = new UserAccount();
            admin.setRole(role);
            admin.setFullName("Hotel Administrator");
            admin.setEmail(email);
            admin.setUsername(username);
            admin.setPhone("0112345678");
            admin.setPasswordHash(passwords.encode(password));
            admin.setAccountStatus("Active");
            users.save(admin);
            log.info("Created administrator account {}", username);
        }
        boolean needDesk = users.findByRoleRoleNameOrderByFullNameAsc(Roles.RECEPTION).isEmpty()
                && users.findByUsernameIgnoreCase(deskUsername).isEmpty();
        if (needDesk && (deskPassword == null || deskPassword.isBlank())) {
            log.warn("No front-desk account exists. Set HOTELHUB_DESK_PASSWORD to seed one.");
        } else if (needDesk) {
            Role role = roles.findByRoleName(Roles.RECEPTION)
                    .orElseThrow(() -> new IllegalStateException("Reception role is missing. Load hotelhub.sql first."));
            UserAccount desk = new UserAccount();
            desk.setRole(role);
            desk.setFullName("Front desk");
            desk.setEmail(deskEmail);
            desk.setUsername(deskUsername);
            desk.setPhone("0741152614");
            desk.setPasswordHash(passwords.encode(deskPassword));
            desk.setAccountStatus("Active");
            users.save(desk);
            log.info("Created reception account {}", deskUsername);
        }
    }
}
