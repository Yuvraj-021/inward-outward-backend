<?php
declare(strict_types=1);

namespace InwardOutward;

use DateTimeImmutable;
use PDO;
use PDOException;
use Throwable;

require_once __DIR__ . '/AccountProvisioner.php';

final class ApiError extends \RuntimeException
{
    public function __construct(public readonly int $status, string $message)
    {
        parent::__construct($message);
    }
}

final class Api
{
    private PDO $db;
    private string $sessionFile;
    private const DEFAULT_YEAR = 2027;
    private const VALID_DECISIONS = ['APPROVED', 'REJECTED', 'RETURNED', 'PENDING'];
    private const HEADS = [
        'कार्यासन क्र. १', 'कार्यासन क्र. २', 'कार्यासन क्र. ३', 'कार्यासन क्र. ४', 'कार्यासन क्र. ५',
        'कार्यासन क्र. ६', 'कार्यासन क्र. ७', 'कार्यासन क्र. ८', 'कार्यासन क्र. ९', 'कार्यासन क्र. १०',
        'कार्यासन क्र. ११', 'कार्यासन क्र. १२', 'कार्यासन क्र. १३', 'कार्यासन क्र. १४', 'कार्यासन क्र. १५',
    ];

    public function __construct()
    {
        $dsn = getenv('DB_DSN');
        if (!$dsn) {
            $url = getenv('DB_URL') ?: 'jdbc:mysql://127.0.0.1:3306/inward_outward_db?useUnicode=true&characterEncoding=utf8';
            $url = preg_replace('/^jdbc:/', '', $url);
            $parts = parse_url($url);
            if (!$parts || empty($parts['host']) || empty($parts['path'])) {
                throw new \RuntimeException('DB_URL must be a MySQL JDBC URL or provide DB_DSN.');
            }
            $dsn = 'mysql:host=' . $parts['host']
                . (isset($parts['port']) ? ';port=' . $parts['port'] : '')
                . ';dbname=' . ltrim($parts['path'], '/')
                . ';charset=utf8mb4';
        }

        $this->db = new PDO($dsn, getenv('DB_USER') ?: 'root', getenv('DB_PASSWORD') ?: 'root@123', [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        $this->sessionFile = getenv('SESSION_FILE') ?: sys_get_temp_dir() . '/inward-outward-php-sessions.json';
    }

    public function handle(): void
    {
        $origin = getenv('APP_CORS_ORIGIN') ?: 'http://localhost:5174';
        header('Access-Control-Allow-Origin: ' . $origin);
        header('Vary: Origin');
        header('Access-Control-Allow-Headers: Authorization, Content-Type, Idempotency-Key');
        header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');
        header('Content-Type: application/json; charset=utf-8');
        if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
            http_response_code(204);
            return;
        }

        $path = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';
        $path = preg_replace('#^/api/v1#', '', $path);
        $method = $_SERVER['REQUEST_METHOD'] ?? 'GET';
        $body = $this->readBody();
        $authHeader = $this->header('Authorization');
        $user = $this->optionalUser($authHeader);

        if ($method === 'GET' && $path === '/auth/regions') {
            $this->send($this->regions());
        } elseif ($method === 'GET' && $path === '/auth/users') {
            $regionId = trim((string) ($_GET['regionId'] ?? ''));
            $users = $this->allUsers();
            $this->send(array_values(array_map(
                fn(array $u): array => $this->userInfo($u, $regionId ?: null),
                array_filter($users, fn(array $u): bool =>
                    $u['role'] === 'SUPER_ADMIN' || !$regionId || $u['regionId'] === $regionId)
            )));
        } elseif ($method === 'POST' && $path === '/auth/login') {
            $this->login($body);
        } elseif ($method === 'GET' && $path === '/auth/me') {
            $this->send($this->requireUser($authHeader));
        } elseif ($method === 'POST' && $path === '/auth/logout') {
            $this->logout($authHeader);
            http_response_code(204);
        } elseif ($method === 'GET' && $path === '/admin/regions') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->regions());
        } elseif ($method === 'POST' && $path === '/admin/regions') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->createRegion($body), 200);
        } elseif ($method === 'POST' && $path === '/admin/years') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->addYear($body));
        } elseif ($method === 'GET' && $path === '/admin/users') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->allUsers());
        } elseif ($method === 'POST' && $path === '/admin/users') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->upsertUser($body));
        } elseif ($method === 'GET' && $path === '/admin/summary') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->adminSummary());
        } elseif ($method === 'GET' && $path === '/admin/backup') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->backupData($_GET));
        } elseif (preg_match('#^/admin/regions/([^/]+)/activate-year/([0-9]+)$#', $path, $m) && $method === 'POST') {
            $this->requireSuperAdmin($authHeader);
            $this->send($this->activateYear(rawurldecode($m[1]), (int) $m[2]));
        } elseif ($method === 'GET' && $path === '/letters/next-serial') {
            $this->send($this->nextSerial($_GET, $user));
        } elseif ($method === 'POST' && $path === '/letters') {
            if (($user['role'] ?? null) === 'KARYASAN') {
                throw new ApiError(403, 'कार्यासन वापरकर्त्यास नवीन नोंद करण्याची परवानगी नाही.');
            }
            $this->send($this->createLetter($body, $this->header('Idempotency-Key'), $user));
        } elseif (preg_match('#^/letters/([0-9]+)(?:/(.*))?$#', $path, $m)) {
            $id = (int) $m[1];
            $suffix = $m[2] ?? '';
            $this->letterRoute($method, $id, $suffix, $body, $user);
        } elseif ($method === 'GET' && $path === '/letters') {
            $this->send($this->listLetters($_GET, $user));
        } elseif ($method === 'GET' && $path === '/reminders') {
            $this->send($this->reminders($user));
        } elseif ($method === 'GET' && $path === '/reports/dashboard') {
            $this->send($this->dashboard($user));
        } else {
            throw new ApiError(404, 'संसाधन सापडले नाही.');
        }
    }

    private function letterRoute(string $method, int $id, string $suffix, array $body, ?array $user): void
    {
        if ($suffix === '' && $method === 'GET') {
            $letter = $this->getLetter($id);
            $this->assertAccessible($letter, $user);
            $this->send($letter);
        } elseif ($suffix === '' && $method === 'PUT') {
            if (($user['role'] ?? null) === 'KARYASAN') {
                throw new ApiError(403, 'कार्यासन वापरकर्त्यास मूळ आवक नोंद संपादित करण्याची परवानगी नाही.');
            }
            $this->send($this->updateLetter($id, $body, $user));
        } elseif ($suffix === '' && $method === 'DELETE') {
            if (($user['role'] ?? null) === 'KARYASAN') {
                throw new ApiError(403, 'कार्यासन वापरकर्त्यास नोंद हटवण्याची परवानगी नाही.');
            }
            $this->deleteLetter($id, $user);
            http_response_code(204);
        } elseif ($suffix === 'history' && $method === 'GET') {
            $letter = $this->getLetter($id);
            $this->assertAccessible($letter, $user);
            $this->send($this->eventHistory($id));
        } elseif ($suffix === 'access-history' && $method === 'GET') {
            $letter = $this->getLetter($id);
            $this->assertAccessible($letter, $user);
            $this->send($this->accessHistory($id));
        } elseif ($suffix === 'karyasan-action' && $method === 'GET') {
            $letter = $this->getLetter($id);
            $this->assertAccessible($letter, $user);
            $this->send($this->latestAction($letter));
        } elseif ($suffix === 'karyasan-action' && $method === 'POST') {
            $this->send($this->saveKaryasanAction($id, $body, $user));
        } elseif (in_array($suffix, ['forward', 'decision', 'outward'], true) && $method === 'POST') {
            $this->send($this->workflow($id, $suffix, $body));
        } else {
            throw new ApiError(404, 'संसाधन सापडले नाही.');
        }
    }

    private function send(mixed $value, int $status = 200): void
    {
        http_response_code($status);
        echo json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_INVALID_UTF8_SUBSTITUTE);
    }

    private function readBody(): array
    {
        $raw = file_get_contents('php://input');
        if ($raw === false || $raw === '') {
            return [];
        }
        $decoded = json_decode($raw, true);
        if (!is_array($decoded)) {
            throw new ApiError(400, 'अवैध JSON विनंती.');
        }
        return $decoded;
    }

    private function header(string $name): ?string
    {
        foreach (getallheaders() ?: [] as $key => $value) {
            if (strcasecmp($key, $name) === 0) {
                return (string) $value;
            }
        }
        $serverKey = 'HTTP_' . strtoupper(str_replace('-', '_', $name));
        return isset($_SERVER[$serverKey]) ? (string) $_SERVER[$serverKey] : null;
    }

    private function requiredString(array $data, string $key, int $max = 0): string
    {
        $value = $data[$key] ?? null;
        if (!is_string($value) || trim($value) === '') {
            throw new ApiError(400, $key . ' आवश्यक आहे.');
        }
        if ($max > 0 && mb_strlen($value, 'UTF-8') > $max) {
            throw new ApiError(400, $key . ' ची कमाल लांबी ' . $max . ' अक्षरे आहे.');
        }
        return $value;
    }

    private function optionalString(array $data, string $key, int $max = 0): ?string
    {
        $value = $data[$key] ?? null;
        if ($value !== null && !is_string($value)) {
            throw new ApiError(400, $key . ' अवैध आहे.');
        }
        if ($value !== null && $max > 0 && mb_strlen($value, 'UTF-8') > $max) {
            throw new ApiError(400, $key . ' ची कमाल लांबी ' . $max . ' अक्षरे आहे.');
        }
        return $value;
    }

    private function validDate(mixed $value, string $key, bool $required = true): ?string
    {
        if (($value === null || $value === '') && !$required) {
            return null;
        }
        if (!is_string($value) || !preg_match('/^\d{4}-\d{2}-\d{2}$/', $value)) {
            throw new ApiError(400, $key . ' वैध दिनांक असणे आवश्यक आहे.');
        }
        $date = DateTimeImmutable::createFromFormat('!Y-m-d', $value);
        if (!$date || $date->format('Y-m-d') !== $value) {
            throw new ApiError(400, $key . ' वैध दिनांक असणे आवश्यक आहे.');
        }
        return $value;
    }

    private function nfc(?string $value): ?string
    {
        if ($value === null || !class_exists(\Normalizer::class)) {
            return $value;
        }
        $normalized = \Normalizer::normalize($value, \Normalizer::FORM_C);
        return $normalized === false ? $value : $normalized;
    }

    private function token(?string $header): ?string
    {
        if ($header === null || trim($header) === '') {
            return null;
        }
        $trimmed = trim($header);
        return preg_match('/^Bearer\s+/i', $trimmed) ? trim(substr($trimmed, 7)) : $trimmed;
    }

    private function sessions(bool $write = false, ?string $token = null, ?array $user = null): array
    {
        $dir = dirname($this->sessionFile);
        if (!is_dir($dir) && !mkdir($dir, 0700, true) && !is_dir($dir)) {
            throw new \RuntimeException('Unable to create session storage directory.');
        }
        $handle = fopen($this->sessionFile, 'c+');
        if ($handle === false) {
            throw new \RuntimeException('Unable to open session storage.');
        }
        chmod($this->sessionFile, 0600);
        try {
            if (!flock($handle, $write ? LOCK_EX : LOCK_SH)) {
                throw new \RuntimeException('Unable to lock session storage.');
            }
            $contents = stream_get_contents($handle);
            $sessions = $contents ? json_decode($contents, true) : [];
            if (!is_array($sessions)) {
                throw new \RuntimeException('Session storage contains invalid JSON.');
            }
            if ($write) {
                if ($token !== null && $user !== null) {
                    $sessions[$token] = $user;
                } elseif ($token !== null) {
                    unset($sessions[$token]);
                }
                rewind($handle);
                if (!ftruncate($handle, 0) || fwrite($handle, json_encode($sessions, JSON_UNESCAPED_UNICODE)) === false) {
                    throw new \RuntimeException('Unable to persist session storage.');
                }
                fflush($handle);
            }
            flock($handle, LOCK_UN);
            return $sessions;
        } finally {
            fclose($handle);
        }
    }

    private function optionalUser(?string $header): ?array
    {
        $token = $this->token($header);
        return $token === null ? null : ($this->sessions()[$token] ?? null);
    }

    private function requireUser(?string $header): array
    {
        $user = $this->optionalUser($header);
        if ($user === null) {
            throw new ApiError(401, 'कृपया पुन्हा लॉगिन करा.');
        }
        return $user;
    }

    private function requireSuperAdmin(?string $header): array
    {
        $user = $this->requireUser($header);
        if ($user['role'] !== 'SUPER_ADMIN') {
            throw new ApiError(403, 'ही सुविधा फक्त सुपर अॅडमिनसाठी उपलब्ध आहे.');
        }
        return $user;
    }

    private function login(array $body): void
    {
        $username = trim($this->requiredString($body, 'username'));
        $password = $this->requiredString($body, 'password');
        $statement = $this->db->prepare('SELECT `वापरकर्ता_आयडी` AS username, `पासवर्ड` AS password, `भूमिका` AS role, `प्रदर्शित_नाव` AS displayName, `कार्यासन` AS karyasan, `क्षेत्र_आयडी` AS regionId FROM `वापरकर्ते` WHERE LOWER(`वापरकर्ता_आयडी`) = LOWER(?) LIMIT 1');
        $statement->execute([$username]);
        $account = $statement->fetch();
        if (!$account || $account['password'] !== $password) {
            throw new ApiError(401, 'वापरकर्ता आयडी किंवा पासवर्ड चुकीचा आहे.');
        }
        $regionId = $account['role'] === 'SUPER_ADMIN' && !empty($body['regionId'])
            ? (string) $body['regionId']
            : $account['regionId'];
        $subKaryasan = AccountProvisioner::fixedSubKaryasan($account)
            ?? ($account['role'] === 'KARYASAN' && !empty($body['subKaryasan'])
                ? trim((string) $body['subKaryasan'])
                : null);
        $user = $this->userInfo($account, $regionId, $subKaryasan);
        $token = self::uuid();
        $this->sessions(true, $token, $user);
        $this->send(['token' => $token, 'user' => $user]);
    }

    private function logout(?string $header): void
    {
        $token = $this->token($header);
        if ($token !== null && isset($this->sessions()[$token])) {
            $this->sessions(true, $token);
        }
    }

    private function userInfo(array $account, ?string $regionOverride = null, ?string $subKaryasan = null): array
    {
        $region = $this->region($regionOverride ?: ($account['regionId'] ?? null));
        $fixedSubKaryasan = AccountProvisioner::fixedSubKaryasan($account);
        $subKaryasan = $fixedSubKaryasan ?? $subKaryasan;
        $karyasan = $fixedSubKaryasan === null
            ? $account['karyasan']
            : AccountProvisioner::parentKaryasan($fixedSubKaryasan);
        return [
            'username' => $account['username'],
            'role' => $account['role'],
            'displayName' => $subKaryasan ?: $account['displayName'],
            'karyasan' => $karyasan,
            'regionId' => $region['id'],
            'regionName' => $region['regionName'],
            'officeName' => $region['officeName'],
            'activeYear' => $region['activeYear'],
            'subKaryasan' => $subKaryasan,
        ];
    }

    private static function uuid(): string
    {
        $bytes = random_bytes(16);
        $bytes[6] = chr((ord($bytes[6]) & 0x0f) | 0x40);
        $bytes[8] = chr((ord($bytes[8]) & 0x3f) | 0x80);
        $hex = bin2hex($bytes);
        return substr($hex, 0, 8) . '-' . substr($hex, 8, 4) . '-' . substr($hex, 12, 4) . '-' . substr($hex, 16, 4) . '-' . substr($hex, 20);
    }

    private function regions(): array
    {
        $rows = $this->db->query('SELECT `आयडी` AS id, `कार्यालयाचे_नाव` AS officeName, `क्षेत्राचे_नाव` AS regionName, `सक्रिय_वर्ष` AS activeYear FROM `क्षेत्रे`')->fetchAll();
        foreach ($rows as &$row) {
            $years = $this->db->prepare('SELECT `वर्ष` FROM `वर्षे` WHERE `क्षेत्र_आयडी` = ? ORDER BY `वर्ष`');
            $years->execute([$row['id']]);
            $row['activeYear'] = (int) $row['activeYear'];
            $row['years'] = array_map('intval', $years->fetchAll(PDO::FETCH_COLUMN));
        }
        return $rows;
    }

    private function region(?string $regionId): array
    {
        if ($regionId !== null && trim($regionId) !== '') {
            $statement = $this->db->prepare('SELECT `आयडी` AS id, `कार्यालयाचे_नाव` AS officeName, `क्षेत्राचे_नाव` AS regionName, `सक्रिय_वर्ष` AS activeYear FROM `क्षेत्रे` WHERE `आयडी` = ?');
            $statement->execute([trim($regionId)]);
            $row = $statement->fetch();
            if ($row) {
                $row['activeYear'] = (int) $row['activeYear'];
                return $row;
            }
        }
        $row = $this->db->query('SELECT `आयडी` AS id, `कार्यालयाचे_नाव` AS officeName, `क्षेत्राचे_नाव` AS regionName, `सक्रिय_वर्ष` AS activeYear FROM `क्षेत्रे` ORDER BY `आयडी` LIMIT 1')->fetch();
        if (!$row) {
            throw new ApiError(500, 'कोणतेही क्षेत्र उपलब्ध नाही.');
        }
        $row['activeYear'] = (int) $row['activeYear'];
        return $row;
    }

    private function yearId(string $regionId, int $year): int
    {
        $statement = $this->db->prepare('SELECT `आयडी` FROM `वर्षे` WHERE `क्षेत्र_आयडी` = ? AND `वर्ष` = ?');
        $statement->execute([$regionId, $year]);
        $id = $statement->fetchColumn();
        if ($id === false) {
            throw new ApiError(400, 'निवडलेले वर्ष या क्षेत्रासाठी तयार केलेले नाही.');
        }
        return (int) $id;
    }

    private function yearValue(int $yearId): int
    {
        $statement = $this->db->prepare('SELECT `वर्ष` FROM `वर्षे` WHERE `आयडी` = ?');
        $statement->execute([$yearId]);
        $value = $statement->fetchColumn();
        return $value === false ? self::DEFAULT_YEAR : (int) $value;
    }

    private function allUsers(): array
    {
        $rows = $this->db->query('SELECT `वापरकर्ता_आयडी` AS username, `पासवर्ड` AS password, `भूमिका` AS role, `प्रदर्शित_नाव` AS displayName, `कार्यासन` AS karyasan, `क्षेत्र_आयडी` AS regionId FROM `वापरकर्ते` ORDER BY `आयडी`')->fetchAll();
        return $rows;
    }

    private function createRegion(array $body): array
    {
        $office = trim($this->requiredString($body, 'officeName'));
        $name = trim($this->requiredString($body, 'regionName'));
        $year = isset($body['year']) && is_numeric($body['year']) && (int) $body['year'] >= 2000 && (int) $body['year'] <= 2100
            ? (int) $body['year']
            : self::DEFAULT_YEAR;
        $slug = AccountProvisioner::regionPrefix($name);
        $id = $slug . '-' . substr(str_replace('-', '', self::uuid()), 0, 6);
        $this->db->beginTransaction();
        try {
            $insert = $this->db->prepare('INSERT INTO `क्षेत्रे` (`आयडी`, `कार्यालयाचे_नाव`, `क्षेत्राचे_नाव`, `सक्रिय_वर्ष`) VALUES (?, ?, ?, ?)');
            $insert->execute([$id, $office, $name, $year]);
            $insertYear = $this->db->prepare('INSERT INTO `वर्षे` (`क्षेत्र_आयडी`, `वर्ष`, `सक्रिय_आहे`) VALUES (?, ?, 1)');
            $insertYear->execute([$id, $year]);
            $officeNumber = AccountProvisioner::nextOfficeNumber($this->db, $name);
            $insertUser = $this->db->prepare('INSERT INTO `वापरकर्ते` (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`) VALUES (?, ?, ?, ?, ?, ?)');
            foreach (AccountProvisioner::usersForOffice($name, $id, $officeNumber) as $account) {
                $insertUser->execute([
                    $account['username'],
                    $account['password'],
                    $account['role'],
                    $account['displayName'],
                    $account['karyasan'],
                    $account['regionId'],
                ]);
            }
            $this->db->commit();
        } catch (Throwable $error) {
            $this->db->rollBack();
            throw $error;
        }
        foreach ($this->regions() as $region) {
            if ($region['id'] === $id) {
                return $region;
            }
        }
        throw new \RuntimeException('Created region could not be loaded.');
    }

    private function addYear(array $body): array
    {
        $regionId = $this->requiredString($body, 'regionId');
        $year = isset($body['year']) && is_numeric($body['year']) ? (int) $body['year'] : 0;
        $active = (bool) ($body['setActive'] ?? false);
        if ($year < 2000 || $year > 2100) {
            throw new ApiError(400, 'अवैध वर्ष.');
        }
        $region = $this->getRegionRow($regionId);
        $this->db->beginTransaction();
        try {
            $find = $this->db->prepare('SELECT `आयडी` FROM `वर्षे` WHERE `क्षेत्र_आयडी` = ? AND `वर्ष` = ?');
            $find->execute([$regionId, $year]);
            $id = $find->fetchColumn();
            if ($id === false) {
                $insert = $this->db->prepare('INSERT INTO `वर्षे` (`क्षेत्र_आयडी`, `वर्ष`, `सक्रिय_आहे`) VALUES (?, ?, 0)');
                $insert->execute([$regionId, $year]);
                $id = (int) $this->db->lastInsertId();
            }
            if ($active) {
                $deactivate = $this->db->prepare('UPDATE `वर्षे` SET `सक्रिय_आहे` = 0 WHERE `क्षेत्र_आयडी` = ? AND `आयडी` <> ?');
                $deactivate->execute([$regionId, $id]);
                $this->db->prepare('UPDATE `वर्षे` SET `सक्रिय_आहे` = 1 WHERE `आयडी` = ?')->execute([$id]);
                $this->db->prepare('UPDATE `क्षेत्रे` SET `सक्रिय_वर्ष` = ? WHERE `आयडी` = ?')->execute([$year, $regionId]);
            }
            $this->db->commit();
        } catch (Throwable $error) {
            $this->db->rollBack();
            throw $error;
        }
        return $this->region($region['id']);
    }

    private function activateYear(string $regionId, int $year): array
    {
        $region = $this->getRegionRow($regionId);
        $yearId = $this->findYearId($regionId, $year);
        if ($yearId === null) {
            throw new ApiError(400, 'हे वर्ष अद्याप तयार केलेले नाही. प्रथम वर्ष तयार करा.');
        }
        $this->db->beginTransaction();
        try {
            $this->db->prepare('UPDATE `वर्षे` SET `सक्रिय_आहे` = 0 WHERE `क्षेत्र_आयडी` = ?')->execute([$regionId]);
            $this->db->prepare('UPDATE `वर्षे` SET `सक्रिय_आहे` = 1 WHERE `आयडी` = ?')->execute([$yearId]);
            $this->db->prepare('UPDATE `क्षेत्रे` SET `सक्रिय_वर्ष` = ? WHERE `आयडी` = ?')->execute([$year, $regionId]);
            $this->db->commit();
        } catch (Throwable $error) {
            $this->db->rollBack();
            throw $error;
        }
        return $this->region($region['id']);
    }

    private function getRegionRow(string $regionId): array
    {
        $statement = $this->db->prepare('SELECT `आयडी` AS id, `कार्यालयाचे_नाव` AS officeName, `क्षेत्राचे_नाव` AS regionName, `सक्रिय_वर्ष` AS activeYear FROM `क्षेत्रे` WHERE `आयडी` = ?');
        $statement->execute([$regionId]);
        $row = $statement->fetch();
        if (!$row) {
            throw new ApiError(404, 'क्षेत्र सापडले नाही.');
        }
        $row['activeYear'] = (int) $row['activeYear'];
        return $row;
    }

    private function findYearId(string $regionId, int $year): ?int
    {
        $statement = $this->db->prepare('SELECT `आयडी` FROM `वर्षे` WHERE `क्षेत्र_आयडी` = ? AND `वर्ष` = ?');
        $statement->execute([$regionId, $year]);
        $id = $statement->fetchColumn();
        return $id === false ? null : (int) $id;
    }

    private function upsertUser(array $body): array
    {
        $username = strtolower(trim($this->requiredString($body, 'username')));
        $password = $username;
        $role = strtoupper($this->requiredString($body, 'role'));
        $displayName = trim($this->requiredString($body, 'displayName'));
        $karyasan = trim((string) ($body['karyasan'] ?? '')) ?: null;
        $region = $this->region(isset($body['regionId']) ? (string) $body['regionId'] : null);
        $existing = $this->db->prepare('SELECT `आयडी` FROM `वापरकर्ते` WHERE LOWER(`वापरकर्ता_आयडी`) = LOWER(?)');
        $existing->execute([$username]);
        $id = $existing->fetchColumn();
        if ($id !== false) {
            $statement = $this->db->prepare('UPDATE `वापरकर्ते` SET `पासवर्ड` = ?, `भूमिका` = ?, `प्रदर्शित_नाव` = ?, `कार्यासन` = ?, `क्षेत्र_आयडी` = ? WHERE `आयडी` = ?');
            $statement->execute([$password, $role, $displayName, $karyasan, $region['id'], $id]);
        } else {
            $statement = $this->db->prepare('INSERT INTO `वापरकर्ते` (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`) VALUES (?, ?, ?, ?, ?, ?)');
            $statement->execute([$username, $password, $role, $displayName, $karyasan, $region['id']]);
        }
        $lookup = $this->db->prepare('SELECT `वापरकर्ता_आयडी` AS username, `पासवर्ड` AS password, `भूमिका` AS role, `प्रदर्शित_नाव` AS displayName, `कार्यासन` AS karyasan, `क्षेत्र_आयडी` AS regionId FROM `वापरकर्ते` WHERE LOWER(`वापरकर्ता_आयडी`) = LOWER(?)');
        $lookup->execute([$username]);
        $saved = $lookup->fetch();
        if (!$saved) {
            throw new \RuntimeException('Saved user could not be loaded.');
        }
        return $saved;
    }

    private function nextSerial(array $query, ?array $user): array
    {
        $type = strtoupper(trim((string) ($query['type'] ?? 'INWARD')));
        if (!in_array($type, ['INWARD', 'OUTWARD'], true)) {
            throw new ApiError(400, 'अवैध नोंदवही प्रकार');
        }
        $region = $this->region($user['regionId'] ?? null);
        $yearId = $this->yearId($region['id'], $region['activeYear']);
        $date = $this->validDate($query['date'] ?? null, 'date', false) ?? date('Y-m-d');
        $sequenceYear = $region['activeYear'];
        $statement = $this->db->prepare('SELECT `पुढील_क्रमांक` FROM `नोंदवही_क्रम` WHERE `क्षेत्र_आयडी` = ? AND `वर्ष_आयडी` = ? AND `नोंदवही_प्रकार` = ? AND `नोंदणी_वर्ष` = ?');
        $statement->execute([$region['id'], $yearId, $type, $sequenceYear]);
        $number = $statement->fetchColumn();
        return ['serialNumber' => self::marathiDigits((int) ($number === false ? 1 : $number)), 'receivedDate' => $date, 'year' => $region['activeYear']];
    }

    private static function marathiDigits(int $number): string
    {
        return strtr((string) $number, ['0' => '०', '1' => '१', '2' => '२', '3' => '३', '4' => '४', '5' => '५', '6' => '६', '7' => '७', '8' => '८', '9' => '९']);
    }

    private function createLetter(array $body, ?string $idem, ?array $user): array
    {
        $this->validateLetter($body, false);
        if ($idem !== null && trim($idem) !== '') {
            $prior = $this->db->prepare('SELECT `पत्र_आयडी` FROM `पुनरावृत्ती_नोंदी` WHERE `पुनरावृत्ती_की` = ?');
            $prior->execute([$idem]);
            $priorId = $prior->fetchColumn();
            if ($priorId !== false) {
                return $this->getLetter((int) $priorId);
            }
        }
        $rawType = $body['registerType'] ?? '';
        if ($rawType !== '' && !in_array($rawType, ['INWARD', 'OUTWARD'], true)) {
            throw new ApiError(400, 'अवैध नोंदवही प्रकार');
        }
        $type = strtoupper(trim((string) $rawType));
        if (!in_array($type, ['INWARD', 'OUTWARD'], true)) {
            throw new ApiError(400, 'अवैध नोंदवही प्रकार');
        }
        $region = $this->region($user['regionId'] ?? null);
        $yearId = $this->yearId($region['id'], $region['activeYear']);
        $receivedDate = $this->validDate($body['receivedDate'] ?? null, 'receivedDate', false) ?? date('Y-m-d');
        $this->db->beginTransaction();
        try {
            $ensure = $this->db->prepare('INSERT IGNORE INTO `नोंदवही_क्रम` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `नोंदवही_प्रकार`, `नोंदणी_वर्ष`, `पुढील_क्रमांक`) VALUES (?, ?, ?, ?, 1)');
            $ensure->execute([$region['id'], $yearId, $type, $region['activeYear']]);
            $sequence = $this->db->prepare('SELECT `आयडी`, `पुढील_क्रमांक` FROM `नोंदवही_क्रम` WHERE `क्षेत्र_आयडी` = ? AND `वर्ष_आयडी` = ? AND `नोंदवही_प्रकार` = ? AND `नोंदणी_वर्ष` = ? FOR UPDATE');
            $sequence->execute([$region['id'], $yearId, $type, $region['activeYear']]);
            $seq = $sequence->fetch();
            if (!$seq) {
                throw new \RuntimeException('Sequence row missing.');
            }
            $number = (int) $seq['पुढील_क्रमांक'];
            $this->db->prepare('UPDATE `नोंदवही_क्रम` SET `पुढील_क्रमांक` = ? WHERE `आयडी` = ?')->execute([$number + 1, $seq['आयडी']]);
            $insert = $this->db->prepare('INSERT INTO `पत्रे` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `अनुक्रमांक`, `नोंदवही_प्रकार`, `पत्र_क्रमांक`, `पत्र_दिनांक`, `नोंदणी_दिनांक`, `प्रेषक_किंवा_प्राप्तकर्ता`, `पत्र_प्रकार`, `कार्यासन`, `विषय`, `तपशील`, `प्राधान्य`, `स्थिती`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)');
            $insert->execute([
                $region['id'], $yearId, self::marathiDigits($number), $type,
                $this->nfc($body['letterNumber']), $body['letterDate'], $receivedDate,
                $this->nfc($body['sender']), $this->nfc($body['letterType']), $this->nfc($body['karyasan']),
                $this->nfc($body['subject']), $this->nfc($body['details'] ?? ''), $this->nfc($body['priority']),
                $type === 'INWARD' ? 'PENDING' : 'DISPATCHED',
            ]);
            $id = (int) $this->db->lastInsertId();
            if ($type === 'INWARD') {
                $this->addAccess($id, $this->nfc($body['karyasan']), 'ACTIVE');
            }
            $this->addEvent($id, 'CREATED', null, $this->nfc($body['karyasan']), null, 'नोंद तयार केली', $user['displayName'] ?? 'SYSTEM');
            if ($idem !== null && trim($idem) !== '') {
                $this->db->prepare('INSERT INTO `पुनरावृत्ती_नोंदी` (`पुनरावृत्ती_की`, `पत्र_आयडी`) VALUES (?, ?)')->execute([$idem, $id]);
            }
            $this->db->commit();
        } catch (Throwable $error) {
            if ($this->db->inTransaction()) {
                $this->db->rollBack();
            }
            if ($idem !== null && trim($idem) !== '' && $error instanceof PDOException && (string) $error->getCode() === '23000') {
                $prior = $this->db->prepare('SELECT `पत्र_आयडी` FROM `पुनरावृत्ती_नोंदी` WHERE `पुनरावृत्ती_की` = ?');
                $prior->execute([$idem]);
                $priorId = $prior->fetchColumn();
                if ($priorId !== false) {
                    return $this->getLetter((int) $priorId);
                }
            }
            throw $error;
        }
        return $this->getLetter($id);
    }

    private function eventHistory(int $id): array
    {
        $statement = $this->db->prepare('SELECT `आयडी` AS id, `पत्र_आयडी` AS letterId, `घटनेचा_प्रकार` AS eventType, `मागील_कार्यासन` AS fromKaryasan, `पुढील_कार्यासन` AS toKaryasan, `निर्णय` AS decision, `शेरा` AS remarks, `कर्ता` AS actor, `तयार_केले` AS createdAt FROM `पत्र_इतिहास` WHERE `पत्र_आयडी` = ? ORDER BY `तयार_केले` ASC');
        $statement->execute([$id]);
        $rows = $statement->fetchAll();
        foreach ($rows as &$row) {
            $row['id'] = (int) $row['id'];
            $row['letterId'] = (int) $row['letterId'];
            $row['createdAt'] = self::isoTimestamp($row['createdAt']);
        }
        return $rows;
    }

    private function accessHistory(int $id): array
    {
        $statement = $this->db->prepare('SELECT `आयडी` AS id, `पत्र_आयडी` AS letterId, `कार्यासन` AS karyasan, `प्रवेश_स्तर` AS accessLevel, `प्रदान_दिनांक` AS grantedAt, `रद्द_दिनांक` AS revokedAt FROM `कार्यासन_प्रवेश` WHERE `पत्र_आयडी` = ? ORDER BY `प्रदान_दिनांक` ASC');
        $statement->execute([$id]);
        $rows = $statement->fetchAll();
        foreach ($rows as &$row) {
            $row['id'] = (int) $row['id'];
            $row['letterId'] = (int) $row['letterId'];
            $row['grantedAt'] = self::isoTimestamp($row['grantedAt']);
            $row['revokedAt'] = self::isoTimestamp($row['revokedAt']);
        }
        return $rows;
    }

    private function saveKaryasanAction(int $id, array $body, ?array $user): array
    {
        $letter = $this->getLetter($id);
        $this->assertAccessible($letter, $user);
        $decision = strtoupper(trim($this->requiredString($body, 'decision')));
        if (!in_array($decision, self::VALID_DECISIONS, true)) {
            throw new ApiError(400, 'अवैध कार्यवाही स्थिती');
        }
        $enabled = $decision === 'PENDING' && (bool) ($body['reminderEnabled'] ?? false);
        $reminderDate = $this->validDate($body['reminderDate'] ?? null, 'reminderDate', false);
        if ($enabled && $reminderDate === null) {
            throw new ApiError(400, 'स्मरणपत्रासाठी दिनांक निवडा.');
        }
        $actionDate = $this->validDate($body['actionDate'] ?? null, 'actionDate', false) ?? date('Y-m-d');
        $reminderDate = $enabled ? $reminderDate : '';
        $remarks = $this->nfc(trim((string) ($body['remarks'] ?? '')));
        $encoded = '[[ACTION_DATE=' . $actionDate . '|REMINDER_ENABLED=' . ($enabled ? 'true' : 'false')
            . '|REMINDER_DATE=' . $reminderDate . "]]\n" . $remarks;
        $actor = $user['displayName'] ?? 'कार्यालय वापरकर्ता';
        $this->db->beginTransaction();
        try {
            $this->updateLetterFields($id, ['status' => $decision], ['status'], $letter['version']);
            $this->addEvent($id, 'KARYASAN_ACTION', $letter['karyasan'], $letter['karyasan'], $decision, $encoded, $actor);
            $this->db->commit();
        } catch (Throwable $error) {
            if ($this->db->inTransaction()) {
                $this->db->rollBack();
            }
            throw $error;
        }
        return $this->actionMap($id, $actionDate, $decision, $remarks, $enabled, $reminderDate, $actor);
    }

    private function latestAction(array $letter): array
    {
        $events = $this->eventHistory($letter['id']);
        for ($i = count($events) - 1; $i >= 0; $i--) {
            $event = $events[$i];
            if ($event['eventType'] !== 'KARYASAN_ACTION') {
                continue;
            }
            $raw = $event['remarks'] ?? '';
            if (preg_match('/^\[\[ACTION_DATE=([^|]*)\|REMINDER_ENABLED=([^|]*)\|REMINDER_DATE=([^\]]*)\]\]\n?(.*)$/s', $raw, $match)) {
                return $this->actionMap(
                    $letter['id'],
                    $match[1],
                    $event['decision'] ?? $letter['status'],
                    $match[4],
                    $match[2] === 'true',
                    $match[3],
                    $event['actor']
                );
            }
            return $this->actionMap($letter['id'], date('Y-m-d'), $event['decision'] ?? $letter['status'], $raw, false, '', $event['actor']);
        }
        return $this->actionMap($letter['id'], date('Y-m-d'), $letter['status'], '', false, '', '');
    }

    private function actionMap(int $id, ?string $date, ?string $decision, ?string $remarks, bool $enabled, ?string $reminder, ?string $actor): array
    {
        return [
            'letterId' => $id,
            'actionDate' => $date ?? '',
            'decision' => $decision ?? 'PENDING',
            'remarks' => $remarks ?? '',
            'reminderEnabled' => $enabled,
            'reminderDate' => $reminder ?? '',
            'actor' => $actor ?? '',
        ];
    }

    private function reminders(?array $user): array
    {
        $rows = $this->lettersOfType('INWARD');
        if ($user && $user['role'] !== 'SUPER_ADMIN') {
            $region = $this->region($user['regionId']);
            $rows = array_values(array_filter($rows, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], $region['activeYear'])));
        }
        $today = date('Y-m-d');
        $result = [];
        foreach ($rows as $letter) {
            if (($letter['status'] ?? '') !== 'PENDING'
                || ($user && $user['role'] === 'KARYASAN' && !$this->belongsToUserKaryasan($letter['karyasan'], $user))) {
                continue;
            }
            $action = $this->latestAction($letter);
            $reminderDate = $action['reminderDate'];
            if (!$action['reminderEnabled'] || $reminderDate === '') {
                continue;
            }
            $this->validDate($reminderDate, 'reminderDate');
            $result[] = [
                'letterId' => $letter['id'],
                'serialNumber' => $letter['serialNumber'],
                'letterNumber' => $letter['letterNumber'],
                'letterDate' => $letter['letterDate'],
                'receivedDate' => $letter['receivedDate'],
                'sender' => $letter['sender'],
                'letterType' => $letter['letterType'],
                'karyasan' => $letter['karyasan'],
                'subject' => $letter['subject'],
                'status' => $letter['status'],
                'actionDate' => $action['actionDate'],
                'remarks' => $action['remarks'],
                'reminderDate' => $reminderDate,
                'urgency' => $reminderDate < $today ? 'OVERDUE' : ($reminderDate === $today ? 'TODAY' : 'UPCOMING'),
            ];
        }
        usort($result, fn(array $a, array $b): int => strcmp($a['reminderDate'], $b['reminderDate']));
        return $result;
    }

    private function lettersOfType(string $type): array
    {
        $statement = $this->db->prepare('SELECT `आयडी` FROM `पत्रे` WHERE `नोंदवही_प्रकार` = ? ORDER BY `तयार_केले` DESC');
        $statement->execute([$type]);
        return array_map(fn(array $row): array => $this->getLetter((int) $row['आयडी']), $statement->fetchAll());
    }

    private function dashboard(?array $user): array
    {
        $inward = $this->lettersOfType('INWARD');
        $outward = $this->lettersOfType('OUTWARD');
        if ($user && $user['role'] !== 'SUPER_ADMIN') {
            $region = $this->region($user['regionId']);
            $inward = array_values(array_filter($inward, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], $region['activeYear'])));
            $outward = array_values(array_filter($outward, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], $region['activeYear'])));
        }
        $today = date('Y-m-d');
        $due = count(array_filter($this->reminders($user), fn(array $row): bool => $row['reminderDate'] <= $today));
        if ($user && $user['role'] === 'KARYASAN') {
            $mine = array_values(array_filter($inward, fn(array $letter): bool => $this->belongsToUserKaryasan($letter['karyasan'], $user)));
            $grouped = [];
            foreach ($mine as $letter) {
                $grouped[$letter['karyasan']][] = $letter;
            }
            return [
                'scope' => 'KARYASAN',
                'karyasan' => $user['karyasan'],
                'totalInward' => count($mine),
                'totalOutward' => 0,
                'pending' => $this->countStatus($mine, 'PENDING'),
                'completed' => $this->countStatus($mine, 'APPROVED'),
                'rejected' => $this->countStatus($mine, 'REJECTED'),
                'returned' => $this->countStatus($mine, 'RETURNED'),
                'remindersDue' => $due,
                'byKaryasan' => array_map(fn(string $name, array $letters): array => $this->groupStats($name, $letters), array_keys($grouped), array_values($grouped)),
            ];
        }
        $byHead = [];
        foreach (self::HEADS as $head) {
            $group = array_values(array_filter($inward, fn(array $letter): bool => $this->belongsToHeadKaryasan($letter['karyasan'], $head)));
            $byHead[] = $this->groupStats($head, $group);
        }
        return [
            'scope' => 'REGION',
            'totalInward' => count($inward),
            'totalOutward' => count($outward),
            'pending' => $this->countStatus($inward, 'PENDING'),
            'completed' => $this->countStatus($inward, 'APPROVED'),
            'remindersDue' => $due,
            'byKaryasan' => $byHead,
        ];
    }

    private function groupStats(string $name, array $letters): array
    {
        return [
            'name' => $name,
            'total' => count($letters),
            'pending' => $this->countStatus($letters, 'PENDING'),
            'approved' => $this->countStatus($letters, 'APPROVED'),
            'other' => count(array_filter($letters, fn(array $letter): bool => in_array($letter['status'], ['REJECTED', 'RETURNED'], true))),
        ];
    }

    private function countStatus(array $letters, string $status): int
    {
        return count(array_filter($letters, fn(array $letter): bool => $letter['status'] === $status));
    }

    private function adminSummary(): array
    {
        $inward = $this->lettersOfType('INWARD');
        $outward = $this->lettersOfType('OUTWARD');
        $byRegion = [];
        foreach ($this->regions() as $region) {
            $in = array_values(array_filter($inward, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], null)));
            $out = array_values(array_filter($outward, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], null)));
            $byRegion[] = [
                'regionId' => $region['id'],
                'officeName' => $region['officeName'],
                'regionName' => $region['regionName'],
                'activeYear' => $region['activeYear'],
                'years' => $region['years'],
                'totalInward' => count($in),
                'totalOutward' => count($out),
                'pending' => $this->countStatus($in, 'PENDING'),
                'approved' => $this->countStatus($in, 'APPROVED'),
                'other' => count(array_filter($in, fn(array $l): bool => in_array($l['status'], ['REJECTED', 'RETURNED'], true))),
            ];
        }
        return [
            'totalRegions' => count($this->regions()),
            'totalUsers' => count($this->allUsers()),
            'totalInward' => count($inward),
            'totalOutward' => count($outward),
            'pending' => $this->countStatus($inward, 'PENDING'),
            'approved' => $this->countStatus($inward, 'APPROVED'),
            'other' => count(array_filter($inward, fn(array $l): bool => in_array($l['status'], ['REJECTED', 'RETURNED'], true))),
            'byRegion' => $byRegion,
        ];
    }

    private function backupData(array $query): array
    {
        $period = strtoupper(trim((string) ($query['period'] ?? 'MONTHLY')));
        $region = $this->region(isset($query['regionId']) ? (string) $query['regionId'] : null);
        $targetYear = isset($query['year']) && is_numeric($query['year']) ? (int) $query['year'] : $region['activeYear'];
        $today = new DateTimeImmutable('today');
        if ($period === 'WEEKLY') {
            $start = $today->modify('-6 days');
            $end = $today;
            $label = 'साप्ताहिक बॅकअप (' . $start->format('Y-m-d') . ' ते ' . $end->format('Y-m-d') . ')';
        } elseif ($period === 'YEARLY') {
            $start = new DateTimeImmutable($targetYear . '-01-01');
            $end = new DateTimeImmutable($targetYear . '-12-31');
            $label = 'वार्षिक बॅकअप (' . $targetYear . ')';
        } else {
            $month = isset($query['month']) && is_numeric($query['month']) && (int) $query['month'] >= 1 && (int) $query['month'] <= 12
                ? (int) $query['month']
                : (int) $today->format('n');
            $start = new DateTimeImmutable(sprintf('%04d-%02d-01', $targetYear, $month));
            $end = $start->modify('last day of this month');
            $label = sprintf('मासिक बॅकअप (%04d-%02d)', $targetYear, $month);
        }
        $filter = function (array $letters) use ($region, $targetYear, $start, $end): array {
            return array_values(array_filter($letters, function (array $letter) use ($region, $targetYear, $start, $end): bool {
                $received = $letter['receivedDate'];
                return $this->matchesScope($letter, $region['id'], $targetYear)
                    && $received !== null && $received >= $start->format('Y-m-d') && $received <= $end->format('Y-m-d');
            }));
        };
        $inward = $filter($this->lettersOfType('INWARD'));
        $outward = $filter($this->lettersOfType('OUTWARD'));
        return [
            'period' => $period,
            'periodLabel' => $label,
            'generatedAt' => $today->format('Y-m-d'),
            'officeName' => $region['officeName'],
            'regionName' => $region['regionName'],
            'year' => $targetYear,
            'startDate' => $start->format('Y-m-d'),
            'endDate' => $end->format('Y-m-d'),
            'inwardCount' => count($inward),
            'outwardCount' => count($outward),
            'pendingCount' => $this->countStatus($inward, 'PENDING'),
            'approvedCount' => $this->countStatus($inward, 'APPROVED'),
            'otherCount' => count(array_filter($inward, fn(array $l): bool => in_array($l['status'], ['REJECTED', 'RETURNED'], true))),
            'inward' => $inward,
            'outward' => $outward,
        ];
    }

    private function validateLetter(array $body, bool $updating): void
    {
        $this->requiredString($body, 'letterNumber', 80);
        $this->validDate($body['letterDate'] ?? null, 'letterDate');
        if (!$updating) {
            $this->validDate($body['receivedDate'] ?? null, 'receivedDate');
        }
        $this->requiredString($body, 'sender', 200);
        $this->requiredString($body, 'letterType');
        $this->requiredString($body, 'karyasan');
        $this->requiredString($body, 'subject', 500);
        $this->optionalString($body, 'details', $updating ? 4000 : 4000);
        $this->requiredString($body, 'priority');
    }

    private function getLetter(int $id): array
    {
        $statement = $this->db->prepare('SELECT `आयडी` AS id, `क्षेत्र_आयडी` AS regionId, `वर्ष_आयडी` AS yearId, `अनुक्रमांक` AS serialNumber, `नोंदवही_प्रकार` AS registerType, `पत्र_क्रमांक` AS letterNumber, `पत्र_दिनांक` AS letterDate, `नोंदणी_दिनांक` AS receivedDate, `प्रेषक_किंवा_प्राप्तकर्ता` AS sender, `पत्र_प्रकार` AS letterType, `कार्यासन` AS karyasan, `विषय` AS subject, `तपशील` AS details, `प्राधान्य` AS priority, `स्थिती` AS status, `तयार_केले` AS createdAt, `अद्ययावत_केले` AS updatedAt, `आवृत्ती` AS version FROM `पत्रे` WHERE `आयडी` = ?');
        $statement->execute([$id]);
        $letter = $statement->fetch();
        if (!$letter) {
            throw new ApiError(404, 'पत्र सापडले नाही');
        }
        $letter['id'] = (int) $letter['id'];
        $letter['yearId'] = (int) $letter['yearId'];
        $letter['version'] = (int) $letter['version'];
        $letter['createdAt'] = self::isoTimestamp($letter['createdAt']);
        $letter['updatedAt'] = self::isoTimestamp($letter['updatedAt']);
        return $letter;
    }

    private static function isoTimestamp(?string $value): ?string
    {
        if ($value === null) {
            return null;
        }
        $timestamp = str_replace(' ', 'T', $value);
        if (str_contains($timestamp, '.')) {
            $timestamp = rtrim(rtrim($timestamp, '0'), '.');
        }
        return $timestamp;
    }

    private function assertAccessible(array $letter, ?array $user): void
    {
        if ($user === null || $user['role'] === 'SUPER_ADMIN') {
            return;
        }
        $region = $this->region($user['regionId']);
        $activeYearId = $this->yearId($region['id'], $region['activeYear']);
        if (strcasecmp($region['id'], $letter['regionId']) !== 0 || $activeYearId !== (int) $letter['yearId']) {
            throw new ApiError(403, 'तुम्हाला इतर कार्यालयातील किंवा वर्षातील पत्र पाहण्याची परवानगी नाही.');
        }
        if ($user['role'] === 'KARYASAN' && !$this->belongsToUserKaryasan($letter['karyasan'], $user)) {
            throw new ApiError(403, 'हे पत्र तुमच्या कार्यासनाकडे नाही.');
        }
    }

    private function belongsToUserKaryasan(?string $letterKaryasan, array $user): bool
    {
        if ($letterKaryasan === null) {
            return false;
        }
        if (!empty($user['subKaryasan'])) {
            return $this->nfc(trim($letterKaryasan)) === $this->nfc(trim($user['subKaryasan']));
        }
        return $this->belongsToHeadKaryasan($letterKaryasan, $user['karyasan'] ?? null);
    }

    private function belongsToHeadKaryasan(?string $letterKaryasan, ?string $head): bool
    {
        if ($letterKaryasan === null || $head === null) {
            return false;
        }
        $value = $this->nfc(trim($letterKaryasan));
        $normalizedHead = $this->nfc(trim($head));
        return $value === $normalizedHead || str_starts_with($value, $normalizedHead . ' (') || str_starts_with($value, $normalizedHead . ' /');
    }

    private function listLetters(array $query, ?array $user): array
    {
        $type = strtoupper(trim((string) ($query['type'] ?? 'INWARD')));
        if (!in_array($type, ['INWARD', 'OUTWARD'], true)) {
            throw new ApiError(400, 'अवैध नोंदवही प्रकार');
        }
        if ($user && $user['role'] === 'KARYASAN' && $type !== 'INWARD') {
            throw new ApiError(403, 'कार्यासन वापरकर्त्यास जावक नोंदवही पाहण्याची परवानगी नाही.');
        }
        $sql = 'SELECT `आयडी` FROM `पत्रे` WHERE `नोंदवही_प्रकार` = ?';
        $params = [$type];
        $search = trim((string) ($query['q'] ?? ''));
        if ($search !== '') {
            $like = '%' . $this->nfc($search) . '%';
            $sql .= ' AND (LOWER(`अनुक्रमांक`) LIKE LOWER(?) OR LOWER(`पत्र_क्रमांक`) LIKE LOWER(?) OR LOWER(`प्रेषक_किंवा_प्राप्तकर्ता`) LIKE LOWER(?) OR LOWER(`पत्र_प्रकार`) LIKE LOWER(?) OR LOWER(`कार्यासन`) LIKE LOWER(?) OR LOWER(`विषय`) LIKE LOWER(?) OR LOWER(COALESCE(`तपशील`, \'\')) LIKE LOWER(?))';
            array_push($params, $like, $like, $like, $like, $like, $like, $like);
        }
        $sql .= ' ORDER BY `तयार_केले` DESC';
        $statement = $this->db->prepare($sql);
        $statement->execute($params);
        $letters = array_map(fn(array $row): array => $this->getLetter((int) $row['आयडी']), $statement->fetchAll());
        if ($user && $user['role'] === 'SUPER_ADMIN') {
            return array_values(array_filter($letters, fn(array $letter): bool => $this->matchesScope($letter, $query['regionId'] ?? null, isset($query['year']) ? (int) $query['year'] : null)));
        }
        if ($user) {
            $region = $this->region($user['regionId']);
            $letters = array_values(array_filter($letters, fn(array $letter): bool => $this->matchesScope($letter, $region['id'], $region['activeYear'])));
        }
        if ($user && $user['role'] === 'KARYASAN') {
            $letters = array_values(array_filter($letters, fn(array $letter): bool => $this->belongsToUserKaryasan($letter['karyasan'], $user)));
        }
        return $letters;
    }

    private function matchesScope(array $letter, ?string $regionFilter, ?int $yearFilter): bool
    {
        if ($regionFilter !== null && trim($regionFilter) !== '' && strcasecmp($regionFilter, 'ALL') !== 0
            && strcasecmp(trim($regionFilter), $letter['regionId']) !== 0) {
            return false;
        }
        if ($yearFilter !== null && $yearFilter > 0) {
            return $this->yearValue((int) $letter['yearId']) === $yearFilter;
        }
        return true;
    }

    private function updateLetter(int $id, array $body, ?array $user): array
    {
        $this->validateLetter($body, true);
        $letter = $this->getLetter($id);
        $this->assertAccessible($letter, $user);
        $old = $letter['karyasan'];
        $next = $this->nfc($body['karyasan']);
        $this->db->beginTransaction();
        try {
            if ($letter['registerType'] === 'INWARD' && $old !== $next) {
                $this->makeReadOnly($id, $old);
                $this->addAccess($id, $next, 'ACTIVE');
            }
            $this->updateLetterFields($id, $body, ['letterNumber', 'letterDate', 'sender', 'letterType', 'karyasan', 'subject', 'details', 'priority'], $letter['version']);
            $this->addEvent($id, 'UPDATED', $old, $next, null, 'नोंद अद्ययावत केली', $user['displayName'] ?? 'SYSTEM');
            $this->db->commit();
        } catch (Throwable $error) {
            if ($this->db->inTransaction()) {
                $this->db->rollBack();
            }
            throw $error;
        }
        return $this->getLetter($id);
    }

    private function updateLetterFields(int $id, array $body, array $fields, ?int $expectedVersion = null): void
    {
        $columns = [
            'letterNumber' => '`पत्र_क्रमांक`',
            'letterDate' => '`पत्र_दिनांक`',
            'sender' => '`प्रेषक_किंवा_प्राप्तकर्ता`',
            'letterType' => '`पत्र_प्रकार`',
            'karyasan' => '`कार्यासन`',
            'subject' => '`विषय`',
            'details' => '`तपशील`',
            'priority' => '`प्राधान्य`',
            'status' => '`स्थिती`',
        ];
        $sets = [];
        $values = [];
        foreach ($fields as $field) {
            $sets[] = $columns[$field] . ' = ?';
            $values[] = $field === 'letterDate'
                ? $body[$field]
                : $this->nfc($field === 'details' ? ($body[$field] ?? '') : $body[$field]);
        }
        $sets[] = '`आवृत्ती` = `आवृत्ती` + 1';
        $where = '`आयडी` = ?';
        $values[] = $id;
        if ($expectedVersion !== null) {
            $where .= ' AND `आवृत्ती` = ?';
            $values[] = $expectedVersion;
        }
        $statement = $this->db->prepare('UPDATE `पत्रे` SET ' . implode(', ', $sets) . ' WHERE ' . $where);
        $statement->execute($values);
        if ($expectedVersion !== null && $statement->rowCount() !== 1) {
            throw new ApiError(409, 'नोंद दुसऱ्या विनंतीद्वारे बदलली आहे. पुन्हा लोड करून प्रयत्न करा.');
        }
    }

    private function deleteLetter(int $id, ?array $user): void
    {
        $letter = $this->getLetter($id);
        $this->assertAccessible($letter, $user);
        $this->db->beginTransaction();
        try {
            $this->db->prepare('DELETE FROM `पुनरावृत्ती_नोंदी` WHERE `पत्र_आयडी` = ?')->execute([$id]);
            $this->db->prepare('DELETE FROM `पत्र_इतिहास` WHERE `पत्र_आयडी` = ?')->execute([$id]);
            $this->db->prepare('DELETE FROM `कार्यासन_प्रवेश` WHERE `पत्र_आयडी` = ?')->execute([$id]);
            $delete = $this->db->prepare('DELETE FROM `पत्रे` WHERE `आयडी` = ? AND `आवृत्ती` = ?');
            $delete->execute([$id, $letter['version']]);
            if ($delete->rowCount() !== 1) {
                throw new ApiError(409, 'नोंद दुसऱ्या विनंतीद्वारे बदलली आहे. पुन्हा लोड करून प्रयत्न करा.');
            }
            $this->db->commit();
        } catch (Throwable $error) {
            if ($this->db->inTransaction()) {
                $this->db->rollBack();
            }
            throw $error;
        }
    }

    private function addAccess(int $id, ?string $karyasan, string $level): void
    {
        $this->db->prepare('INSERT INTO `कार्यासन_प्रवेश` (`पत्र_आयडी`, `कार्यासन`, `प्रवेश_स्तर`) VALUES (?, ?, ?)')->execute([$id, $karyasan, $level]);
    }

    private function makeReadOnly(int $id, string $karyasan): void
    {
        $statement = $this->db->prepare('SELECT `आयडी` FROM `कार्यासन_प्रवेश` WHERE `पत्र_आयडी` = ? AND `कार्यासन` = ? LIMIT 2');
        $statement->execute([$id, $karyasan]);
        $rows = $statement->fetchAll(PDO::FETCH_COLUMN);
        if (count($rows) > 1) {
            throw new \RuntimeException('Expected a unique access row for letter and Karyasan.');
        }
        if ($rows) {
            $this->db->prepare('UPDATE `कार्यासन_प्रवेश` SET `प्रवेश_स्तर` = ?, `रद्द_दिनांक` = CURRENT_TIMESTAMP(6) WHERE `आयडी` = ?')->execute(['READ_ONLY', $rows[0]]);
        }
    }

    private function addEvent(int $id, string $event, ?string $from, ?string $to, ?string $decision, ?string $remarks, string $actor): void
    {
        $statement = $this->db->prepare('INSERT INTO `पत्र_इतिहास` (`पत्र_आयडी`, `घटनेचा_प्रकार`, `मागील_कार्यासन`, `पुढील_कार्यासन`, `निर्णय`, `शेरा`, `कर्ता`) VALUES (?, ?, ?, ?, ?, ?, ?)');
        $statement->execute([$id, $event, $from, $to, $decision, $remarks, $actor]);
    }

    private function workflow(int $id, string $action, array $body): array
    {
        $letter = $this->getLetter($id);
        $decision = $this->requiredString($body, 'decision');
        $actor = $this->requiredString($body, 'actor', 100);
        $remarks = $this->nfc($this->optionalString($body, 'remarks', 2000) ?? '');
        $this->db->beginTransaction();
        try {
            if ($action === 'forward') {
                $next = $this->requiredString($body, 'nextKaryasan', 80);
                $this->makeReadOnly($id, $letter['karyasan']);
                $next = $this->nfc($next);
                if ($letter['karyasan'] === $next) {
                    throw new ApiError(400, 'सध्याचेच कार्यासन पुन्हा निवडता येणार नाही');
                }
                $this->addAccess($id, $next, 'ACTIVE');
                $this->updateLetterFields($id, ['karyasan' => $next, 'status' => 'PENDING'], ['karyasan', 'status'], $letter['version']);
                $this->addEvent($id, 'FORWARDED', $letter['karyasan'], $next, $decision, $remarks, $this->nfc($actor));
            } elseif ($action === 'decision') {
                $normalized = strtoupper($decision);
                if (!in_array($normalized, self::VALID_DECISIONS, true)) {
                    throw new ApiError(400, 'अवैध निर्णय');
                }
                $this->updateLetterFields($id, ['status' => $normalized], ['status'], $letter['version']);
                $this->addEvent($id, 'DECISION', $letter['karyasan'], $letter['karyasan'], $normalized, $remarks, $this->nfc($actor));
            } else {
                $this->updateLetterFields($id, ['status' => 'DISPATCHED'], ['status'], $letter['version']);
                $this->addEvent($id, 'OUTWARD', $letter['karyasan'], null, 'DISPATCHED', $remarks, $this->nfc($actor));
            }
            $this->db->commit();
        } catch (Throwable $error) {
            if ($this->db->inTransaction()) {
                $this->db->rollBack();
            }
            throw $error;
        }
        return $this->getLetter($id);
    }
}
