<?php
declare(strict_types=1);

namespace InwardOutward;

use PDO;

final class AccountProvisioner
{
    private const MARATHI_NUMBERS = [
        '१', '२', '३', '४', '५', '६', '७', '८', '९', '१०',
        '११', '१२', '१३', '१४', '१५',
    ];

    public static function regionPrefix(string $regionName): string
    {
        $name = trim($regionName);
        $lower = mb_strtolower($name, 'UTF-8');
        if ($lower === 'नाशिक' || $lower === 'nashik') {
            return 'nashik';
        }

        $latinName = $name;
        if (class_exists(\Transliterator::class)) {
            $transliterator = \Transliterator::create('Any-Latin; Latin-ASCII');
            $latinName = $transliterator?->transliterate($name) ?? $name;
        }
        $slug = strtolower(trim((string) preg_replace('/[^a-z0-9]+/', '-', $latinName), '-'));
        if ($slug !== '') {
            return substr($slug, 0, 24);
        }

        return 'region-' . substr(hash('sha256', $lower), 0, 8);
    }

    public static function regionGroupKey(string $regionName): string
    {
        return self::regionPrefix($regionName);
    }

    public static function nextOfficeNumber(PDO $db, string $regionName): int
    {
        $rows = $db->query('SELECT `क्षेत्राचे_नाव` FROM `क्षेत्रे`')->fetchAll(PDO::FETCH_COLUMN);
        $groupKey = self::regionGroupKey($regionName);
        $officeCount = count(array_filter(
            $rows,
            fn(string $name): bool => self::regionGroupKey($name) === $groupKey,
        ));
        return 100 + $officeCount;
    }

    public static function usersForOffice(
        string $regionName,
        string $regionId,
        int $officeNumber,
    ): array {
        $officePrefix = self::regionPrefix($regionName) . '-' . $officeNumber;
        $users = [
            [
                'username' => $officePrefix . '-inward',
                'role' => 'INWARD',
                'displayName' => 'आवक विभाग (' . $regionName . ')',
                'karyasan' => null,
                'regionId' => $regionId,
            ],
            [
                'username' => $officePrefix . '-outward',
                'role' => 'OUTWARD',
                'displayName' => 'जावक विभाग (' . $regionName . ')',
                'karyasan' => null,
                'regionId' => $regionId,
            ],
        ];

        foreach (self::MARATHI_NUMBERS as $headIndex => $headNumber) {
            $head = 'कार्यासन क्र. ' . $headNumber;
            $headId = $headIndex + 1;
            $users[] = [
                'username' => $officePrefix . '-karyasan' . $headId,
                'role' => 'KARYASAN',
                'displayName' => $head . ' (' . $regionName . ')',
                'karyasan' => $head,
                'regionId' => $regionId,
            ];

            foreach (self::MARATHI_NUMBERS as $subIndex => $subNumber) {
                $subKaryasan = $head . ' (' . $subNumber . ')';
                $subId = $subIndex + 1;
                $users[] = [
                    'username' => $officePrefix . '-karyasan' . $headId . '(' . $subId . ')',
                    'role' => 'KARYASAN',
                    'displayName' => $subKaryasan . ' (' . $regionName . ')',
                    'karyasan' => $subKaryasan,
                    'regionId' => $regionId,
                ];
            }
        }

        foreach ($users as &$user) {
            $user['password'] = $user['username'];
        }
        unset($user);

        return $users;
    }

    public static function fixedSubKaryasan(array $account): ?string
    {
        if (
            strtoupper((string) ($account['role'] ?? '')) !== 'KARYASAN'
            || !preg_match('/-karyasan[0-9]+\([0-9]+\)$/i', (string) ($account['username'] ?? ''))
        ) {
            return null;
        }

        $karyasan = $account['karyasan'] ?? null;
        return is_string($karyasan) && trim($karyasan) !== '' ? trim($karyasan) : null;
    }

    public static function parentKaryasan(?string $karyasan): ?string
    {
        if ($karyasan === null) {
            return null;
        }
        $parent = preg_replace('/\s+\([०-९0-9]+\)$/u', '', trim($karyasan));
        return $parent === null || $parent === '' ? $karyasan : $parent;
    }
}
