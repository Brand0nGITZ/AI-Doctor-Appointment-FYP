package com.careLink.backend.auth;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) { this.service = service; }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody AuthRequests.Registration input) {
        return service.register(AuthService.bearer(authorization), input);
    }

    @GetMapping("/me")
    public Map<String, Object> profile(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return service.profile(AuthService.bearer(authorization));
    }

    @PatchMapping("/me")
    public Map<String, Object> update(@RequestHeader(value = "Authorization", required = false) String authorization,
                                      @Valid @RequestBody AuthRequests.ProfileUpdate input) {
        return service.updateProfile(AuthService.bearer(authorization), input);
    }

    @PatchMapping("/clinic")
    public Map<String, Object> updateClinic(@RequestHeader(value = "Authorization", required = false) String authorization,
                                           @Valid @RequestBody AuthRequests.ClinicUpdate input) {
        return service.updateClinic(AuthService.bearer(authorization), input);
    }

}
