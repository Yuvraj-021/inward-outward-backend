package in.gov.office.correspondence.controller;

import in.gov.office.correspondence.dto.AuthDtos.CreateRegionRequest;
import in.gov.office.correspondence.dto.AuthDtos.CreateUserRequest;
import in.gov.office.correspondence.dto.AuthDtos.CreateYearRequest;
import in.gov.office.correspondence.service.AuthService;
import in.gov.office.correspondence.service.LetterService;
import in.gov.office.correspondence.service.SystemRegistryService;
import in.gov.office.correspondence.service.SystemRegistryService.RegionRecord;
import in.gov.office.correspondence.service.SystemRegistryService.UserRecord;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@CrossOrigin(origins = "${APP_CORS_ORIGIN:http://localhost:5174}")
public class SuperAdminController {
    private final AuthService authService;
    private final SystemRegistryService registry;
    private final LetterService letterService;

    public SuperAdminController(
        AuthService authService,
        SystemRegistryService registry,
        LetterService letterService
    ) {
        this.authService = authService;
        this.registry = registry;
        this.letterService = letterService;
    }

    @GetMapping("/regions")
    public List<RegionRecord> regions(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.listRegions();
    }

    @PostMapping("/regions")
    public RegionRecord createRegion(
        @Valid @RequestBody CreateRegionRequest request,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.createRegion(request.officeName(), request.regionName(), request.year());
    }

    @PostMapping("/years")
    public RegionRecord createYear(
        @Valid @RequestBody CreateYearRequest request,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.addYear(request.regionId(), request.year(), request.setActive());
    }

    @PostMapping("/regions/{regionId}/activate-year/{year}")
    public RegionRecord activateYear(
        @PathVariable String regionId,
        @PathVariable int year,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.activateYear(regionId, year);
    }

    @GetMapping("/users")
    public List<UserRecord> users(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.listUsers();
    }

    @PostMapping("/users")
    public UserRecord upsertUser(
        @Valid @RequestBody CreateUserRequest request,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return registry.upsertUser(
            request.username(),
            request.password(),
            request.role(),
            request.displayName(),
            request.karyasan(),
            request.regionId()
        );
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return letterService.adminSummary();
    }

    @GetMapping("/backup")
    public Map<String, Object> backup(
        @RequestParam(defaultValue = "MONTHLY") String period,
        @RequestParam(required = false) String regionId,
        @RequestParam(required = false) Integer year,
        @RequestParam(required = false) Integer month,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        authService.requireSuperAdmin(authorization);
        return letterService.backupData(period, regionId, year, month);
    }
}
