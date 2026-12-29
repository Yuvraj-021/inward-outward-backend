package in.gov.office.correspondence.service;

import in.gov.office.correspondence.dto.AuthDtos.LoginRequest;
import in.gov.office.correspondence.dto.AuthDtos.LoginResponse;
import in.gov.office.correspondence.dto.AuthDtos.UserInfo;
import in.gov.office.correspondence.service.SystemRegistryService.RegionRecord;
import in.gov.office.correspondence.service.SystemRegistryService.UserRecord;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final SystemRegistryService registry;
    private final Map<String, UserInfo> sessions = new ConcurrentHashMap<>();

    public AuthService(SystemRegistryService registry) {
        this.registry = registry;
    }

    public List<UserInfo> listLoginUsers(String regionId) {
        return registry.listUsers().stream()
            .filter(u -> "SUPER_ADMIN".equals(u.role) || regionId == null || regionId.isBlank() || regionId.equals(u.regionId))
            .map(u -> toUserInfo(u, regionId))
            .toList();
    }

    public LoginResponse login(LoginRequest request) {
        UserRecord account = registry.findUser(request.username())
            .filter(u -> u.password.equals(request.password()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "वापरकर्ता आयडी किंवा पासवर्ड चुकीचा आहे."));

        String effectiveRegionId = "SUPER_ADMIN".equals(account.role) && request.regionId() != null && !request.regionId().isBlank()
            ? request.regionId()
            : account.regionId;
        String subKaryasan = ("KARYASAN".equals(account.role) && request.subKaryasan() != null && !request.subKaryasan().isBlank())
            ? request.subKaryasan().trim()
            : null;
        UserInfo info = toUserInfo(account, effectiveRegionId, subKaryasan);
        String token = UUID.randomUUID().toString();
        sessions.put(token, info);
        return new LoginResponse(token, info);
    }

    public void logout(String authHeader) {
        extractToken(authHeader).ifPresent(sessions::remove);
    }

    public Optional<UserInfo> resolveOptionalUser(String authHeader) {
        return extractToken(authHeader).map(sessions::get);
    }

    public UserInfo requireUser(String authHeader) {
        return resolveOptionalUser(authHeader)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "कृपया पुन्हा लॉगिन करा."));
    }

    public UserInfo requireSuperAdmin(String authHeader) {
        UserInfo user = requireUser(authHeader);
        if (!"SUPER_ADMIN".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "ही सुविधा फक्त सुपर अॅडमिनसाठी उपलब्ध आहे.");
        }
        return user;
    }

    private UserInfo toUserInfo(UserRecord u, String overrideRegionId) {
        return toUserInfo(u, overrideRegionId, null);
    }

    private UserInfo toUserInfo(UserRecord u, String overrideRegionId, String subKaryasan) {
        RegionRecord region = registry.getRegionOrDefault(
            overrideRegionId != null && !overrideRegionId.isBlank() ? overrideRegionId : u.regionId
        );
        String displayName = (subKaryasan != null && !subKaryasan.isBlank()) ? subKaryasan : u.displayName;
        return new UserInfo(
            u.username,
            u.role,
            displayName,
            u.karyasan,
            region.id,
            region.regionName,
            region.officeName,
            region.activeYear,
            subKaryasan
        );
    }

    private Optional<String> extractToken(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return Optional.empty();
        }
        String trimmed = authHeader.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = trimmed.substring(7).trim();
            return token.isEmpty() ? Optional.empty() : Optional.of(token);
        }
        return Optional.of(trimmed);
    }
}
