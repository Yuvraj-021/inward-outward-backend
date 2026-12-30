<?php
declare(strict_types=1);

use InwardOutward\AccountProvisioner;

require dirname(__DIR__) . '/src/AccountProvisioner.php';

function databaseDsn(): string
{
    $dsn = getenv('DB_DSN');
    if ($dsn) {
        return $dsn;
    }

    $url = getenv('DB_URL') ?: 'jdbc:mysql://127.0.0.1:3306/inward_outward_db?useUnicode=true&characterEncoding=utf8';
    $url = preg_replace('/^jdbc:/', '', $url);
    $parts = parse_url($url);
    if (!$parts || empty($parts['host']) || empty($parts['path'])) {
        throw new RuntimeException('DB_URL must be a MySQL JDBC URL or provide DB_DSN.');
    }

    return 'mysql:host=' . $parts['host']
        . (isset($parts['port']) ? ';port=' . $parts['port'] : '')
        . ';dbname=' . ltrim($parts['path'], '/')
        . ';charset=utf8mb4';
}

$db = null;
try {
    $db = new PDO(databaseDsn(), getenv('DB_USER') ?: 'root', getenv('DB_PASSWORD') ?: 'root@123', [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);

    $db->beginTransaction();
    $regions = $db->query(
        'SELECT `आयडी` AS id, `क्षेत्राचे_नाव` AS regionName FROM `क्षेत्रे` ORDER BY `तयार_केले`, `आयडी`',
    )->fetchAll();
    $allUsers = $db->query(
        'SELECT `आयडी` AS id, `वापरकर्ता_आयडी` AS username, `भूमिका` AS role, `प्रदर्शित_नाव` AS displayName, `कार्यासन` AS karyasan, `क्षेत्र_आयडी` AS regionId FROM `वापरकर्ते` ORDER BY `आयडी`',
    )->fetchAll();

    $usersByRegion = [];
    foreach ($allUsers as $user) {
        $usersByRegion[$user['regionId']][$user['role']][] = $user;
    }

    $officeCounters = [];
    $plannedAccounts = [];
    $assignedIds = [];
    foreach ($regions as $region) {
        $groupKey = AccountProvisioner::regionGroupKey($region['regionName']);
        $officeCounters[$groupKey] = ($officeCounters[$groupKey] ?? 100) + 1;
        $accounts = AccountProvisioner::usersForOffice(
            $region['regionName'],
            $region['id'],
            $officeCounters[$groupKey],
        );

        foreach ($accounts as $account) {
            $existingId = null;
            foreach ($usersByRegion[$region['id']][$account['role']] ?? [] as $candidate) {
                if (isset($assignedIds[(string) $candidate['id']])) {
                    continue;
                }
                if (
                    $account['role'] === 'KARYASAN'
                    && $candidate['karyasan'] !== $account['karyasan']
                ) {
                    continue;
                }
                $existingId = (int) $candidate['id'];
                $assignedIds[(string) $candidate['id']] = true;
                break;
            }
            $plannedAccounts[] = ['id' => $existingId, 'account' => $account];
        }
    }

    $renameTemporary = $db->prepare(
        'UPDATE `वापरकर्ते` SET `वापरकर्ता_आयडी` = ? WHERE `आयडी` = ?',
    );
    foreach ($allUsers as $user) {
        $renameTemporary->execute(['__account_migration_' . $user['id'], $user['id']]);
    }

    $restore = $db->prepare(
        'UPDATE `वापरकर्ते` SET `वापरकर्ता_आयडी` = ?, `पासवर्ड` = ? WHERE `आयडी` = ?',
    );
    foreach ($allUsers as $user) {
        if (!isset($assignedIds[(string) $user['id']])) {
            $restore->execute([$user['username'], $user['username'], $user['id']]);
        }
    }

    $updateAccount = $db->prepare(
        'UPDATE `वापरकर्ते` SET `वापरकर्ता_आयडी` = ?, `पासवर्ड` = ?, `भूमिका` = ?, `प्रदर्शित_नाव` = ?, `कार्यासन` = ?, `क्षेत्र_आयडी` = ? WHERE `आयडी` = ?',
    );
    $insertAccount = $db->prepare(
        'INSERT INTO `वापरकर्ते` (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`) VALUES (?, ?, ?, ?, ?, ?)',
    );
    $createdCount = 0;
    foreach ($plannedAccounts as $planned) {
        $account = $planned['account'];
        $values = [
            $account['username'],
            $account['password'],
            $account['role'],
            $account['displayName'],
            $account['karyasan'],
            $account['regionId'],
        ];
        if ($planned['id'] !== null) {
            $updateAccount->execute([...$values, $planned['id']]);
        } else {
            $insertAccount->execute($values);
            $createdCount++;
        }
    }

    $db->commit();
    printf(
        "Account migration complete: %d existing accounts, %d generated accounts added across %d office(s).\n",
        count($allUsers),
        $createdCount,
        count($regions),
    );
} catch (Throwable $error) {
    if ($db instanceof PDO && $db->inTransaction()) {
        $db->rollBack();
    }
    fwrite(STDERR, 'Account migration failed: ' . $error->getMessage() . PHP_EOL);
    exit(1);
}
