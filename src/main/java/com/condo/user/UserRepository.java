package com.condo.user;

import com.condo.common.ScopedRepository;
import java.util.Optional;

public interface UserRepository extends ScopedRepository<AppUser> {
    Optional<AppUser> findByEmailIgnoreCase(String email);
}
