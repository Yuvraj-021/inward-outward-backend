package in.gov.office.correspondence.service;

import in.gov.office.correspondence.entity.AppUser;
import in.gov.office.correspondence.entity.Region;
import in.gov.office.correspondence.entity.RegisterYear;
import in.gov.office.correspondence.repository.AppUserRepository;
import in.gov.office.correspondence.repository.RegionRepository;
import in.gov.office.correspondence.repository.RegisterYearRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

        public RegionRecord(String id, String officeName, String regionName, int activeYear, List<Integer> years) {
            this.id = id;
            this.officeName = officeName;
            this.regionName = regionName;
            this.activeYear = activeYear;
            this.years = years != null ? years : new ArrayList<>();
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

    private final RegionRepository regionRepo;
    private final RegisterYearRepository yearRepo;
    private final AppUserRepository userRepo;

    public SystemRegistryService(
        RegionRepository regionRepo,
        RegisterYearRepository yearRepo,
        AppUserRepository userRepo
    ) {
        this.regionRepo = regionRepo;
        this.yearRepo = yearRepo;
        this.userRepo = userRepo;
    }

    @Transactional(readOnly = true)
    public List<RegionRecord> listRegions() {
        return regionRepo.findAll().stream()
            .map(this::toRegionRecord)
            .toList();
    }

    @Transactional(readOnly = true)
    public RegionRecord getRegionOrDefault(String regionId) {
        if (regionId != null && !regionId.isBlank()) {
            Optional<Region> found = regionRepo.findById(regionId.trim());
            if (found.isPresent()) {
                return toRegionRecord(found.get());
            }
        }
        return regionRepo.findAll().stream()
            .findFirst()
            .map(this::toRegionRecord)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "कोणतेही क्षेत्र उपलब्ध नाही."));
    }

    @Transactional(readOnly = true)
    public Long resolveYearId(String regionId, int year) {
        return yearRepo.findByRegionIdAndYear(regionId, year)
            .map(RegisterYear::getId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "निवडलेले वर्ष या क्षेत्रासाठी तयार केलेले नाही."));
    }

    @Transactional(readOnly = true)
    public Integer getYearValue(Long yearId) {
        return yearRepo.findById(yearId)
            .map(RegisterYear::getYear)
            .orElse(DEFAULT_YEAR);
    }

    @Transactional
    public RegionRecord createRegion(String officeName, String regionName, Integer year) {
        int effectiveYear = (year != null && year >= 2000 && year <= 2100) ? year : DEFAULT_YEAR;
        String baseSlug = regionName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        if (baseSlug.isBlank() || baseSlug.equals("-")) {
            baseSlug = "region";
        }
        String id = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);

        Region region = regionRepo.saveAndFlush(new Region(id, officeName.trim(), regionName.trim(), effectiveYear));
        yearRepo.saveAndFlush(new RegisterYear(id, effectiveYear, true));

        String prefix = id.length() > 10 ? id.substring(0, 10) : id;
        userRepo.save(new AppUser(prefix + "_inward", "inward", "INWARD", "आवक विभाग (" + regionName.trim() + ")", null, id));
        userRepo.save(new AppUser(prefix + "_outward", "outward", "OUTWARD", "जावक विभाग (" + regionName.trim() + ")", null, id));
        String[] marathiNums = {"१", "२", "३", "४", "५", "६", "७", "८", "९", "१०", "११", "१२", "१३", "१४", "१५"};
        for (int i = 1; i <= 15; i++) {
            String label = "कार्यासन क्र. " + marathiNums[i - 1];
            userRepo.save(new AppUser(
                prefix + "_karyasan" + i,
                "karyasan" + i,
                "KARYASAN",
                label + " (" + regionName.trim() + ")",
                label,
                id
            ));
        }

        return toRegionRecord(region);
    }

    @Transactional
    public RegionRecord addYear(String regionId, int year, boolean setActive) {
        if (year < 2000 || year > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "अवैध वर्ष.");
        }
        Region region = regionRepo.findById(regionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "क्षेत्र सापडले नाही."));
        RegisterYear target = yearRepo.findByRegionIdAndYear(regionId, year)
            .orElseGet(() -> yearRepo.saveAndFlush(new RegisterYear(regionId, year, false)));

        if (setActive) {
            deactivateOtherYears(regionId, target.getId());
            target.setActive(true);
            region.setActiveYear(year);
            regionRepo.saveAndFlush(region);
        }
        return toRegionRecord(region);
    }

    @Transactional
    public RegionRecord activateYear(String regionId, int year) {
        Region region = regionRepo.findById(regionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "क्षेत्र सापडले नाही."));
        RegisterYear target = yearRepo.findByRegionIdAndYear(regionId, year)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "हे वर्ष अद्याप तयार केलेले नाही. प्रथम वर्ष तयार करा."));

        deactivateOtherYears(regionId, target.getId());
        target.setActive(true);
        region.setActiveYear(year);
        regionRepo.saveAndFlush(region);
        return toRegionRecord(region);
    }

    @Transactional(readOnly = true)
    public List<UserRecord> listUsers() {
        return userRepo.findAll().stream()
            .map(this::toUserRecord)
            .toList();
    }

    @Transactional(readOnly = true)
    public Optional<UserRecord> findUser(String username) {
        if (username == null) return Optional.empty();
        return userRepo.findByUsernameIgnoreCase(username.trim())
            .map(this::toUserRecord);
    }

    @Transactional
    public UserRecord upsertUser(
        String username,
        String password,
        String role,
        String displayName,
        String karyasan,
        String regionId
    ) {
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        String resolvedRegionId = getRegionOrDefault(regionId).id;
        String cleanKaryasan = (karyasan == null || karyasan.isBlank()) ? null : karyasan.trim();
        Optional<AppUser> existing = userRepo.findByUsernameIgnoreCase(normalized);
        AppUser saved;
        if (existing.isPresent()) {
            AppUser u = existing.get();
            u.setPassword(password);
            u.setRole(role.toUpperCase(Locale.ROOT));
            u.setDisplayName(displayName.trim());
            u.setKaryasan(cleanKaryasan);
            u.setRegionId(resolvedRegionId);
            saved = userRepo.saveAndFlush(u);
        } else {
            saved = userRepo.saveAndFlush(new AppUser(
                normalized,
                password,
                role.toUpperCase(Locale.ROOT),
                displayName.trim(),
                cleanKaryasan,
                resolvedRegionId
            ));
        }
        return toUserRecord(saved);
    }

    private void deactivateOtherYears(String regionId, Long keepId) {
        for (RegisterYear y : yearRepo.findByRegionIdOrderByYearAsc(regionId)) {
            if (!y.getId().equals(keepId) && y.isActive()) {
                y.setActive(false);
            }
        }
    }

    private RegionRecord toRegionRecord(Region r) {
        List<Integer> years = yearRepo.findByRegionIdOrderByYearAsc(r.getId()).stream()
            .map(RegisterYear::getYear)
            .toList();
        return new RegionRecord(r.getId(), r.getOfficeName(), r.getRegionName(), r.getActiveYear(), years);
    }

    private UserRecord toUserRecord(AppUser u) {
        return new UserRecord(u.getUsername(), u.getPassword(), u.getRole(), u.getDisplayName(), u.getKaryasan(), u.getRegionId());
    }
}
