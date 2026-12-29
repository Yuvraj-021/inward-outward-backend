package in.gov.office.correspondence.controller;

import in.gov.office.correspondence.dto.AuthDtos.KaryasanActionRequest;
import in.gov.office.correspondence.dto.AuthDtos.UserInfo;
import in.gov.office.correspondence.dto.CreateLetterRequest;
import in.gov.office.correspondence.dto.UpdateLetterRequest;
import in.gov.office.correspondence.dto.WorkflowRequest;
import in.gov.office.correspondence.entity.Letter;
import in.gov.office.correspondence.service.AuthService;
import in.gov.office.correspondence.service.LetterService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
@CrossOrigin(origins = "${APP_CORS_ORIGIN:http://localhost:5174}")
public class LetterController {
    private final LetterService service;
    private final AuthService authService;

    public LetterController(LetterService s, AuthService authService) {
        service = s;
        this.authService = authService;
    }

    @GetMapping("/letters/next-serial")
    public Map<String, Object> nextSerial(
        @RequestParam(defaultValue = "INWARD") String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.nextSerialPreview(type, date, user);
    }

    @PostMapping("/letters")
    public Letter create(
        @Valid @RequestBody CreateLetterRequest r,
        @RequestHeader(value = "Idempotency-Key", required = false) String key,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        if (user != null && "KARYASAN".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "कार्यासन वापरकर्त्यास नवीन नोंद करण्याची परवानगी नाही.");
        }
        return service.create(r, key, user);
    }

    @PutMapping("/letters/{id}")
    public Letter update(
        @PathVariable Long id,
        @Valid @RequestBody UpdateLetterRequest r,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        if (user != null && "KARYASAN".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "कार्यासन वापरकर्त्यास मूळ आवक नोंद संपादित करण्याची परवानगी नाही.");
        }
        return service.update(id, r, user);
    }

    @DeleteMapping("/letters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        if (user != null && "KARYASAN".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "कार्यासन वापरकर्त्यास नोंद हटवण्याची परवानगी नाही.");
        }
        service.delete(id, user);
    }

    @GetMapping("/letters")
    public List<Letter> list(
        @RequestParam(defaultValue = "INWARD") String type,
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String regionId,
        @RequestParam(required = false) Integer year,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.list(type, q, user, regionId, year);
    }

    @GetMapping("/letters/{id}")
    public Letter get(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.get(id, user);
    }

    @GetMapping("/letters/{id}/karyasan-action")
    public Map<String, Object> getKaryasanAction(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.getKaryasanAction(id, user);
    }

    @PostMapping("/letters/{id}/karyasan-action")
    public Map<String, Object> saveKaryasanAction(
        @PathVariable Long id,
        @Valid @RequestBody KaryasanActionRequest request,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.saveKaryasanAction(id, request, user);
    }

    @GetMapping("/reminders")
    public List<Map<String, Object>> reminders(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.reminders(user);
    }

    @GetMapping("/letters/{id}/access-history")
    public List<?> accessHistory(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.accessHistory(id, user);
    }

    @GetMapping("/letters/{id}/history")
    public List<?> history(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.eventHistory(id, user);
    }

    @PostMapping("/letters/{id}/forward")
    public Letter forward(@PathVariable Long id, @Valid @RequestBody WorkflowRequest r) {
        return service.forward(id, r);
    }

    @PostMapping("/letters/{id}/decision")
    public Letter decision(@PathVariable Long id, @Valid @RequestBody WorkflowRequest r) {
        return service.decision(id, r);
    }

    @PostMapping("/letters/{id}/outward")
    public Letter outward(@PathVariable Long id, @Valid @RequestBody WorkflowRequest r) {
        return service.outward(id, r);
    }

    @GetMapping("/reports/dashboard")
    public Map<String, Object> dashboard(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        UserInfo user = authService.resolveOptionalUser(authorization).orElse(null);
        return service.dashboard(user);
    }
}
