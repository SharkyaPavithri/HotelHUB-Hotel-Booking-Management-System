package com.hotelhub.repository;

import com.hotelhub.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    Optional<UserAccount> findByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    List<UserAccount> findByRoleRoleNameOrderByFullNameAsc(String roleName);
    List<UserAccount> findByRoleRoleNameNotOrderByFullNameAsc(String roleName);
}
