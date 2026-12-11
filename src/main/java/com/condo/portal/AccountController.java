package com.condo.portal;

import com.condo.portal.PortalDtos.PasswordChange;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService service;
    public AccountController(AccountService service) { this.service = service; }

    @PostMapping("/password")
    public void changePassword(@Valid @RequestBody PasswordChange r) { service.changePassword(r.currentPassword(), r.newPassword()); }
}
