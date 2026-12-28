package in.gov.office.correspondence.controller;

import in.gov.office.correspondence.dto.AuthDtos.LoginRequest;
import in.gov.office.correspondence.dto.AuthDtos.LoginResponse;
import in.gov.office.correspondence.dto.AuthDtos.UserInfo;
import in.gov.office.correspondence.service.AuthService;
import in.gov.office.correspondence.service.SystemRegistryService;
import in.gov.office.correspondence.service.SystemRegistryService.RegionRecord;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@CrossOrigin(origins = "${APP_CORS_ORIGIN:http://localhost:5174}")
public class AuthController {
    private final AuthService authService;
    private final SystemRegistryService registry;

    public AuthController(AuthService authService, SystemRegistryService registry) {
        this.authService = authService;
        this.registry = registry;
    }

    @GetMapping("/regions")
    public List<RegionRecord> regions() {
        return registry.listRegions();
    }

    @GetMapping("/users")
    public List<UserInfo> users(@RequestParam(required = false) String regionId) {
        return authService.listLoginUsers(regionId);
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserInfo me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return authService.requireUser(authorization);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(authorization);
    }
}
