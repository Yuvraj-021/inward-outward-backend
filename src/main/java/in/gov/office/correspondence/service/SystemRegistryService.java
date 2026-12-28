package in.gov.office.correspondence.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SystemRegistryService {
    public static final String DEFAULT_REGION_ID = "nashik";
    public static final int DEFAULT_YEAR = 2026;

    public static class RegionRecord {
        public String id;
        public String officeName;
        public String regionName;
        public int activeYear;
        public List<Integer> years = new ArrayList<>();

        public RegionRecord() {}

        public RegionRecord(String id, String officeName, String regionName, int activeYear) {
            this.id = id;
            this.officeName = officeName;
            this.regionName = regionName;
            this.activeYear = activeYear;
            this.years.add(activeYear);
        }
    }

    public static class UserRecord {
        public String username;
        public String password;
        public String role;
        public String displayName;
        public String karyasan;
        public String regionId;

        public UserRecord() {}

        public UserRecord(String username, String password, String role, String displayName, String karyasan, String regionId) {
            this.username = username;
            this.password = password;
            this.role = role;
            this.displayName = displayName;
            this.karyasan = karyasan;
            this.regionId = regionId;
        }
    }

    public static class LetterScope {
        public String regionId;
        public int year;

        public LetterScope() {}

        public LetterScope(String regionId, int year) {
            this.regionId = regionId;
            this.year = year;
        }
    }

    public static class RegistryData {
        public List<RegionRecord> regions = new ArrayList<>();
        public List<UserRecord> users = new ArrayList<>();
        public Map<Long, LetterScope> letterScopes = new LinkedHashMap<>();
    }

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final Path storagePath = Path.of("data", "system-registry.json");
    private RegistryData data = new RegistryData();

    @PostConstruct
    public synchronized void init() {
        if (Files.exists(storagePath)) {
            try {
                data = mapper.readValue(storagePath.toFile(), RegistryData.class);
            } catch (IOException e) {
                data = new RegistryData();
            }
        }
        ensureSeeded();
        persist();
    }

    private void ensureSeeded() {
        if (data.regions == null) data.regions = new ArrayList<>();
        if (data.users == null) data.users = new ArrayList<>();
        if (data.letterScopes == null) data.letterScopes = new LinkedHashMap<>();

        if (data.regions.isEmpty()) {
            data.regions.add(new RegionRecord(
                DEFAULT_REGION_ID,
                "आदिवासी विकास आयुक्तालय, महाराष्ट्र राज्य",
                "नाशिक",
                DEFAULT_YEAR
            ));
        }

        if (data.users.isEmpty()) {
            data.users.add(new UserRecord("superadmin", "superadmin", "SUPER_ADMIN", "सुपर अॅडमिन", null, DEFAULT_REGION_ID));
            data.users.add(new UserRecord("inward", "inward", "INWARD", "आवक विभाग", null, DEFAULT_REGION_ID));
            data.users.add(new UserRecord("outward", "outward", "OUTWARD", "जावक विभाग", null, DEFAULT_REGION_ID));
            String[] marathiNums = {"१", "२", "३", "४", "५", "६", "७", "८", "९", "१०"};
            for (int i = 1; i <= 10; i++) {
                String label = "कार्यासन क्र. " + marathiNums[i - 1];
                data.users.add(new UserRecord("karyasan" + i, "karyasan" + i, "KARYASAN", label, label, DEFAULT_REGION_ID));
            }
        } else if (data.users.stream().noneMatch(u -> "SUPER_ADMIN".equals(u.role))) {
            data.users.add(0, new UserRecord("superadmin", "superadmin", "SUPER_ADMIN", "सुपर अॅडमिन", null, DEFAULT_REGION_ID));
        }
    }

    private synchronized void persist() {
        try {
            Files.createDirectories(storagePath.getParent());
            Path temp = storagePath.resolveSibling("system-registry.json.tmp");
            mapper.writeValue(temp.toFile(), data);
            Files.move(temp, storagePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                mapper.writeValue(storagePath.toFile(), data);
            } catch (IOException ignored) {
                // Keep in-memory state if disk write fails
            }
        }
    }

    public synchronized List<RegionRecord> listRegions() {
        return new ArrayList<>(data.regions);
    }

    public synchronized RegionRecord getRegionOrDefault(String regionId) {
        if (regionId != null && !regionId.isBlank()) {
            Optional<RegionRecord> found = data.regions.stream()
                .filter(r -> r.id.equalsIgnoreCase(regionId.trim()))
                .findFirst();
            if (found.isPresent()) return found.get();
        }
        return data.regions.get(0);
    }

    public synchronized RegionRecord createRegion(String officeName, String regionName, Integer year) {
        int effectiveYear = (year != null && year >= 2000 && year <= 2100) ? year : DEFAULT_YEAR;
        String baseSlug = regionName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        if (baseSlug.isBlank() || baseSlug.equals("-")) {
            baseSlug = "region";
        }
        String id = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);
        RegionRecord region = new RegionRecord(id, officeName.trim(), regionName.trim(), effectiveYear);
        data.regions.add(region);

        // Auto-provision default accounts scoped to this new region
        String prefix = id.length() > 10 ? id.substring(0, 10) : id;
        data.users.add(new UserRecord(prefix + "_inward", "inward", "INWARD", "आवक विभाग (" + regionName.trim() + ")", null, id));
        data.users.add(new UserRecord(prefix + "_outward", "outward", "OUTWARD", "जावक विभाग (" + regionName.trim() + ")", null, id));
        String[] marathiNums = {"१", "२", "३", "४", "५", "६", "७", "८", "९", "१०"};
        for (int i = 1; i <= 10; i++) {
            String label = "कार्यासन क्र. " + marathiNums[i - 1];
            data.users.add(new UserRecord(
                prefix + "_karyasan" + i,
                "karyasan" + i,
                "KARYASAN",
                label + " (" + regionName.trim() + ")",
                label,
                id
            ));
        }

        persist();
        return region;
    }

    public synchronized RegionRecord addYear(String regionId, int year, boolean setActive) {
        if (year < 2000 || year > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "अवैध वर्ष.");
        }
        RegionRecord region = data.regions.stream()
            .filter(r -> r.id.equals(regionId))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "क्षेत्र सापडले नाही."));
        if (!region.years.contains(year)) {
            region.years.add(year);
            region.years.sort(Integer::compareTo);
        }
        if (setActive) {
            region.activeYear = year;
        }
        persist();
        return region;
    }

    public synchronized RegionRecord activateYear(String regionId, int year) {
        RegionRecord region = data.regions.stream()
            .filter(r -> r.id.equals(regionId))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "क्षेत्र सापडले नाही."));
        if (!region.years.contains(year)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "हे वर्ष अद्याप तयार केलेले नाही. प्रथम वर्ष तयार करा.");
        }
        region.activeYear = year;
        persist();
        return region;
    }

    public synchronized List<UserRecord> listUsers() {
        return new ArrayList<>(data.users);
    }

    public synchronized Optional<UserRecord> findUser(String username) {
        if (username == null) return Optional.empty();
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        return data.users.stream()
            .filter(u -> u.username.equalsIgnoreCase(normalized))
            .findFirst();
    }

    public synchronized UserRecord upsertUser(
        String username,
        String password,
        String role,
        String displayName,
        String karyasan,
        String regionId
    ) {
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        String resolvedRegionId = getRegionOrDefault(regionId).id;
        Optional<UserRecord> existing = findUser(normalized);
        if (existing.isPresent()) {
            UserRecord u = existing.get();
            u.password = password;
            u.role = role.toUpperCase(Locale.ROOT);
            u.displayName = displayName.trim();
            u.karyasan = (karyasan == null || karyasan.isBlank()) ? null : karyasan.trim();
            u.regionId = resolvedRegionId;
            persist();
            return u;
        }
        UserRecord created = new UserRecord(
            normalized,
            password,
            role.toUpperCase(Locale.ROOT),
            displayName.trim(),
            (karyasan == null || karyasan.isBlank()) ? null : karyasan.trim(),
            resolvedRegionId
        );
        data.users.add(created);
        persist();
        return created;
    }

    public synchronized void recordLetterScope(Long letterId, String regionId, int year) {
        if (letterId == null) return;
        data.letterScopes.put(letterId, new LetterScope(getRegionOrDefault(regionId).id, year));
        persist();
    }

    public synchronized LetterScope getLetterScope(Long letterId) {
        if (letterId == null) {
            return new LetterScope(DEFAULT_REGION_ID, DEFAULT_YEAR);
        }
        return data.letterScopes.getOrDefault(letterId, new LetterScope(DEFAULT_REGION_ID, DEFAULT_YEAR));
    }

    public synchronized void removeLetterScope(Long letterId) {
        if (letterId == null) return;
        if (data.letterScopes.remove(letterId) != null) {
            persist();
        }
    }
}
