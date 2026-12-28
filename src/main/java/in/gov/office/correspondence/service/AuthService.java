package in.gov.office.correspondence.service;

import in.gov.office.correspondence.dto.AuthDtos.LoginRequest;
import in.gov.office.correspondence.dto.AuthDtos.LoginResponse;
import in.gov.office.correspondence.dto.AuthDtos.UserInfo;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private record Account(String username, String password, String role, String displayName, String karyasan) {
        UserInfo toUserInfo() {
            return new UserInfo(username, role, displayName, karyasan);
        }
    }

    private static final List<Account> ACCOUNTS = List.of(
        new Account("inward", "inward", "INWARD", "आवक विभाग", null),
        new Account("outward", "outward", "OUTWARD", "जावक विभाग", null),
        new Account("karyasan1", "karyasan1", "KARYASAN", "कार्यासन क्र. १", "कार्यासन क्र. १"),
        new Account("karyasan2", "karyasan2", "KARYASAN", "कार्यासन क्र. २", "कार्यासन क्र. २"),
        new Account("karyasan3", "karyasan3", "KARYASAN", "कार्यासन क्र. ३", "कार्यासन क्र. ३"),
        new Account("karyasan4", "karyasan4", "KARYASAN", "कार्यासन क्र. ४", "कार्यासन क्र. ४"),
        new Account("karyasan5", "karyasan5", "KARYASAN", "कार्यासन क्र. ५", "कार्यासन क्र. ५"),
        new Account("karyasan6", "karyasan6", "KARYASAN", "कार्यासन क्र. ६", "कार्यासन क्र. ६"),
        new Account("karyasan7", "karyasan7", "KARYASAN", "कार्यासन क्र. ७", "कार्यासन क्र. ७"),
        new Account("karyasan8", "karyasan8", "KARYASAN", "कार्यासन क्र. ८", "कार्यासन क्र. ८"),
        new Account("karyasan9", "karyasan9", "KARYASAN", "कार्यासन क्र. ९", "कार्यासन क्र. ९"),
        new Account("karyasan10", "karyasan10", "KARYASAN", "कार्यासन क्र. १०", "कार्यासन क्र. १०")
    );

    private final Map<String, UserInfo> sessions = new ConcurrentHashMap<>();

    public List<UserInfo> listLoginUsers() {
        return ACCOUNTS.stream().map(Account::toUserInfo).toList();
    }

    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim().toLowerCase(Locale.ROOT);
        String password = request.password();
        Account account = ACCOUNTS.stream()
            .filter(a -> a.username().equals(username) && a.password().equals(password))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "वापरकर्ता आयडी किंवा पासवर्ड चुकीचा आहे."));

        String token = UUID.randomUUID().toString();
        UserInfo info = account.toUserInfo();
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
