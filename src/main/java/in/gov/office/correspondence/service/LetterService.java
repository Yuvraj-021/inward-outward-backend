package in.gov.office.correspondence.service;

import in.gov.office.correspondence.dto.AuthDtos.KaryasanActionRequest;
import in.gov.office.correspondence.dto.AuthDtos.UserInfo;
import in.gov.office.correspondence.dto.CreateLetterRequest;
import in.gov.office.correspondence.dto.UpdateLetterRequest;
import in.gov.office.correspondence.dto.WorkflowRequest;
import in.gov.office.correspondence.entity.IdempotencyRecord;
import in.gov.office.correspondence.entity.Letter;
import in.gov.office.correspondence.entity.LetterEvent;
import in.gov.office.correspondence.entity.LetterKaryasanAccess;
import in.gov.office.correspondence.entity.RegisterSequence;
import in.gov.office.correspondence.repository.EventRepository;
import in.gov.office.correspondence.repository.IdempotencyRepository;
import in.gov.office.correspondence.repository.LetterAccessRepository;
import in.gov.office.correspondence.repository.LetterRepository;
import in.gov.office.correspondence.repository.SequenceRepository;
import in.gov.office.correspondence.service.SystemRegistryService.LetterScope;
import in.gov.office.correspondence.service.SystemRegistryService.RegionRecord;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LetterService {
    private static final Set<String> VALID_REGISTER_TYPES = Set.of("INWARD", "OUTWARD");
    private static final Set<String> VALID_DECISIONS = Set.of("APPROVED", "REJECTED", "RETURNED", "PENDING");
    private static final Pattern ACTION_META_PATTERN = Pattern.compile(
        "^\\[\\[ACTION_DATE=([^|]*)\\|REMINDER_ENABLED=([^|]*)\\|REMINDER_DATE=([^\\]]*)\\]\\]\\n?(.*)$",
        Pattern.DOTALL
    );

    private final LetterRepository letters;
    private final SequenceRepository sequences;
    private final IdempotencyRepository idems;
    private final EventRepository events;
    private final LetterAccessRepository accesses;
    private final SystemRegistryService registry;

    public LetterService(
        LetterRepository l,
        SequenceRepository s,
        IdempotencyRepository i,
        EventRepository e,
        LetterAccessRepository a,
        SystemRegistryService registry
    ) {
        letters = l;
        sequences = s;
        idems = i;
        events = e;
        accesses = a;
        this.registry = registry;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> nextSerialPreview(String rawType, LocalDate date) {
        String type = normalizeRegisterType(rawType);
        LocalDate effectiveDate = date != null ? date : LocalDate.now();
        int year = effectiveDate.getYear();
        int sequenceYear = sequenceYearFor(type, year);
        long nextNumber = sequences.findNextValue(type, sequenceYear).orElse(1L);
        return Map.of(
            "serialNumber", formatSerial(type, year, nextNumber),
            "receivedDate", effectiveDate.toString()
        );
    }

    @Transactional
    public Letter create(CreateLetterRequest r, String idem) {
        return create(r, idem, null);
    }

    @Transactional
    public Letter create(CreateLetterRequest r, String idem, UserInfo user) {
        if (idem != null && !idem.isBlank()) {
            var prior = idems.findByKey(idem);
            if (prior.isPresent()) {
                return letters.findById(prior.get().getLetterId()).orElseThrow();
            }
        }
        String type = normalizeRegisterType(r.registerType());
        RegionRecord region = registry.getRegionOrDefault(user != null ? user.regionId() : null);
        LocalDate receivedDate = r.receivedDate() != null ? r.receivedDate() : LocalDate.now();
        int year = region.activeYear;
        int sequenceYear = sequenceYearFor(type, year);
        sequences.ensureSequence(type, sequenceYear);
        RegisterSequence seq = sequences.lockSequence(type, sequenceYear)
            .orElseThrow(() -> new IllegalStateException("Sequence row missing"));
        long number = seq.take();

        Letter l = new Letter();
        l.setRegisterType(type);
        l.setSerialNumber(formatSerial(type, year, number));
        l.setLetterNumber(nfc(r.letterNumber()));
        l.setLetterDate(r.letterDate());
        l.setReceivedDate(receivedDate);
        l.setSender(nfc(r.sender()));
        l.setLetterType(nfc(r.letterType()));
        l.setKaryasan(nfc(r.karyasan()));
        l.setSubject(nfc(r.subject()));
        l.setDetails(nfc(r.details() == null ? "" : r.details()));
        l.setPriority(nfc(r.priority()));
        l.setStatus(type.equals("INWARD") ? "PENDING" : "DISPATCHED");
        l = letters.saveAndFlush(l);
        registry.recordLetterScope(l.getId(), region.id, year);

        if (type.equals("INWARD")) {
            accesses.save(new LetterKaryasanAccess(l.getId(), l.getKaryasan(), "ACTIVE"));
        }
        events.save(new LetterEvent(l.getId(), "CREATED", null, l.getKaryasan(), null, "नोंद तयार केली", user != null ? user.displayName() : "SYSTEM"));
        if (idem != null && !idem.isBlank()) {
            idems.save(new IdempotencyRecord(idem, l.getId()));
        }
        return l;
    }

    @Transactional
    public Letter update(Long id, UpdateLetterRequest r) {
        Letter l = get(id);
        String oldKaryasan = l.getKaryasan();
        String newKaryasan = nfc(r.karyasan());

        // serialNumber, registerType, and receivedDate remain immutable (read-only auto fields).
        l.setLetterNumber(nfc(r.letterNumber()));
        l.setLetterDate(r.letterDate());
        l.setSender(nfc(r.sender()));
        l.setLetterType(nfc(r.letterType()));
        l.setKaryasan(newKaryasan);
        l.setSubject(nfc(r.subject()));
        l.setDetails(nfc(r.details() == null ? "" : r.details()));
        l.setPriority(nfc(r.priority()));

        if ("INWARD".equals(l.getRegisterType()) && !oldKaryasan.equals(newKaryasan)) {
            accesses.findByLetterIdAndKaryasan(id, oldKaryasan)
                .ifPresent(LetterKaryasanAccess::makeReadOnly);
            accesses.save(new LetterKaryasanAccess(id, newKaryasan, "ACTIVE"));
        }

        events.save(new LetterEvent(
            id,
            "UPDATED",
            oldKaryasan,
            newKaryasan,
            null,
            "नोंद अद्ययावत केली",
            "SYSTEM"
        ));
        return letters.saveAndFlush(l);
    }

    @Transactional
    public void delete(Long id) {
        Letter l = get(id);
        idems.deleteByLetterId(id);
        events.deleteByLetterId(id);
        accesses.deleteByLetterId(id);
        letters.delete(l);
        registry.removeLetterScope(id);
    }

    @Transactional(readOnly = true)
    public List<Letter> list(String rawType, String query) {
        return list(rawType, query, null);
    }

    @Transactional(readOnly = true)
    public List<Letter> list(String rawType, String query, UserInfo user) {
        return list(rawType, query, user, null, null);
    }

    @Transactional(readOnly = true)
    public List<Letter> list(String rawType, String query, UserInfo user, String regionFilter, Integer yearFilter) {
        String type = normalizeRegisterType(rawType);
        if (user != null && "KARYASAN".equals(user.role()) && !"INWARD".equals(type)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "कार्यासन वापरकर्त्यास जावक नोंदवही पाहण्याची परवानगी नाही.");
        }
        List<Letter> results = (query == null || query.isBlank())
            ? letters.findByRegisterTypeOrderByCreatedAtDesc(type)
            : letters.searchByRegisterType(type, nfc(query.trim()));
        if (user != null && "SUPER_ADMIN".equals(user.role())) {
            return results.stream()
                .filter(l -> matchesScope(l, regionFilter, yearFilter))
                .toList();
        }
        if (user != null) {
            RegionRecord region = registry.getRegionOrDefault(user.regionId());
            results = results.stream()
                .filter(l -> matchesScope(l, region.id, region.activeYear))
                .toList();
        }
        if (user != null && "KARYASAN".equals(user.role())) {
            return results.stream()
                .filter(l -> belongsToHeadKaryasan(l.getKaryasan(), user.karyasan()))
                .toList();
        }
        return results;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminSummary() {
        List<Letter> allInward = letters.findByRegisterTypeOrderByCreatedAtDesc("INWARD");
        List<Letter> allOutward = letters.findByRegisterTypeOrderByCreatedAtDesc("OUTWARD");
        List<Map<String, Object>> byRegion = new java.util.ArrayList<>();

        for (RegionRecord region : registry.listRegions()) {
            List<Letter> rInward = allInward.stream()
                .filter(l -> matchesScope(l, region.id, null))
                .toList();
            List<Letter> rOutward = allOutward.stream()
                .filter(l -> matchesScope(l, region.id, null))
                .toList();
            long pending = rInward.stream().filter(l -> "PENDING".equals(l.getStatus())).count();
            long approved = rInward.stream().filter(l -> "APPROVED".equals(l.getStatus())).count();
            long other = rInward.stream().filter(l -> "REJECTED".equals(l.getStatus()) || "RETURNED".equals(l.getStatus())).count();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("regionId", region.id);
            row.put("officeName", region.officeName);
            row.put("regionName", region.regionName);
            row.put("activeYear", region.activeYear);
            row.put("years", region.years);
            row.put("totalInward", rInward.size());
            row.put("totalOutward", rOutward.size());
            row.put("pending", pending);
            row.put("approved", approved);
            row.put("other", other);
            byRegion.add(row);
        }

        long totalPending = allInward.stream().filter(l -> "PENDING".equals(l.getStatus())).count();
        long totalApproved = allInward.stream().filter(l -> "APPROVED".equals(l.getStatus())).count();
        long totalOther = allInward.stream().filter(l -> "REJECTED".equals(l.getStatus()) || "RETURNED".equals(l.getStatus())).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalRegions", registry.listRegions().size());
        summary.put("totalUsers", registry.listUsers().size());
        summary.put("totalInward", allInward.size());
        summary.put("totalOutward", allOutward.size());
        summary.put("pending", totalPending);
        summary.put("approved", totalApproved);
        summary.put("other", totalOther);
        summary.put("byRegion", byRegion);
        return summary;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> backupData(String rawPeriod, String regionId, Integer year, Integer month) {
        String period = (rawPeriod == null ? "MONTHLY" : rawPeriod.trim().toUpperCase(Locale.ROOT));
        RegionRecord region = registry.getRegionOrDefault(regionId);
        int targetYear = year != null ? year : region.activeYear;
        LocalDate today = LocalDate.now();
        LocalDate startDate;
        LocalDate endDate;
        String periodLabel;

        switch (period) {
            case "WEEKLY" -> {
                startDate = today.minusDays(6);
                endDate = today;
                periodLabel = "साप्ताहिक बॅकअप (" + startDate + " ते " + endDate + ")";
            }
            case "YEARLY" -> {
                startDate = LocalDate.of(targetYear, 1, 1);
                endDate = LocalDate.of(targetYear, 12, 31);
                periodLabel = "वार्षिक बॅकअप (" + targetYear + ")";
            }
            default -> {
                int targetMonth = (month != null && month >= 1 && month <= 12) ? month : today.getMonthValue();
                startDate = LocalDate.of(targetYear, targetMonth, 1);
                endDate = startDate.withDayOfMonth(startDate.lengthOfMonth());
                periodLabel = "मासिक बॅकअप (" + targetYear + "-" + String.format("%02d", targetMonth) + ")";
            }
        }

        List<Letter> inward = letters.findByRegisterTypeOrderByCreatedAtDesc("INWARD").stream()
            .filter(l -> matchesScope(l, region.id, targetYear))
            .filter(l -> {
                LocalDate d = l.getReceivedDate();
                return d != null && !d.isBefore(startDate) && !d.isAfter(endDate);
            })
            .toList();

        List<Letter> outward = letters.findByRegisterTypeOrderByCreatedAtDesc("OUTWARD").stream()
            .filter(l -> matchesScope(l, region.id, targetYear))
            .filter(l -> {
                LocalDate d = l.getReceivedDate();
                return d != null && !d.isBefore(startDate) && !d.isAfter(endDate);
            })
            .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", period);
        result.put("periodLabel", periodLabel);
        result.put("generatedAt", today.toString());
        result.put("officeName", region.officeName);
        result.put("regionName", region.regionName);
        result.put("year", targetYear);
        result.put("startDate", startDate.toString());
        result.put("endDate", endDate.toString());
        result.put("inwardCount", inward.size());
        result.put("outwardCount", outward.size());
        result.put("pendingCount", inward.stream().filter(l -> "PENDING".equals(l.getStatus())).count());
        result.put("approvedCount", inward.stream().filter(l -> "APPROVED".equals(l.getStatus())).count());
        result.put("otherCount", inward.stream().filter(l -> "REJECTED".equals(l.getStatus()) || "RETURNED".equals(l.getStatus())).count());
        result.put("inward", inward);
        result.put("outward", outward);
        return result;
    }

    private boolean matchesScope(Letter letter, String regionFilter, Integer yearFilter) {
        LetterScope scope = registry.getLetterScope(letter.getId());
        if (regionFilter != null && !regionFilter.isBlank() && !"ALL".equalsIgnoreCase(regionFilter)) {
            if (!scope.regionId.equalsIgnoreCase(regionFilter.trim())) {
                return false;
            }
        }
        if (yearFilter != null && yearFilter > 0) {
            return scope.year == yearFilter;
        }
        return true;
    }

    @Transactional(readOnly = true)
    public List<Letter> list(String type) {
        return list(type, null);
    }

    @Transactional(readOnly = true)
    public Letter get(Long id) {
        return letters.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "पत्र सापडले नाही"));
    }

    @Transactional
    public Letter forward(Long id, WorkflowRequest r) {
        Letter l = get(id);
        String old = l.getKaryasan();
        if (r.nextKaryasan() == null || r.nextKaryasan().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "पुढील कार्यासन आवश्यक आहे");
        }
        accesses.findByLetterIdAndKaryasan(id, old).ifPresent(LetterKaryasanAccess::makeReadOnly);
        String next = nfc(r.nextKaryasan());
        if (old.equals(next)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "सध्याचेच कार्यासन पुन्हा निवडता येणार नाही");
        }
        accesses.save(new LetterKaryasanAccess(id, next, "ACTIVE"));
        l.setKaryasan(next);
        l.setStatus("PENDING");
        events.save(new LetterEvent(
            id,
            "FORWARDED",
            old,
            l.getKaryasan(),
            r.decision(),
            nfc(r.remarks() == null ? "" : r.remarks()),
            nfc(r.actor())
        ));
        return l;
    }

    @Transactional
    public Letter decision(Long id, WorkflowRequest r) {
        Letter l = get(id);
        String d = r.decision().toUpperCase(Locale.ROOT);
        if (!VALID_DECISIONS.contains(d)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "अवैध निर्णय");
        }
        l.setStatus(d);
        events.save(new LetterEvent(
            id,
            "DECISION",
            l.getKaryasan(),
            l.getKaryasan(),
            d,
            nfc(r.remarks() == null ? "" : r.remarks()),
            nfc(r.actor())
        ));
        return l;
    }

    @Transactional
    public Letter outward(Long id, WorkflowRequest r) {
        Letter l = get(id);
        l.setStatus("DISPATCHED");
        events.save(new LetterEvent(
            id,
            "OUTWARD",
            l.getKaryasan(),
            null,
            "DISPATCHED",
            nfc(r.remarks() == null ? "" : r.remarks()),
            nfc(r.actor())
        ));
        return l;
    }

    @Transactional(readOnly = true)
    public List<LetterKaryasanAccess> accessHistory(Long id) {
        get(id);
        return accesses.findByLetterIdOrderByGrantedAtAsc(id);
    }

    @Transactional(readOnly = true)
    public List<LetterEvent> eventHistory(Long id) {
        get(id);
        return events.findByLetterIdOrderByCreatedAtAsc(id);
    }

    @Transactional
    public Map<String, Object> saveKaryasanAction(Long id, KaryasanActionRequest request, UserInfo user) {
        Letter l = get(id);
        if (user != null && "KARYASAN".equals(user.role()) && !belongsToHeadKaryasan(l.getKaryasan(), user.karyasan())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "हे पत्र तुमच्या कार्यासनाकडे नाही.");
        }
        String decision = request.decision().trim().toUpperCase(Locale.ROOT);
        if (!VALID_DECISIONS.contains(decision)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "अवैध कार्यवाही स्थिती");
        }
        boolean reminderEnabled = "PENDING".equals(decision) && request.reminderEnabled();
        if (reminderEnabled && request.reminderDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "स्मरणपत्रासाठी दिनांक निवडा.");
        }
        LocalDate actionDate = request.actionDate() != null ? request.actionDate() : LocalDate.now();
        String reminderDateStr = reminderEnabled ? request.reminderDate().toString() : "";
        String cleanRemarks = nfc(request.remarks() == null ? "" : request.remarks().trim());
        String encodedRemarks = "[[ACTION_DATE=" + actionDate
            + "|REMINDER_ENABLED=" + reminderEnabled
            + "|REMINDER_DATE=" + reminderDateStr
            + "]]\n" + cleanRemarks;
        String actor = user != null ? user.displayName() : "कार्यालय वापरकर्ता";

        l.setStatus(decision);
        letters.saveAndFlush(l);
        events.save(new LetterEvent(
            id,
            "KARYASAN_ACTION",
            l.getKaryasan(),
            l.getKaryasan(),
            decision,
            encodedRemarks,
            actor
        ));

        return buildActionMap(id, actionDate.toString(), decision, cleanRemarks, reminderEnabled, reminderDateStr, actor);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getKaryasanAction(Long id) {
        Letter l = get(id);
        return extractLatestAction(l);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> reminders(UserInfo user) {
        LocalDate today = LocalDate.now();
        return letters.findByRegisterTypeOrderByCreatedAtDesc("INWARD").stream()
            .filter(l -> user == null || !"KARYASAN".equals(user.role()) || belongsToHeadKaryasan(l.getKaryasan(), user.karyasan()))
            .filter(l -> "PENDING".equals(l.getStatus()))
            .map(l -> {
                Map<String, Object> action = extractLatestAction(l);
                boolean enabled = Boolean.TRUE.equals(action.get("reminderEnabled"));
                String remDateStr = String.valueOf(action.get("reminderDate") == null ? "" : action.get("reminderDate"));
                if (!enabled || remDateStr.isBlank()) {
                    return null;
                }
                LocalDate remDate = LocalDate.parse(remDateStr);
                String urgency = remDate.isBefore(today) ? "OVERDUE" : remDate.isEqual(today) ? "TODAY" : "UPCOMING";
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("letterId", l.getId());
                row.put("serialNumber", l.getSerialNumber());
                row.put("letterNumber", l.getLetterNumber());
                row.put("letterDate", l.getLetterDate());
                row.put("receivedDate", l.getReceivedDate());
                row.put("sender", l.getSender());
                row.put("letterType", l.getLetterType());
                row.put("karyasan", l.getKaryasan());
                row.put("subject", l.getSubject());
                row.put("status", l.getStatus());
                row.put("actionDate", action.get("actionDate"));
                row.put("remarks", action.get("remarks"));
                row.put("reminderDate", remDateStr);
                row.put("urgency", urgency);
                return row;
            })
            .filter(r -> r != null)
            .sorted(Comparator.comparing(r -> String.valueOf(r.get("reminderDate"))))
            .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        return dashboard(null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(UserInfo user) {
        LocalDate today = LocalDate.now();
        List<Letter> inwardAll = letters.findByRegisterTypeOrderByCreatedAtDesc("INWARD");
        List<Map<String, Object>> activeReminders = reminders(user);
        long remindersDue = activeReminders.stream()
            .filter(r -> !LocalDate.parse(String.valueOf(r.get("reminderDate"))).isAfter(today))
            .count();

        if (user != null && "KARYASAN".equals(user.role())) {
            List<Letter> mine = inwardAll.stream()
                .filter(l -> belongsToHeadKaryasan(l.getKaryasan(), user.karyasan()))
                .toList();
            long pending = mine.stream().filter(l -> "PENDING".equals(l.getStatus())).count();
            long approved = mine.stream().filter(l -> "APPROVED".equals(l.getStatus())).count();
            long rejected = mine.stream().filter(l -> "REJECTED".equals(l.getStatus())).count();
            long returned = mine.stream().filter(l -> "RETURNED".equals(l.getStatus())).count();

            Map<String, List<Letter>> grouped = new LinkedHashMap<>();
            for (Letter l : mine) {
                grouped.computeIfAbsent(l.getKaryasan(), k -> new java.util.ArrayList<>()).add(l);
            }
            List<Map<String, Object>> bySub = grouped.entrySet().stream()
                .map(entry -> {
                    List<Letter> sub = entry.getValue();
                    long subPending = sub.stream().filter(l -> "PENDING".equals(l.getStatus())).count();
                    long subApproved = sub.stream().filter(l -> "APPROVED".equals(l.getStatus())).count();
                    long subOther = sub.stream().filter(l -> "REJECTED".equals(l.getStatus()) || "RETURNED".equals(l.getStatus())).count();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("name", entry.getKey());
                    m.put("total", sub.size());
                    m.put("pending", subPending);
                    m.put("approved", subApproved);
                    m.put("other", subOther);
                    return m;
                })
                .toList();

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("scope", "KARYASAN");
            result.put("karyasan", user.karyasan());
            result.put("totalInward", mine.size());
            result.put("totalOutward", 0L);
            result.put("pending", pending);
            result.put("completed", approved);
            result.put("rejected", rejected);
            result.put("returned", returned);
            result.put("remindersDue", remindersDue);
            result.put("byKaryasan", bySub);
            return result;
        }

        List<String> heads = List.of(
            "कार्यासन क्र. १",
            "कार्यासन क्र. २",
            "कार्यासन क्र. ३",
            "कार्यासन क्र. ४",
            "कार्यासन क्र. ५",
            "कार्यासन क्र. ६",
            "कार्यासन क्र. ७",
            "कार्यासन क्र. ८",
            "कार्यासन क्र. ९",
            "कार्यासन क्र. १०"
        );
        List<Map<String, Object>> byHead = heads.stream()
            .map(head -> {
                List<Letter> sub = inwardAll.stream()
                    .filter(l -> belongsToHeadKaryasan(l.getKaryasan(), head))
                    .toList();
                long subPending = sub.stream().filter(l -> "PENDING".equals(l.getStatus())).count();
                long subApproved = sub.stream().filter(l -> "APPROVED".equals(l.getStatus())).count();
                long subOther = sub.stream().filter(l -> "REJECTED".equals(l.getStatus()) || "RETURNED".equals(l.getStatus())).count();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", head);
                m.put("total", sub.size());
                m.put("pending", subPending);
                m.put("approved", subApproved);
                m.put("other", subOther);
                return m;
            })
            .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scope", "ALL");
        result.put("totalInward", letters.countByRegisterType("INWARD"));
        result.put("totalOutward", letters.countByRegisterType("OUTWARD"));
        result.put("pending", letters.countByStatus("PENDING"));
        result.put("completed", letters.countByStatus("APPROVED"));
        result.put("remindersDue", remindersDue);
        result.put("byKaryasan", byHead);
        return result;
    }

    private Map<String, Object> extractLatestAction(Letter l) {
        List<LetterEvent> list = events.findByLetterIdOrderByCreatedAtAsc(l.getId());
        for (int i = list.size() - 1; i >= 0; i--) {
            LetterEvent e = list.get(i);
            if ("KARYASAN_ACTION".equals(e.getEventType())) {
                String raw = e.getRemarks() == null ? "" : e.getRemarks();
                Matcher m = ACTION_META_PATTERN.matcher(raw);
                if (m.matches()) {
                    return buildActionMap(
                        l.getId(),
                        m.group(1),
                        e.getDecision() != null ? e.getDecision() : l.getStatus(),
                        m.group(4),
                        Boolean.parseBoolean(m.group(2)),
                        m.group(3),
                        e.getActor()
                    );
                }
                return buildActionMap(l.getId(), LocalDate.now().toString(), e.getDecision() != null ? e.getDecision() : l.getStatus(), raw, false, "", e.getActor());
            }
        }
        return buildActionMap(l.getId(), LocalDate.now().toString(), l.getStatus(), "", false, "", "");
    }

    private Map<String, Object> buildActionMap(
        Long letterId,
        String actionDate,
        String decision,
        String remarks,
        boolean reminderEnabled,
        String reminderDate,
        String actor
    ) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("letterId", letterId);
        map.put("actionDate", actionDate == null ? "" : actionDate);
        map.put("decision", decision == null ? "PENDING" : decision);
        map.put("remarks", remarks == null ? "" : remarks);
        map.put("reminderEnabled", reminderEnabled);
        map.put("reminderDate", reminderDate == null ? "" : reminderDate);
        map.put("actor", actor == null ? "" : actor);
        return map;
    }

    private boolean belongsToHeadKaryasan(String letterKaryasan, String headKaryasan) {
        if (letterKaryasan == null || headKaryasan == null) return false;
        String value = nfc(letterKaryasan.trim());
        String head = nfc(headKaryasan.trim());
        return value.equals(head) || value.startsWith(head + " (") || value.startsWith(head + " /");
    }

    private String normalizeRegisterType(String rawType) {
        String type = rawType == null ? "" : rawType.trim().toUpperCase(Locale.ROOT);
        if (!VALID_REGISTER_TYPES.contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "अवैध नोंदवही प्रकार");
        }
        return type;
    }

    private int sequenceYearFor(String type, int year) {
        // Use a single global sequence (year 0) for INWARD so १, २, ३... never collide across year rollovers.
        return "INWARD".equals(type) ? 0 : year;
    }

    private String formatSerial(String type, int year, long number) {
        if ("INWARD".equals(type)) {
            return toMarathiDigits(number);
        }
        return "जावक/" + year + "/" + String.format("%05d", number);
    }

    private String toMarathiDigits(long number) {
        char[] digits = {'०', '१', '२', '३', '४', '५', '६', '७', '८', '९'};
        String raw = String.valueOf(number);
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            sb.append(ch >= '0' && ch <= '9' ? digits[ch - '0'] : ch);
        }
        return sb.toString();
    }

    private String nfc(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC);
    }
}
